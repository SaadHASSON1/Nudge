package com.x13labs.remindercall

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

/**
 * بيختار أنقى صوت موجود بالتلفون للمكالمة. محرك Google بيجي بأصوات كتير بجودات مختلفة،
 * وبدون ما نختار، أندرويد بياخد الافتراضي اللي غالباً مو أحلاهن.
 * "تلقائي" = أعلى جودة منزّلة عالتلفون (بتشتغل بلا نت). أو المستخدم بيختار صوت بعينه من الإعدادات.
 */
object Voices {
    private fun key(lang: String) = "voice_$lang"

    fun saved(context: Context, lang: String): String = Prefs.string(context, key(lang))
    fun save(context: Context, lang: String, name: String) = Prefs.setString(context, key(lang), name)

    private fun installed(v: Voice) = TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in (v.features ?: emptySet())

    /** كل أصوات هاللغة، الأحلى أول. */
    fun all(tts: TextToSpeech, lang: String): List<Voice> =
        runCatching { tts.voices }.getOrNull().orEmpty()
            .filter { it.locale.language == lang && installedOrNetwork(it) }
            .sortedWith(
                compareByDescending<Voice> { it.quality }
                    .thenBy { it.isNetworkConnectionRequired }
                    .thenBy { it.latency }
                    .thenBy { it.name }
            )

    private fun installedOrNetwork(v: Voice) = installed(v) || v.isNetworkConnectionRequired

    /** أحلى صوت منزّل (ما بدّه نت). */
    fun best(tts: TextToSpeech, lang: String): Voice? =
        all(tts, lang).firstOrNull { !it.isNetworkConnectionRequired && installed(it) }

    /** الصوت اللي رح نحكي فيه: اختيار المستخدم، وإذا بدّه نت وما في نت، منرجع لأحلى صوت منزّل. */
    fun pick(context: Context, tts: TextToSpeech, lang: String): Voice? {
        val name = saved(context, lang)
        val chosen = if (name.isEmpty()) null else all(tts, lang).firstOrNull { it.name == name }
        if (chosen != null && (!chosen.isNetworkConnectionRequired || online(context))) return chosen
        return best(tts, lang)
    }

    /** لغة الجملة: عربي إذا فيها أحرف عربية، وإلا لغة التلفون. */
    fun langFor(text: String): String = if (Lang.hasArabic(text)) "ar" else Locale.getDefault().language

    fun online(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
