package com.x13labs.remindercall

import java.util.Calendar

/** التكرار: كل يوم، أيام الدوام، أو أيام بتختارها. */
object Repeat {
    val DAYS = listOf(
        Calendar.MONDAY to "الإثنين", Calendar.TUESDAY to "التلاتا", Calendar.WEDNESDAY to "الأربعا",
        Calendar.THURSDAY to "الخميس", Calendar.FRIDAY to "الجمعة", Calendar.SATURDAY to "السبت", Calendar.SUNDAY to "الأحد",
    )
    val EVERY_DAY = DAYS.fold(0) { m, d -> m or bit(d.first) }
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

    fun label(mask: Int): String = when (mask) {
        0 -> "مرة وحدة"
        EVERY_DAY -> "كل يوم"
        WORK_DAYS -> "أيام الدوام"
        else -> "كل " + DAYS.filter { has(mask, it.first) }.joinToString("، ") { it.second }
    }
}
