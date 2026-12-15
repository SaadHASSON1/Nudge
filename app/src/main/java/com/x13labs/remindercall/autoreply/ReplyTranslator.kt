package com.x13labs.remindercall.autoreply

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.concurrent.TimeUnit

/**
 * بيترجم رسالة الرد (اللي كتبها المستخدم) للغة المرسل، جوّا التلفون.
 * بيترجم رسالة المستخدم بس، مش رسائل الناس. أول مرة بلغة جديدة بينزّل ملفها من Google،
 * وبعدين بتشتغل بلا نت. الترجمات بتنحفظ لحتى ما نترجم نفس الشي مرتين.
 * كلمة Nudge بتضل متل ما هي بكل اللغات.
 */
object ReplyTranslator {

    private fun cache(context: Context) =
        context.applicationContext.getSharedPreferences("autoreply_translations", Context.MODE_PRIVATE)

    fun supported(code: String) = TranslateLanguage.fromLanguageTag(code) != null

    /** بيرجّع الترجمة، أو النص نفسه إذا ما قدر (لغة مو مدعومة، ما في نت أول مرة...). لازم برّا الخيط الرئيسي. */
    fun translate(context: Context, text: String, from: String, to: String, waitForDownloadSec: Long = 90): String {
        if (from == to || text.isBlank()) return text
        val key = "$from>$to|${text.hashCode()}"
        cache(context).getString(key, null)?.let { return it }

        val src = TranslateLanguage.fromLanguageTag(from) ?: return text
        val tgt = TranslateLanguage.fromLanguageTag(to) ?: return text
        val translator = Translation.getClient(
            TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(tgt).build()
        )
        return try {
            Tasks.await(translator.downloadModelIfNeeded(DownloadConditions.Builder().build()), waitForDownloadSec, TimeUnit.SECONDS)
            // منترجم الكلام اللي حوالين كلمة Nudge، والكلمة نفسها بتضل بمحلها
            val out = text.split(NUDGE).joinToString(" Nudge ") { part ->
                if (part.isBlank()) "" else Tasks.await(translator.translate(part.trim()), 15, TimeUnit.SECONDS)
            }.replace(Regex(" {2,}"), " ").trim()
            cache(context).edit().putString(key, out).apply()
            out
        } catch (e: Exception) {
            text
        } finally {
            translator.close()
        }
    }

    /** كل الترجمات المحفوظة (هي نصوصنا نحنا، لحتى نعرف ردّنا إذا رجعلنا). */
    fun known(context: Context): Set<String> =
        cache(context).all.values.filterIsInstance<String>().toSet()

    fun clear(context: Context) = cache(context).edit().clear().apply()

    private val NUDGE = Regex("""(?<![\p{IsLatin}\d])nudge(?![\p{IsLatin}\d])""", RegexOption.IGNORE_CASE)
}
