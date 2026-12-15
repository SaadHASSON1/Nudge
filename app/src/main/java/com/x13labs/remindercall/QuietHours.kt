package com.x13labs.remindercall

import android.content.Context
import java.util.Calendar

/** ساعات الهدوء: إذا إجا تذكير فيها، ما بيرن، بيتأجّل لآخرها. */
object QuietHours {

    fun enabled(context: Context) = Prefs.get(context, Prefs.QUIET)

    private fun minuteOfDay(millis: Long) = Calendar.getInstance().run {
        timeInMillis = millis
        get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE)
    }

    fun isQuiet(context: Context, millis: Long): Boolean {
        if (!enabled(context)) return false
        val s = Prefs.int(context, Prefs.QUIET_START)
        val e = Prefs.int(context, Prefs.QUIET_END)
        val m = minuteOfDay(millis)
        return when {
            s == e -> false
            s < e -> m in s until e
            else -> m >= s || m < e // متل من 11 بالليل لـ 7 الصبح
        }
    }

    /** أول وقت بعد [millis] بتخلص فيه ساعات الهدوء. */
    fun endAfter(context: Context, millis: Long): Long {
        val e = Prefs.int(context, Prefs.QUIET_END)
        val c = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, e / 60)
            set(Calendar.MINUTE, e % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= millis) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    fun format(minute: Int, ar: Boolean): String {
        val h = minute / 60
        val m = minute % 60
        val h12 = if (h % 12 == 0) 12 else h % 12
        val period = if (!ar) {
            if (h < 12) "AM" else "PM"
        } else when (h) {
            in 0..4 -> "ليلاً"
            in 5..11 -> "صباحاً"
            in 12..14 -> "ظهراً"
            in 15..17 -> "عصراً"
            in 18..20 -> "مساءً"
            else -> "ليلاً"
        }
        return if (m == 0) "$h12 $period" else String.format(java.util.Locale.US, "%d:%02d %s", h12, m, period)
    }
}
