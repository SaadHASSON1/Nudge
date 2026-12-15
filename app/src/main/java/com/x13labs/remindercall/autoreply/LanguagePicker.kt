package com.x13labs.remindercall.autoreply

/**
 * لغة الرد: أول شي اللي بيقوله ML Kit إذا متأكد، بعدين شكل الأحرف،
 * بعدين آخر لغة حكينا فيها مع هالشخص، وبالآخر اللغة الافتراضية.
 */
object LanguagePicker {
    const val MIN_CONFIDENCE = 0.5f
    private const val TURKISH_LETTERS = "çğıöşüÇĞİÖŞÜ"

    fun pick(text: String, detected: Detected?, last: Language?, default: Language): Language {
        val ml = detected?.takeIf { it.confidence >= MIN_CONFIDENCE }?.let { Language.of(it.code) }
        return ml ?: byScript(text) ?: last ?: default
    }

    fun byScript(text: String): Language? = when {
        text.any { it in '؀'..'ۿ' } -> Language.AR
        text.any { it in TURKISH_LETTERS } -> Language.TR
        else -> null
    }
}
