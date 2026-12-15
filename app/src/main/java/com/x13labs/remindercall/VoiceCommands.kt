package com.x13labs.remindercall

/**
 * بيفهم شو قلت بالمكالمة. ما في ذكاء اصطناعي: كلمات معروفة وبس.
 *  «ذكّرني بعد ربع ساعة» / «أجّلها ساعة» = تأجيل
 *  «عيد» / «شو؟» / «ما سمعت» = عيد الجملة
 *  «خلص» / «تمام» / «عملتها» / «باي» = سكّر
 */
object VoiceCommands {

    sealed class Command {
        data class Snooze(val minutes: Int) : Command()
        object Repeat : Command()
        object Done : Command()
        object Unknown : Command()
    }

    private val snoozeWords = listOf("ذكرني", "ذكريني", "رجاع", "ارجع", "اتصل", "رن", "اجل", "بعد", "later", "remind", "snooze", "call me")
    private val repeatWords = listOf("عيد", "اعيد", "كرر", "شو", "ما سمعت", "مره تانيه", "مره ثانيه", "repeat", "again", "what")
    private val doneWords = listOf(
        "خلص", "خلاص", "تمام", "ماشي", "عملت", "عملتها", "سويت", "اوكي", "اوك", "طيب", "منيح", "شكرا", "باي", "سكر", "يسلمو",
        "done", "ok", "okay", "thanks", "thank you", "bye", "got it",
    )

    /** بيشيل التشكيل والهمزات لحتى «ذكّرني» و«ذكرني» يصيروا نفس الشي. */
    fun normalize(s: String): String = s.lowercase()
        .replace(Regex("[ً-ْـ]"), "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace('ة', 'ه').replace('ى', 'ي')
        .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
        .replace(Regex("\\s+"), " ").trim()

    fun parse(candidates: List<String>): Command {
        for (raw in candidates) {
            val t = normalize(raw)
            val words = t.split(' ')
            fun has(w: String) = if (' ' in w) t.contains(w) else words.any { it == w || it == "و$w" }
            val minutes = minutes(t)
            if (minutes != null || snoozeWords.any { has(it) }) return Command.Snooze(minutes ?: 10)
            if (repeatWords.any { has(it) }) return Command.Repeat
            if (doneWords.any { has(it) }) return Command.Done
        }
        return Command.Unknown
    }

    private val numberWords = mapOf(
        "دقيقه" to 1, "دقيقتين" to 2, "تلات" to 3, "ثلاث" to 3, "تلاته" to 3, "ثلاثه" to 3, "اربع" to 4, "اربعه" to 4,
        "خمس" to 5, "خمسه" to 5, "ست" to 6, "سته" to 6, "سبع" to 7, "سبعه" to 7, "تمن" to 8, "ثمان" to 8, "تمانيه" to 8,
        "تسع" to 9, "تسعه" to 9, "عشر" to 10, "عشره" to 10, "ربع" to 15, "عشرين" to 20, "تلاتين" to 30, "ثلاثين" to 30,
        "اربعين" to 40, "خمسين" to 50, "five" to 5, "ten" to 10, "fifteen" to 15, "twenty" to 20, "thirty" to 30,
    )

    /** «بعد ربع ساعة» = 15، «نص ساعة» = 30، «ساعة» = 60، «ساعتين» = 120، «20 دقيقة» = 20. */
    fun minutes(t: String): Int? {
        val words = t.split(' ')
        val num = Regex("\\d+").find(t.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString(""))?.value?.toIntOrNull()
        val hourWord = words.any { it in listOf("ساعه", "hour", "hours") }
        return when {
            "ساعتين" in words || "two hours" in t -> 120
            "ربع" in words && hourWord -> 15
            ("نص" in words || "نصف" in words || "half" in words) && hourWord -> 30
            "ساعه" in words && "الا ربع" in t -> 45
            hourWord && num != null -> num * 60
            num != null -> num
            hourWord -> 60
            else -> words.firstNotNullOfOrNull { numberWords[it] }
        }?.coerceIn(1, 24 * 60)
    }

    fun minutesLabel(m: Int): String = when (m) {
        15 -> "ربع ساعة"
        30 -> "نص ساعة"
        45 -> "تلت ارباع الساعة"
        60 -> "ساعة"
        120 -> "ساعتين"
        1 -> "دقيقة"
        2 -> "دقيقتين"
        else -> if (m % 60 == 0) "${m / 60} ساعات" else if (m in 3..10) "$m دقايق" else "$m دقيقة"
    }
}
