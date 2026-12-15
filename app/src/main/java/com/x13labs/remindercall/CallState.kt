package com.x13labs.remindercall

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * بيتذكّر إذا في مكالمة عم ترن ولسا ما حدا رد عليها،
 * لحتى نعرف بعد ما تخلص الرنة إذا كانت "مكالمة فايتة".
 */
object CallState {
    private const val NAME = "call_state"
    private const val KEY = "ringing_token"

    fun start(context: Context, text: String, speak: String) {
        val token = System.currentTimeMillis()
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putLong(KEY, token).apply()
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(AlarmReceiver.ACTION_MISSED)
            .putExtra(AlarmReceiver.EXTRA_TOKEN, token)
            .putExtra(AlarmReceiver.EXTRA_TEXT, text)
            .putExtra(AlarmReceiver.EXTRA_SPEAK, speak)
        val pi = PendingIntent.getBroadcast(
            context, 77, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val at = token + CallNotification.RING_TIMEOUT_MS + 1500
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (AlarmScheduler.canScheduleExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    /** رديت أو رفضت: ما عادت فايتة. */
    fun clear(context: Context) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putLong(KEY, 0).apply()
        CallNotification.cancelMissed(context)
        DndBypass.restore(context)
    }

    /** true إذا هالرنة لسا ما حدا رد عليها (ومنمسحها). */
    fun takeMissed(context: Context, token: Long): Boolean {
        val prefs = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        if (token == 0L || prefs.getLong(KEY, 0) != token) return false
        prefs.edit().putLong(KEY, 0).apply()
        return true
    }
}
