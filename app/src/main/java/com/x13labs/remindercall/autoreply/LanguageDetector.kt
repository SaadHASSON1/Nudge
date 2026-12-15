package com.x13labs.remindercall.autoreply

import com.google.android.gms.tasks.Tasks
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import java.util.concurrent.TimeUnit

/** ML Kit: بيعرف لغة الرسالة جوّا التلفون، بلا نت. لازم يشتغل برّا الخيط الرئيسي. */
object LanguageDetector {
    private val client by lazy {
        LanguageIdentification.getClient(
            LanguageIdentificationOptions.Builder().setConfidenceThreshold(0.2f).build()
        )
    }

    fun detect(text: String): Detected? = runCatching {
        val list = Tasks.await(client.identifyPossibleLanguages(text), 3, TimeUnit.SECONDS)
        list.maxByOrNull { it.confidence }?.let { Detected(it.languageTag, it.confidence) }
    }.getOrNull()
}
