package com.x13labs.remindercall

import android.content.Context

/** خيارات التطبيق اللي بتتغيّر من شاشة الإعدادات. */
object Prefs {
    private const val NAME = "settings"

    const val VOICE = "voice_commands"       // بيسمعك بعد ما يخلص الكلام
    const val CALL_BACK = "call_back"        // بيرجع يتصل إذا ما رديت
    const val SPEAKER = "start_speaker"      // بيبلّش عالمكبّر بدل سماعة الأدن
    const val TWICE = "say_twice"            // بيقول الجملة مرتين
    const val SLOW = "slow_speech"           // حكي أبطأ شوي
    const val BYPASS_DND = "bypass_dnd"      // بيرن حتى لو عدم الإزعاج شغّال

    // الميزات (كل وحدة فيك تطفيها)
    const val REPEAT = "feature_repeat"      // تذكيرات بتتكرر
    const val MISSED = "feature_missed"      // إشعار "مكالمة فايتة"
    const val EDIT = "feature_edit"          // تعديل التذكير
    const val VOICE_ADD = "feature_voice_add" // تضيف تذكير بصوتك
    const val QUIET = "feature_quiet"        // ساعات الهدوء
    const val QUIET_START = "quiet_start"    // دقيقة من اليوم
    const val QUIET_END = "quiet_end"
    const val USER_NAME = "user_name"        // اسمك، لحتى يقول «كيفك <اسمك>؟»

    const val GUIDE_DONE = "guide_done"      // خلّص بطاقات ربط Claude أو أخفاها

    private val defaults = mapOf(
        VOICE to true, CALL_BACK to true, SPEAKER to false, TWICE to false, SLOW to false,
        REPEAT to true, MISSED to true, EDIT to true, VOICE_ADD to true, QUIET to false,
    )
    private val intDefaults = mapOf(QUIET_START to 0, QUIET_END to 8 * 60) // من 12 بالليل لـ 8 الصبح

    const val CALL_BACK_MINUTES = 5
    const val CALL_BACK_MAX = 2

    fun get(context: Context, key: String): Boolean =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).getBoolean(key, defaults[key] ?: false)

    fun int(context: Context, key: String): Int =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).getInt(key, intDefaults[key] ?: 0)

    fun setInt(context: Context, key: String, value: Int) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putInt(key, value).apply()
    }

    fun string(context: Context, key: String): String =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).getString(key, "").orEmpty()

    fun setString(context: Context, key: String, value: String) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putString(key, value).apply()
    }

    fun set(context: Context, key: String, value: Boolean) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putBoolean(key, value).apply()
    }
}
