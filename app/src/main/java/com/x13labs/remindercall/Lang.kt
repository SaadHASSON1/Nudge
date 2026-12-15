package com.x13labs.remindercall

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * اللغة: الواجهة بتمشي على لغة التطبيق (عربي أو إنجليزي، حسب التلفون أو اختيارك من إعدادات أندرويد).
 * الكلام بالمكالمة بيمشي على لغة جملة التذكير نفسها.
 */
object Lang {
    /** الواجهة هلق بالعربي؟ */
    fun isArabic(context: Context) = context.resources.configuration.locales[0].language == "ar"

    /** النص فيه حروف عربية؟ */
    fun hasArabic(s: String) = s.any { it in '؀'..'ۿ' }

    /** نصوص التطبيق بلغة معيّنة، للجمل اللي بتنقال بصوت بلغة التذكير. */
    fun speech(context: Context, arabic: Boolean): Context =
        context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(Locale(if (arabic) "ar" else "en")) },
        )

    /** لتنسيق التواريخ: أرقام لاتينية حتى بالعربي (متل باقي التطبيق). */
    fun dateLocale(context: Context): Locale =
        if (isArabic(context)) Locale.forLanguageTag("ar-u-nu-latn") else context.resources.configuration.locales[0]
}
