package com.x13labs.remindercall

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * التحديثات: السيرفر عندو ملف صغير فيه آخر نسخة (/app/latest)، وملف التثبيت نفسه (/app/nudge.apk).
 * التطبيق بيشيّك كل ما تفتحه (مرة بالدقيقة بالكتير، طلب صغير كتير). إذا في نسخة أحدث، بتطلع بطاقة بالشاشة الرئيسية.
 * أندرويد بيتأكد لحالو إنو التحديث موقّع بنفس المفتاح، فما حدا بيقدر يبدّله بنسخة مزوّرة.
 */
object Updater {
    data class Latest(val versionCode: Int, val versionName: String, val apkUrl: String)

    private const val PREFS = "updater"
    private const val CHECK_EVERY_MS = 60 * 1000L

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** آخر نسخة عرفنا فيها، إذا أحدث من اللي منزّلة. */
    fun available(context: Context): Latest? {
        if (BuildConfig.PLAY) return null // المتجر هو اللي بيحدّث
        val p = prefs(context)
        val code = p.getInt("code", 0)
        if (code <= BuildConfig.VERSION_CODE) return null
        return Latest(code, p.getString("name", "").orEmpty(), p.getString("url", "").orEmpty())
    }

    /** بيسأل السيرفر بالخلفية، وبينادي onFound إذا في نسخة أحدث. */
    /** onDone بينادى لما يخلص التشييك (لقى نسخة أو لا، أو ما في نت). */
    fun check(context: Context, force: Boolean = false, onDone: (() -> Unit)? = null, onFound: () -> Unit) {
        if (BuildConfig.PLAY) { onDone?.invoke(); return }
        val app = context.applicationContext
        val p = prefs(app)
        val now = System.currentTimeMillis()
        val checked = p.getLong("checked", 0)
        // بيشيّك كل ما تفتح التطبيق (مرة بالدقيقة بالكتير)، وفوراً بعد أي تثبيت
        val installed = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        if (!force && checked > installed && now - checked < CHECK_EVERY_MS) { onDone?.invoke(); return }
        p.edit().putLong("checked", now).apply()
        Thread {
            try { fetch(p, onFound) } finally { onDone?.invoke() }
        }.start()
    }

    private fun fetch(p: android.content.SharedPreferences, onFound: () -> Unit) {
            val json = runCatching {
                val conn = URL(BuildConfig.NUDGE_SERVER + "/app/latest").openConnection() as HttpURLConnection
                conn.connectTimeout = 10_000
                conn.readTimeout = 10_000
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                JSONObject(text)
            }.getOrNull() ?: return
            val code = json.optInt("versionCode")
            if (code <= 0) return
            val url = json.optString("apk").let { if (it.startsWith("http")) it else BuildConfig.NUDGE_SERVER + it }
            p.edit().putInt("code", code).putString("name", json.optString("versionName")).putString("url", url).apply()
            if (code > BuildConfig.VERSION_CODE) onFound()
    }

    /** بيبلّش تنزيل التحديث. التثبيت بيصير بـ install() لما يخلص. */
    fun download(context: Context, latest: Latest): Long {
        val dm = context.getSystemService(DownloadManager::class.java)
        val req = DownloadManager.Request(Uri.parse(latest.apkUrl))
            .setTitle("Nudge ${latest.versionName}")
            .setMimeType(APK_MIME)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "nudge-${latest.versionCode}.apk")
        val id = dm.enqueue(req)
        prefs(context).edit().putLong("download", id).putInt("downloadCode", latest.versionCode).apply()
        return id
    }

    /** التنزيل اللي بلّش لهالنسخة بالذات، أو -1. */
    fun downloadId(context: Context, latest: Latest): Long {
        val p = prefs(context)
        return if (p.getInt("downloadCode", 0) == latest.versionCode) p.getLong("download", -1) else -1
    }

    enum class State { RUNNING, DONE, FAILED }

    fun state(context: Context, id: Long): State {
        if (id < 0) return State.FAILED
        val dm = context.getSystemService(DownloadManager::class.java)
        dm.query(DownloadManager.Query().setFilterById(id)).use { c ->
            if (!c.moveToFirst()) return State.FAILED
            return when (c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_SUCCESSFUL -> State.DONE
                DownloadManager.STATUS_FAILED -> State.FAILED
                else -> State.RUNNING
            }
        }
    }

    /** كم بالمية نزل (0..100)، أو -1 إذا لسا ما عرفنا الحجم. */
    fun percent(context: Context, id: Long): Int {
        val dm = context.getSystemService(DownloadManager::class.java)
        dm.query(DownloadManager.Query().setFilterById(id)).use { c ->
            if (!c.moveToFirst()) return -1
            val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            return if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else -1
        }
    }

    fun fileUri(context: Context, id: Long): Uri? =
        context.getSystemService(DownloadManager::class.java).getUriForDownloadedFile(id)

    /** بيفتح شاشة التثبيت تبع أندرويد. */
    fun install(context: Context, uri: Uri) {
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, APK_MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private const val APK_MIME = "application/vnd.android.package-archive"
}
