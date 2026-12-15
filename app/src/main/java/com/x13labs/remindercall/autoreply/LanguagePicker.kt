package com.x13labs.remindercall.autoreply

/**
 * لغة الرد (أي لغة، مو بس العربي والإنجليزي والتركي):
 * أول شي اللي بيقوله ML Kit إذا متأكد، بعدين شكل الأحرف،
 * بعدين آخر لغة حكينا فيها مع هالشخص، وبالآخر لغة رسالة المستخدم نفسها.
 */
object LanguagePicker {
    const val MIN_CONFIDENCE = 0.5f
    private const val TURKISH_LETTERS = "çğıöşüÇĞİÖŞÜ"

    fun pick(text: String, detected: Detected?, last: String?, default: String): String {
        val ml = detected?.takeIf { it.confidence >= MIN_CONFIDENCE && it.code != "und" }?.code
        return ml ?: byScript(text) ?: last ?: default
    }

    fun byScript(text: String): String? = when {
        text.any { it in '\u0600'..'\u06FF' } -> "ar"
        text.any { it in TURKISH_LETTERS } -> "tr"
        else -> null
    }
}
