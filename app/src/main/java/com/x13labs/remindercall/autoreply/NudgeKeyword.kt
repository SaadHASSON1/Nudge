package com.x13labs.remindercall.autoreply

/**
 * كلمة Nudge لحالها، بأي حالة أحرف، حتى لو جنبها كلام عربي أو تركي.
 * "nudge" و "NUDGE!" و "اكتبتلكNudge" و "Nudge'a" بيزبطوا. "nudged" و "nudges" لا.
 */
object NudgeKeyword {
    private val word = Regex("""(?<![\p{IsLatin}\d])nudge(?![\p{IsLatin}\d])""", RegexOption.IGNORE_CASE)

    fun contains(text: String) = word.containsMatchIn(text)
}
