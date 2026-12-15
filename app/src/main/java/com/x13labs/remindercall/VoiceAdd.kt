package com.x13labs.remindercall

import java.util.Calendar

/**
 * بيفهم تذكير بتقولو بصوتك، متل:
 *  «ذكّرني بكرا الساعة 6 المسا ادرس»
 *  «بعد ساعة اتصل بأمي»
 *  «كل يوم الساعة 9 الصبح خود الدوا»
 *  «يوم الخميس عالساعة 3 ونص عندي موعد»
 * ما في ذكاء اصطناعي: كلمات معروفة وبس. النتيجة بتنعرض عليك قبل ما تنضاف.
 */
object VoiceAdd {

    data class Result(val text: String, val time: Long?, val repeatDays: Int)

    private val fillersStart = setOf(
        "ذكرني", "ذكريني", "ذكرنا", "تذكرني", "خليك", "اتصل", "فيني", "رن", "علي", "عليي", "لو", "سمحت", "بليز",
        "please", "remind", "me", "to", "call",
    )
    private val fillersAfter = setOf("انو", "اني", "انه", "ان", "انك", "بانو", "باني")

    private val dayNames = mapOf(
        "الاحد" to Calendar.SUNDAY, "الاتنين" to Calendar.MONDAY, "الاثنين" to Calendar.MONDAY, "التنين" to Calendar.MONDAY,
        "الثلاثاء" to Calendar.TUESDAY, "التلاتا" to Calendar.TUESDAY, "التلاته" to Calendar.TUESDAY, "الثلاثا" to Calendar.TUESDAY,
        "الاربعاء" to Calendar.WEDNESDAY, "الاربعا" to Calendar.WEDNESDAY, "الخميس" to Calendar.THURSDAY,
        "الجمعه" to Calendar.FRIDAY, "السبت" to Calendar.SATURDAY,
    )
    private val hourWords = mapOf(
        "وحده" to 1, "واحده" to 1, "تنتين" to 2, "اتنين" to 2, "ثنتين" to 2, "تلاته" to 3, "ثلاثه" to 3, "تلات" to 3,
        "اربعه" to 4, "اربع" to 4, "خمسه" to 5, "خمس" to 5, "سته" to 6, "ست" to 6, "سبعه" to 7, "سبع" to 7,
        "تمانيه" to 8, "ثمانيه" to 8, "تمنه" to 8, "تسعه" to 9, "تسع" to 9, "عشره" to 10, "عشر" to 10,
        "حداعش" to 11, "احدعش" to 11, "احداعش" to 11, "اطنعش" to 12, "اتناعش" to 12, "تناعش" to 12,
    )
    private val minuteWords = mapOf("نص" to 30, "ربع" to 15, "عشره" to 10, "خمسه" to 5, "عشرين" to 20, "تلت" to 20)
    private val amWords = setOf("الصبح", "الصباح", "صباحا", "الفجر", "am")
    private val pmWords = setOf("الضهر", "الظهر", "العصر", "المسا", "المساء", "مساء", "بالليل", "الليل", "pm")
    private val clockWords = setOf("الساعه", "عالساعه", "ساعه", "بالساعه")
    private val unitWords = setOf("دقيقه", "دقايق", "دقائق", "دقيقتين", "ساعه", "ساعات", "ساعتين")

    private fun digits(s: String) = s.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("")

