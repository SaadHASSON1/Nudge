package com.x13labs.remindercall.autoreply

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * إعدادات الرد التلقائي، والحالة (مين رديت عليه وإيمتى)، وسجل القرارات.
 * ولا شي هون فيه نص رسالة: بس اسم المرسل، التطبيق، الوقت، اللغة والقرار.
 */
class AutoReplyStore(context: Context) {
    private val app = context.applicationContext
    private val cfg = app.getSharedPreferences("autoreply", Context.MODE_PRIVATE)
    private val st = app.getSharedPreferences("autoreply_state", Context.MODE_PRIVATE)
    private val logPrefs = app.getSharedPreferences("autoreply_log", Context.MODE_PRIVATE)

    // ───────── الإعدادات ─────────

    /** فحص سريع قبل أي شغل، لحتى ما نصرف بطارية إذا الميزة مطفية. */
    fun enabled() = cfg.getBoolean(K_ENABLED, false)

    fun config(): Config = Config(
        enabled = cfg.getBoolean(K_ENABLED, false),
        scheduleOn = cfg.getBoolean(K_SCHEDULE, false),
        startMinute = cfg.getInt(K_START, 8 * 60),
        endMinute = cfg.getInt(K_END, 23 * 60),
        useContacts = cfg.getBoolean(K_CONTACTS, true),
        manualNames = cfg.getStringSet(K_NAMES, emptySet()).orEmpty().toSet(),
        replyUnsaved = cfg.getBoolean(K_UNSAVED, false),
        whatsappBusiness = cfg.getBoolean(K_W4B, false),
        rateLimitMinutes = rateMinutes(),
        nudgeGapMinutes = cfg.getInt(K_GAP, 10),
        nudgeWindowMinutes = cfg.getInt(K_WINDOW, 30),
        dryRun = cfg.getBoolean(K_DRY, true),
        defaultLanguage = Language.of(cfg.getString(K_LANG, null)) ?: Language.AR,
        name = com.x13labs.remindercall.Prefs.string(app, com.x13labs.remindercall.Prefs.USER_NAME), // اسمك من الإعدادات
        replies = Language.entries.associateWith { template(K_REPLY, it) },
        confirms = Language.entries.associateWith { template(K_CONFIRM, it) },
    )

    /** النسخ القديمة كانت تحفظ الساعات بـ K_RATE. */
    fun rateMinutes(): Int = cfg.getInt(K_RATE_MIN, cfg.getInt(K_RATE, 6) * 60)

    fun template(kind: String, lang: Language): String =
        cfg.getString(kind + lang.code, null)
            ?: (if (kind == K_REPLY) Templates.DEFAULT_REPLY else Templates.DEFAULT_CONFIRM).getValue(lang)

    fun setTemplate(kind: String, lang: Language, text: String?) {
        cfg.edit().apply { if (text == null) remove(kind + lang.code) else putString(kind + lang.code, text) }.apply()
    }

    fun bool(key: String, default: Boolean) = cfg.getBoolean(key, default)
    fun setBool(key: String, v: Boolean) {
        val was = cfg.getBoolean(key, false)
        cfg.edit().putBoolean(key, v).commit()
        if (key == K_ENABLED && was != v) {
            // طفيت الدراسة: إشعار بمين بعتلك. شغّلتها من جديد: منبلّش قائمة جديدة.
            if (v) StudyInbox.clear(app) else StudyInbox.report(app)
        }
        // الويدجيت بيبيّن وضع الدراسة والتجربة
        if (key == K_ENABLED || key == K_DRY) com.x13labs.remindercall.NudgeWidget.refresh(app)
    }
    fun int(key: String, default: Int) = cfg.getInt(key, default)
    fun setInt(key: String, v: Int) = cfg.edit().putInt(key, v).apply()
    fun string(key: String) = cfg.getString(key, "").orEmpty()
    fun setString(key: String, v: String) = cfg.edit().putString(key, v).apply()
    fun names(): List<String> = cfg.getStringSet(K_NAMES, emptySet()).orEmpty().sortedBy { it.lowercase() }
    fun setNames(v: Collection<String>) = cfg.edit().putStringSet(K_NAMES, v.toSet()).apply()

