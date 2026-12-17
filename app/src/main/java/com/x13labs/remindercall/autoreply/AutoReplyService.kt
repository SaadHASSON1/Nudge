package com.x13labs.remindercall.autoreply

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.x13labs.remindercall.R
import com.x13labs.remindercall.Ringer
import java.util.Calendar
import java.util.concurrent.Executors

/**
 * بيقرا إشعارات واتساب وتلغرام بس، وبيقرر لكل رسالة.
 * إذا الميزة مطفية بيرجع فوراً، فما بيصرف بطارية. ولا شي بيطلع عالنت.
 * نص الرسالة بيضل بالذاكرة، وما بينكتب بأي ملف ولا بالسجل.
 */
class AutoReplyService : NotificationListenerService() {

    private val worker = Executors.newSingleThreadExecutor()

    // الإشعار نفسه بيتحدّث كذا مرة؛ منسجّل كل قرار مرة وحدة بالسجل
    /** هدول ما منحطهن بقائمة "مين بعتلك": مجموعات وقنوات وبوتات، أو برا وقت الدراسة. */
    private val NOT_PEOPLE = setOf(Reason.GROUP, Reason.NO_REPLY_ACTION, Reason.BOT, Reason.OUTSIDE_SCHEDULE, Reason.APP_OFF, Reason.OLD_MESSAGE)

    private val QUIET = setOf(Reason.OFF, Reason.ALREADY_HANDLED, Reason.SUMMARY, Reason.OWN_MESSAGE, Reason.ECHO, Reason.EMPTY)

    private val logged = object : LinkedHashMap<String, Boolean>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?) = size > 200
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in NotificationParser.PACKAGES) return
        val store = AutoReplyStore(this)
        if (!store.enabled()) return
        val parsed = runCatching { NotificationParser.parse(sbn) }.getOrNull() ?: return
        worker.execute { runCatching { handle(store, parsed) } }
    }

    private fun handle(store: AutoReplyStore, parsed: NotificationParser.Parsed) {
        val msg = parsed.incoming
        val config = store.config()
        val engine = AutoReplyEngine(config, store.state) { ContactNames.has(this, it) }
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        val minute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        when (val d = engine.decide(msg, now, minute) { LanguageDetector.detect(it) }) {
            is Decision.Skip -> {
                // هدول مو رسائل حقيقية من حدا (إشعار الملخص تبع واتساب، أو إشعار ردّنا نحنا)، فما منعبّي السجل فيهن
                if (d.reason in QUIET) return
                val fresh = logOnce(store, msg, "skip", d.reason.name, null, config.dryRun)
                if (fresh && d.reason !in NOT_PEOPLE) StudyInbox.add(this, msg, nudged = false)
            }
            is Decision.Reply -> {
                val sent = config.dryRun || parsed.replyAction?.let { ReplySender.send(this, it, d.text) } == true
                if (sent) engine.record(msg, d, now)
                if (logOnce(store, msg, if (sent) "reply" else "failed", null, d.language, config.dryRun)) StudyInbox.add(this, msg, nudged = false)
            }
            is Decision.Nudge -> {
                if (!config.dryRun) {
                    val title = getString(R.string.auto_urgent_from, msg.sender, appLabel(msg.app))
                    // المكالمة بتحكي مين وعلى أي تطبيق، والشاشة بتعرض الرسالة نفسها
                    Ringer.ringNow(this, "$title\n${msg.text}", title)
                    parsed.replyAction?.let { ReplySender.send(this, it, d.confirmText) }
                }
                engine.record(msg, d, now)
                if (logOnce(store, msg, "nudge", null, d.language, config.dryRun)) StudyInbox.add(this, msg, nudged = true)
            }
        }
    }

    /** بيرجّع true إذا هالرسالة جديدة (أول مرة منسجّلها). */
    private fun logOnce(store: AutoReplyStore, msg: Incoming, kind: String, reason: String?, lang: Language?, dry: Boolean): Boolean {
        val key = "${msg.conversation}|${msg.time}|$kind|$reason"
        synchronized(logged) {
            if (logged.containsKey(key)) return false
            logged[key] = true
        }
        store.log(AutoReplyStore.Entry(System.currentTimeMillis(), msg.app.name, msg.sender, lang?.code, kind, reason, dry))
        return true
    }

    private fun appLabel(app: ChatApp) = getString(
        when (app) {
            ChatApp.WHATSAPP -> R.string.auto_app_whatsapp
            ChatApp.WHATSAPP_BUSINESS -> R.string.auto_app_w4b
            ChatApp.TELEGRAM -> R.string.auto_app_telegram
        }
    )

    /** إذا النظام فصل الخدمة، منطلب يرجع يوصلها. */
    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        requestRebind(ComponentName(this, AutoReplyService::class.java))
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    companion object {
        fun hasAccess(context: Context): Boolean {
            val me = ComponentName(context, AutoReplyService::class.java).flattenToString()
            val list = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            return list.split(':').any { it == me }
        }
    }
}
