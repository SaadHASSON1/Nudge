package com.x13labs.remindercall

import java.util.Calendar

/** التكرار: كل يوم، أيام الدوام، أو أيام بتختارها. */
object Repeat {
    val DAYS = listOf(
        Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY,
        Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY,
    )
    private val arNames = mapOf(
        Calendar.MONDAY to "الإثنين", Calendar.TUESDAY to "الثلاثاء", Calendar.WEDNESDAY to "الأربعاء",
        Calendar.THURSDAY to "الخميس", Calendar.FRIDAY to "الجمعة", Calendar.SATURDAY to "السبت", Calendar.SUNDAY to "الأحد",
    )
    private val enNames = mapOf(
        Calendar.MONDAY to "Monday", Calendar.TUESDAY to "Tuesday", Calendar.WEDNESDAY to "Wednesday",
        Calendar.THURSDAY to "Thursday", Calendar.FRIDAY to "Friday", Calendar.SATURDAY to "Saturday", Calendar.SUNDAY to "Sunday",
    )
    val EVERY_DAY = DAYS.fold(0) { m, d -> m or bit(d) }
    val WORK_DAYS = listOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY)
        .fold(0) { m, d -> m or bit(d) }

    fun bit(dayOfWeek: Int) = 1 shl dayOfWeek
    fun has(mask: Int, dayOfWeek: Int) = mask and bit(dayOfWeek) != 0

    /** أول وقت بعد [after] بنفس الساعة والدقيقة، بيوم من أيام التكرار. */
    fun next(time: Long, mask: Int, after: Long): Long {
        if (mask == 0) return time
        val c = Calendar.getInstance().apply { timeInMillis = time }
        var guard = 0
        while ((c.timeInMillis <= after || !has(mask, c.get(Calendar.DAY_OF_WEEK))) && guard++ < 800) {
            c.add(Calendar.DAY_OF_YEAR, 1)
        }
        return c.timeInMillis
    }

    /** إذا اليوم اللي اخترته مو من أيام التكرار، منقدّمه لأول يوم منها. */
    fun align(time: Long, mask: Int) = if (mask == 0) time else next(time, mask, time - 1)

    fun dayName(day: Int, ar: Boolean): String = (if (ar) arNames else enNames).getValue(day)

    fun label(mask: Int, ar: Boolean): String = when (mask) {
        0 -> if (ar) "مرة واحدة" else "Once"
        EVERY_DAY -> if (ar) "كل يوم" else "Every day"
        WORK_DAYS -> if (ar) "أيام العمل" else "Weekdays"
        else -> {
            val days = DAYS.filter { has(mask, it) }
            if (ar) "كل " + days.joinToString(" و") { dayName(it, true) }
            else "Every " + days.joinToString(", ") { dayName(it, false).take(3) }
        }
    }
}
