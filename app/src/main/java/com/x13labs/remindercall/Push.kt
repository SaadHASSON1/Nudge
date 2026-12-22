package com.x13labs.remindercall

import android.content.Context
import android.content.Intent
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import org.json.JSONObject
import java.io.FileNotFoundException
import java.net.HttpURLConnection
import java.net.URL
import java.util.TimeZone

/**
 * الربط مع Claude.
 *
 * كل تلفون بيسجّل حالو عند سيرفر Nudge برمز Firebase تبعه، والسيرفر بيعطيه
 * رابط شخصي (/mcp/<سر>). صاحب التلفون بيحط هالرابط بـ Claude كـ connector،
 * والتذكيرات بتوصل لتلفونه هو بس. السر محفوظ بالتلفون وما بينحفظ بالكود.
 */
object Push {
    const val ACTION_CHANGED = "com.x13labs.remindercall.CHANGED"
    private const val PREFS = "push"
    private const val OLD_TOPIC = "reminders" // النسخ القديمة كانت كلها على هالموضوع

    @Volatile
    var ready = false
        private set

    @Volatile
    var problem: String = ""
        private set

    @Volatile
    private var working = false

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun init(context: Context) {
        val app = context.applicationContext
        if (FirebaseApp.getApps(app).isEmpty()) {
            try {
                val raw = app.assets.open("google-services.json").bufferedReader().use { it.readText() }
                val root = JSONObject(raw)
                val project = root.getJSONObject("project_info")
                val clients = root.getJSONArray("client")
                var client: JSONObject? = null
                for (i in 0 until clients.length()) {
                    val c = clients.getJSONObject(i)
                    val pkg = c.getJSONObject("client_info")
                        .getJSONObject("android_client_info")
                        .optString("package_name")
                    if (pkg == app.packageName) {
                        client = c
                        break
                    }
                }
                if (client == null) {
                    problem = app.getString(R.string.err_gs_wrong_app, app.packageName)
                    return
                }
                val options = FirebaseOptions.Builder()
                    .setProjectId(project.getString("project_id"))
                    .setGcmSenderId(project.getString("project_number"))
                    .setApplicationId(client.getJSONObject("client_info").getString("mobilesdk_app_id"))
                    .setApiKey(client.getJSONArray("api_key").getJSONObject(0).getString("current_key"))
                    .build()
                FirebaseApp.initializeApp(app, options)
            } catch (e: FileNotFoundException) {
                problem = app.getString(R.string.err_gs_missing)
                return
            } catch (e: Exception) {
                problem = app.getString(R.string.err_gs_bad, e.message.orEmpty())
                return
            }
        }
        ready = true
        problem = ""
        // الشغل عالنت بس إذا في شي لازم ينعمل: لسا مو مسجّل، أو المنطقة الزمنية تغيّرت
        if (!isConnected(app)) connect(app)
        else if (prefs(app).getString("tz", "") != TimeZone.getDefault().id) updateServer(app, null)
    }

    /** إذا لسا مو مربوط، بيسجّل هلق. */
    fun subscribe(context: Context) {
        if (ready && !isConnected(context)) connect(context.applicationContext)
    }

    fun isConnected(context: Context): Boolean = secret(context).isNotEmpty()

    private fun secret(context: Context): String = prefs(context).getString("secret", "").orEmpty()

    /** الرابط اللي بينحط بـ Claude. فاضي إذا لسا مو مربوط. */
    /** بينسخ الرابط الشخصي. false إذا لسا ما في رابط. */
    fun copyLink(context: Context): Boolean {
        val url = connectorUrl(context)
        if (url.isEmpty()) return false
        copyText(context, url, secret = true)
        return true
    }

    /** secret: أندرويد 13 وفوق بيخبّي النص من معاينة الحافظة. */
    fun copyText(context: Context, text: String, secret: Boolean = false) {
        val clip = android.content.ClipData.newPlainText("Nudge", text)
        if (secret && android.os.Build.VERSION.SDK_INT >= 33) {
            clip.description.extras = android.os.PersistableBundle().apply {
                putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        context.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(clip)
    }

    fun connectorUrl(context: Context): String =
        secret(context).let { if (it.isEmpty()) "" else "${BuildConfig.NUDGE_SERVER}/mcp/$it" }

    /** بيسجّل التلفون عند السيرفر وبياخد رابط جديد. */
    private fun connect(app: Context, onDone: ((Boolean) -> Unit)? = null) {
        if (working) return
        working = true
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            val token = if (task.isSuccessful) task.result else null
            if (token.isNullOrEmpty()) {
                working = false
                problem = app.getString(R.string.err_firebase)
                notifyChanged(app)
                onDone?.invoke(false)
                return@addOnCompleteListener
            }
            Thread {
                val tz = TimeZone.getDefault().id
                val res = post("/device/register", JSONObject().put("token", token).put("tz", tz))
                val secret = res?.optString("secret").orEmpty()
                if (secret.isNotEmpty()) {
                    prefs(app).edit().putString("secret", secret).putString("tz", tz).apply()
                    problem = ""
                    // ما عاد في داعي للموضوع المشترك تبع النسخ القديمة
                    runCatching { FirebaseMessaging.getInstance().unsubscribeFromTopic(OLD_TOPIC) }
                } else {
                    problem = app.getString(R.string.err_server)
                }
                working = false
                notifyChanged(app)
                onDone?.invoke(secret.isNotEmpty())
            }.start()
        }
    }

    /** Firebase غيّر رمز الجهاز، أو المنطقة الزمنية تغيّرت: منخبّر السيرفر. */
    fun updateServer(context: Context, newToken: String?) {
        val app = context.applicationContext
        val secret = secret(app)
        if (secret.isEmpty()) {
            if (ready) connect(app)
            return
        }
        Thread {
            val tz = TimeZone.getDefault().id
            val body = JSONObject().put("secret", secret).put("tz", tz)
            if (newToken != null) body.put("token", newToken)
            val res = post("/device/update", body)
            when {
                res?.optBoolean("ok") == true -> prefs(app).edit().putString("tz", tz).apply()
                res?.optString("error") == "unknown device" -> { // انحذف من السيرفر: منسجّل من جديد
                    prefs(app).edit().remove("secret").apply()
                    connect(app)
                }
            }
        }.start()
    }

    /** "رابط جديد": القديم بيوقف (وتذكيرات Claude المعلّقة عليه بتنمحى من السيرفر)، وبياخد واحد جديد. */
    fun resetLink(context: Context, onDone: (Boolean) -> Unit) {
        val app = context.applicationContext
        val old = secret(app)
        Thread {
            if (old.isNotEmpty()) post("/device/delete", JSONObject().put("secret", old))
            prefs(app).edit().remove("secret").apply()
            connect(app, onDone)
        }.start()
    }

    private fun post(path: String, body: JSONObject): JSONObject? = runCatching {
        val conn = URL(BuildConfig.NUDGE_SERVER + path).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
        val stream = if (conn.responseCode < 400) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        JSONObject(text)
    }.getOrNull()

    /** بيخبّر الشاشة الرئيسية إذا مفتوحة إنو في شي تغيّر. */
    fun notifyChanged(context: Context) {
        context.sendBroadcast(Intent(ACTION_CHANGED).setPackage(context.packageName))
    }
}
