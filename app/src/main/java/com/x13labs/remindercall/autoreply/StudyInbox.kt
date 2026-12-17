package com.x13labs.remindercall.autoreply

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.x13labs.remindercall.MainActivity
import com.x13labs.remindercall.R
import org.json.JSONObject

/**
 * مين بعتلك وإنت عم تدرس. الرد الآلي بيخلّي المحادثات "مقروءة"، فلما تطفي وضع الدراسة
 * بيطلعلك إشعار وبطاقة فيهن الأسماء. منحفظ الاسم والتطبيق وعدد الرسائل بس، ولا كلمة من الرسائل.
 */
object StudyInbox {
    private const val NAME = "study_inbox"
    private const val KEY = "people"
    private const val CHANNEL = "study_inbox_v1"
    private const val NOTIF_ID = 1316

    data class Person(val name: String, val app: ChatApp, val count: Int, val last: Long, val nudged: Boolean)

    private fun prefs(c: Context) = c.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun add(context: Context, msg: Incoming, nudged: Boolean) {
        val root = JSONObject(prefs(context).getString(KEY, "{}") ?: "{}")
        val key = Names.senderKey(msg.app, msg.sender)
        val old = root.optJSONObject(key)
        root.put(key, JSONObject().apply {
            put("name", msg.sender)
            put("app", msg.app.name)
            put("count", (old?.optInt("count") ?: 0) + 1)
            put("last", System.currentTimeMillis())
            put("nudge", nudged || old?.optBoolean("nudge") == true)
        })
        prefs(context).edit().putString(KEY, root.toString()).commit()
    }

    fun people(context: Context): List<Person> {
        val root = JSONObject(prefs(context).getString(KEY, "{}") ?: "{}")
        return root.keys().asSequence().mapNotNull { k ->
            val o = root.optJSONObject(k) ?: return@mapNotNull null
            val app = runCatching { ChatApp.valueOf(o.optString("app")) }.getOrNull() ?: return@mapNotNull null
            Person(o.optString("name"), app, o.optInt("count"), o.optLong("last"), o.optBoolean("nudge"))
        }.sortedByDescending { it.last }.toList()
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY).commit()
        context.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
    }

    /** سطر لكل شخص: "أحمد · واتساب · 3 رسائل · طلب Nudge" */
    fun line(context: Context, p: Person): String {
        val app = context.getString(
            when (p.app) {
                ChatApp.WHATSAPP -> R.string.auto_app_whatsapp
                ChatApp.WHATSAPP_BUSINESS -> R.string.auto_app_w4b
                ChatApp.TELEGRAM -> R.string.auto_app_telegram
            }
        )
        val n = context.resources.getQuantityString(R.plurals.msgs_n, p.count, p.count)
        return listOf(p.name, app, n).joinToString(" · ") + if (p.nudged) " · " + context.getString(R.string.inbox_nudged) else ""
    }

    /** لما يطفى وضع الدراسة: إشعار بأسماء اللي بعتولك (إذا في حدا). */
    fun report(context: Context) {
        val list = people(context)
        if (list.isEmpty()) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.ch_inbox), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.ch_inbox_desc)
            }
        )
        val title = context.resources.getQuantityString(R.plurals.inbox_title, list.size, list.size)
        val style = Notification.InboxStyle().setBigContentTitle(title)
        list.take(7).forEach { style.addLine(line(context, it)) }
        if (list.size > 7) style.setSummaryText("+${list.size - 7}")
        val open = PendingIntent.getActivity(
            context, 9,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_call)
            .setContentTitle(title)
            .setContentText(list.joinToString(context.getString(R.string.list_sep)) { it.name })
            .setStyle(style)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(NOTIF_ID, n) }
    }
}
