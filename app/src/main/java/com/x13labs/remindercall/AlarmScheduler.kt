package com.x13labs.remindercall

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * المجدوِل: بيحكي مع AlarmManager تبع أندرويد ويقلّو
 * "صحّيني بهالوقت بالزبط وابعت لـ AlarmReceiver".
 */
object AlarmScheduler {

    fun schedule(context: Context, reminder: Reminder, attempt: Int = 0) {
        if (reminder.timeMillis <= System.currentTimeMillis()) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val operation = ringIntent(context, reminder, PendingIntent.FLAG_UPDATE_CURRENT, attempt)!!

        if (canScheduleExact(context)) {
            // setAlarmClock = أقوى نوع منبّه: بيشتغل بالدقيقة حتى لو التلفون نايم (Doze)
            val showIntent = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(reminder.timeMillis, showIntent), operation)
        } else {
            // بلا إذن المنبّه الدقيق: بيرن، بس ممكن يتأخر شوي
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.timeMillis, operation)
        }
    }

    fun cancel(context: Context, reminder: Reminder) {
        val pending = ringIntent(context, reminder, PendingIntent.FLAG_NO_CREATE) ?: return
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending)
        pending.cancel()
    }

    /** "رجاع اتصل": إذا ما رديت، بيرن مرة تانية بعد كم دقيقة. وحدة بس بنفس الوقت. */
    fun scheduleCallBack(context: Context, text: String, speak: String, attempt: Int) {
        val time = System.currentTimeMillis() + CallNotification.RING_TIMEOUT_MS + Prefs.CALL_BACK_MINUTES * 60_000L
        schedule(context, Reminder(CALL_BACK_ID, time, text, speak = speak), attempt)
    }

    fun cancelCallBack(context: Context) = cancel(context, Reminder(CALL_BACK_ID, 0, ""))

    private const val CALL_BACK_ID = "callback"

    /** تأجيل: تذكير جديد بنفس الجملة، بيبيّن بالقائمة وفيك تلغيه. */
    fun snooze(context: Context, text: String, speak: String, minutes: Int) {
        val now = System.currentTimeMillis()
        val r = Reminder("snooze_$now", now + minutes * 60_000L, text, speak = speak)
        ReminderStore.add(context, r)
        schedule(context, r)
        Push.notifyChanged(context)
    }

    /** بعد إعادة تشغيل التلفون أندرويد بينسى كل المنبهات، فمنرجع نجدولهن من المخزن. */
    fun rescheduleAll(context: Context) {
        ReminderStore.load(context).forEach { schedule(context, it) }
    }

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    /** الـ PendingIntent هو "الرسالة المختومة" اللي أندرويد بيبعتها وقت الرنة. */
    private fun ringIntent(context: Context, reminder: Reminder, flag: Int, attempt: Int = 0): PendingIntent? {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(AlarmReceiver.ACTION_RING)
            .putExtra(AlarmReceiver.EXTRA_ID, reminder.id)
            .putExtra(AlarmReceiver.EXTRA_TEXT, reminder.text)
            .putExtra(AlarmReceiver.EXTRA_SPEAK, reminder.speak)
            .putExtra(AlarmReceiver.EXTRA_ATTEMPT, attempt)
        return PendingIntent.getBroadcast(
            context, reminder.id.hashCode(), intent, flag or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