    /**
     * نسخة 2.3 كان فيها رسالة وحدة بتنترجم. إذا كتبت رسالة هونيك، منحطها بلغتها هون،
     * ومنمسح ملفات الترجمة اللي نزلت (كل وحدة تقريباً 30 ميغا).
     */
    fun migrateFromTranslation() {
        if (cfg.getBoolean("migrated_24", false)) return
        val e = cfg.edit()
        val lang = cfg.getString("default_lang", null)?.let { Language.of(it) } ?: Language.AR
        cfg.getString("reply_text", null)?.let { if (!cfg.contains(K_REPLY + lang.code)) e.putString(K_REPLY + lang.code, it) }
        cfg.getString("confirm_text", null)?.let { if (!cfg.contains(K_CONFIRM + lang.code)) e.putString(K_CONFIRM + lang.code, it) }
        e.remove("reply_text").remove("confirm_text").putBoolean("migrated_24", true).apply()
        app.deleteSharedPreferences("autoreply_translations")
        listOf(app.filesDir, app.noBackupFilesDir, app.cacheDir).forEach { dir ->
            dir.listFiles()?.filter { it.name.contains("translate", ignoreCase = true) }?.forEach { it.deleteRecursively() }
        }
    }

    /** لما تطفي التجربة: الأوقات اللي انسجّلت بالتجربة ما بتمنع الردود الحقيقية. */
    fun clearLimits() = st.edit().clear().apply()

    // ───────── الحالة ─────────

    val state: AutoReplyState = object : AutoReplyState {
        override fun lastHandled(conversation: String) = st.getLong("h:$conversation", 0)
        override fun setLastHandled(conversation: String, time: Long) = st.edit().putLong("h:$conversation", time).apply()
        override fun lastReply(sender: String) = st.getLong("r:$sender", 0)
        override fun setLastReply(sender: String, time: Long) = st.edit().putLong("r:$sender", time).apply()
        override fun lastNudge(sender: String) = st.getLong("n:$sender", 0)
        override fun setLastNudge(sender: String, time: Long) = st.edit().putLong("n:$sender", time).apply()
        override fun lastLanguage(sender: String) = Language.of(st.getString("l:$sender", null))
        override fun setLastLanguage(sender: String, language: Language) = st.edit().putString("l:$sender", language.code).apply()
    }

    // ───────── السجل (7 أيام بس) ─────────

    data class Entry(
        val time: Long, val app: String, val sender: String, val language: String?,
        val kind: String, val reason: String?, val dryRun: Boolean,
    )

    @Synchronized
    fun log(e: Entry) {
        val keep = entries().filter { it.time > System.currentTimeMillis() - LOG_DAYS_MS }.takeLast(LOG_MAX - 1) + e
        save(keep)
    }

    fun entries(): List<Entry> {
        val arr = runCatching { JSONArray(logPrefs.getString("entries", "[]")) }.getOrElse { JSONArray() }
        val min = System.currentTimeMillis() - LOG_DAYS_MS
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Entry(
                o.optLong("t"), o.optString("app"), o.optString("sender"),
                o.optString("lang").ifEmpty { null }, o.optString("kind"),
                o.optString("reason").ifEmpty { null }, o.optBoolean("dry"),
            )
        }.filter { it.time > min }
    }

    /** بيمسح السجلات الأقدم من 7 أيام (منناديها كل ما تنفتح الشاشة). */
    fun purge() = save(entries())

    fun clearLog() = logPrefs.edit().remove("entries").apply()

    private fun save(list: List<Entry>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().apply {
                put("t", it.time); put("app", it.app); put("sender", it.sender)
                put("lang", it.language ?: ""); put("kind", it.kind)
                put("reason", it.reason ?: ""); put("dry", it.dryRun)
            })
        }
        logPrefs.edit().putString("entries", arr.toString()).apply()
    }

    companion object {
        const val K_ENABLED = "enabled"
        const val K_SCHEDULE = "schedule_on"
        const val K_START = "start_minute"
        const val K_END = "end_minute"
        const val K_CONTACTS = "use_contacts"
        const val K_NAMES = "manual_names"
        const val K_UNSAVED = "reply_unsaved"
        const val K_W4B = "whatsapp_business"
        const val K_RATE = "rate_hours"
        const val K_RATE_MIN = "rate_minutes"
        const val K_GAP = "nudge_gap"
        const val K_WINDOW = "nudge_window"
        const val K_DRY = "dry_run"
        const val K_LANG = "default_lang"
        const val K_REPLY = "reply_"
        const val K_CONFIRM = "confirm_"

        private const val LOG_DAYS_MS = 7 * 24 * 3_600_000L
        private const val LOG_MAX = 300
    }
}
