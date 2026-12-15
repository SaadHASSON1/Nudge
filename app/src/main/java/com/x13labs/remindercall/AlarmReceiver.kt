package com.x13labs.remindercall

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * المستقبِل: أندرويد بيصحّيه وقت التذكير.
 *  - RING: بيطلّع "مكالمة واردة" (أو بيأجّلها إذا ساعات هدوء)، وبيجدول المرة الجاية إذا بتتكرر.
 *  - DECLINE: رفضت المكالمة.
 *  - MISSED: خلصت الرنة وما حدا رد = "مكالمة فايتة".
 *  - SNOOZE: "بعد ربع ساعة" من إشعار المكالمة الفايتة.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_RING -> ring(context, intent)
            ACTION_DECLINE -> {
                AlarmScheduler.cancelCallBack(context) // رفضت عن قصد، فما في داعي يرجع يتصل
                CallState.clear(context)
                CallNotification.cancel(context)
                CallNotification.cancelOngoing(context)
            }
            ACTION_MISSED -> {
                if (!CallState.takeMissed(context, intent.getLongExtra(EXTRA_TOKEN, 0))) return
                CallNotification.cancel(context)
                if (Prefs.get(context, Prefs.MISSED)) {
                    val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
                    CallNotification.showMissed(context, text, intent.getStringExtra(EXTRA_SPEAK) ?: text)
                }
            }
            ACTION_SNOOZE -> {
                val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
                val speak = intent.getStringExtra(EXTRA_SPEAK) ?: text
                AlarmScheduler.cancelCallBack(context)
                CallNotification.cancelMissed(context)
                AlarmScheduler.snooze(context, text, speak, intent.getIntExtra(EXTRA_MINUTES, 15))
            }
        }
    }

    private fun ring(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
        val speak = intent.getStringExtra(EXTRA_SPEAK) ?: CallNotification.spokenFor(context, id, text)
        val attempt = intent.getIntExtra(EXTRA_ATTEMPT, 0)
        val now = System.currentTimeMillis()

        val stored = ReminderStore.load(context).firstOrNull { it.id == id }
        ReminderStore.remove(context, id) // رنّ، فما عاد إلو داعي بالقائمة

        // إذا بيتكرر: منجدول المرة الجاية
        if (stored != null && stored.repeatDays != 0 && Prefs.get(context, Prefs.REPEAT)) {
            val next = stored.copy(timeMillis = Repeat.next(stored.timeMillis, stored.repeatDays, now))
            ReminderStore.add(context, next)
            AlarmScheduler.schedule(context, next)
        }

        // ساعات الهدوء: ما منرن، منأجّل لآخرها
        if (QuietHours.isQuiet(context, now)) {
            val later = Reminder("quiet_$now", QuietHours.endAfter(context, now), text, speak = speak)
            ReminderStore.add(context, later)
            AlarmScheduler.schedule(context, later)
            Push.notifyChanged(context)
            return
        }
        Push.notifyChanged(context)

        // إذا ما رديت بيرجع يتصل (بينلغى لحالو لما ترد أو ترفض)
        if (Prefs.get(context, Prefs.CALL_BACK) && attempt < Prefs.CALL_BACK_MAX) {
            AlarmScheduler.scheduleCallBack(context, text, speak, attempt + 1)
        }
        CallState.start(context, text, speak)
        CallNotification.showIncoming(context, text, speak)
    }

    companion object {
        const val ACTION_RING = "com.x13labs.remindercall.RING"
        const val ACTION_DECLINE = "com.x13labs.remindercall.DECLINE"
        const val ACTION_MISSED = "com.x13labs.remindercall.MISSED"
        const val ACTION_SNOOZE = "com.x13labs.remindercall.SNOOZE"
        const val EXTRA_ID = "id"
        const val EXTRA_TEXT = "text"
        const val EXTRA_SPEAK = "speak"
        const val EXTRA_ATTEMPT = "attempt"
        const val EXTRA_TOKEN = "token"
        const val EXTRA_MINUTES = "minutes"
    }
}