    fun parse(spoken: String, now: Long = System.currentTimeMillis()): Result {
        val orig = spoken.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val clock = Regex("^[\\d٠-٩]{1,2}:[\\d٠-٩]{2}$")
        val norm = orig.map { if (clock.matches(it)) digits(it) else digits(VoiceCommands.normalize(it)) }
        val used = BooleanArray(orig.size)
        fun w(i: Int) = norm.getOrNull(i).orEmpty()

        // 1) "ذكّرني ..." بالأول
        var i = 0
        while (i < norm.size && w(i) in fillersStart) { used[i] = true; i++ }

        var dayOffset: Int? = null
        var weekday: Int? = null
        var repeat = 0
        var relativeMin: Int? = null
        var hour: Int? = null
        var minute = 0
        var am = false
        var pm = false

        for (k in norm.indices) {
            if (used[k]) continue
            val t = w(k)
            when {
                // 2) التكرار
                t == "كل" && w(k + 1) == "يوم" -> { repeat = Repeat.EVERY_DAY; used[k] = true; used[k + 1] = true }
                t == "كل" && dayNames.containsKey(w(k + 1)) -> {
                    repeat = repeat or Repeat.bit(dayNames.getValue(w(k + 1))); used[k] = true; used[k + 1] = true
                }
                t == "يوميا" -> { repeat = Repeat.EVERY_DAY; used[k] = true }
                // 3) اليوم
                t == "بعد" && w(k + 1) in setOf("بكرا", "بكره", "بكرى") -> { dayOffset = 2; used[k] = true; used[k + 1] = true }
                t in setOf("بكرا", "بكره", "بكرى", "غدا", "tomorrow") -> { dayOffset = 1; used[k] = true }
                t in setOf("اليوم", "today", "هلق") -> { dayOffset = dayOffset ?: 0; used[k] = true }
                dayNames.containsKey(t) -> {
                    weekday = dayNames.getValue(t); used[k] = true
                    if (k > 0 && w(k - 1) in setOf("يوم", "نهار")) used[k - 1] = true
                }
                // 4) "بعد ساعة" / "بعد 20 دقيقة" / "بعد ربع ساعة"
                t == "بعد" -> {
                    val end = (k + 1..minOf(k + 3, norm.size - 1)).firstOrNull { w(it) in unitWords }
                    if (end != null) {
                        val seg = (k..end).joinToString(" ") { w(it) }
                        VoiceCommands.minutes(seg)?.let { relativeMin = it; for (x in k..end) used[x] = true }
                    }
                }
            }
        }

        // 5) الساعة: «الساعة 6»، «عالساعة 3 ونص»، «6:30»، «الساعة سبعة الا ربع»
        for (k in norm.indices) {
            if (used[k] || hour != null) continue
            val t = w(k)
            val hm = Regex("^(\\d{1,2}):(\\d{2})$").find(t)
            if (hm != null) {
                hour = hm.groupValues[1].toInt(); minute = hm.groupValues[2].toInt(); used[k] = true
                if (k > 0 && w(k - 1) in clockWords) used[k - 1] = true
                continue
            }
            if (t in clockWords) {
                val h = w(k + 1).toIntOrNull() ?: hourWords[w(k + 1)]
                if (h != null && h in 0..23) {
                    hour = h; used[k] = true; used[k + 1] = true
                    var j = k + 2
                    val nx = w(j)
                    when {
                        nx == "و" && (minuteWords.containsKey(w(j + 1)) || w(j + 1).toIntOrNull() != null) -> {
                            minute = minuteWords[w(j + 1)] ?: w(j + 1).toInt(); used[j] = true; used[j + 1] = true; j += 2
                        }
                        nx.startsWith("و") && (minuteWords.containsKey(nx.drop(1)) || nx.drop(1).toIntOrNull() != null) -> {
                            minute = minuteWords[nx.drop(1)] ?: nx.drop(1).toInt(); used[j] = true; j++
                        }
                        nx == "الا" && w(j + 1) == "ربع" -> {
                            hour = (h + 23) % 24; minute = 45; used[j] = true; used[j + 1] = true; j += 2
                        }
                    }
                    if (w(j) == "دقيقه" || w(j) == "دقايق") used[j] = true
                }
            }
        }
        // رقم لحالو جنب "المسا/الصبح": «6 المسا»
        if (hour == null) {
            for (k in norm.indices) {
                if (used[k]) continue
                val h = w(k).toIntOrNull() ?: hourWords[w(k)] ?: continue
                if (h in 1..12 && (w(k + 1) in amWords || w(k + 1) in pmWords)) { hour = h; used[k] = true; break }
            }
        }
        // الصبح / المسا
        for (k in norm.indices) {
            if (used[k]) continue
            if (w(k) in amWords) { am = true; used[k] = true }
            if (w(k) in pmWords) { pm = true; used[k] = true }
        }

        // 6) النص: اللي ضل
        var rest = orig.indices.filter { !used[it] }
        while (rest.isNotEmpty() && w(rest.first()) in fillersAfter) rest = rest.drop(1)
        val text = rest.joinToString(" ") { orig[it] }.trim().ifEmpty { spoken.trim() }

        return Result(text, computeTime(now, dayOffset, weekday, repeat, relativeMin, hour, minute, am, pm), repeat)
    }

    private fun computeTime(
        now: Long, dayOffset: Int?, weekday: Int?, repeat: Int, relativeMin: Int?,
        hour: Int?, minute: Int, am: Boolean, pm: Boolean,
    ): Long? {
        if (relativeMin != null && hour == null) return now + relativeMin * 60_000L
        if (hour == null) return null

        val day = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            when {
                dayOffset != null -> add(Calendar.DAY_OF_YEAR, dayOffset)
                weekday != null -> while (get(Calendar.DAY_OF_WEEK) != weekday) add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        fun at(h: Int) = (day.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, minute)
        }.timeInMillis

        val h24 = when {
            pm && hour < 12 -> hour + 12
            am && hour == 12 -> 0
            am || pm || hour > 12 -> hour
            else -> null // ما قلت صبح ولا مسا
        }
        val explicitDay = dayOffset != null && dayOffset > 0 || weekday != null
        var t = when {
            h24 != null -> at(h24)
            explicitDay -> at(if (hour in 7..11) hour else (hour + 12) % 24) // «بكرا الساعة 6» = 6 المسا
            else -> listOf(at(hour), at((hour + 12) % 24)).filter { it > now }.minOrNull() ?: at(hour)
        }
        if (t <= now) t = (Calendar.getInstance().apply { timeInMillis = t; add(Calendar.DAY_OF_YEAR, if (weekday != null) 7 else 1) }).timeInMillis
        return if (repeat != 0) Repeat.align(t, repeat) else t
    }
}
