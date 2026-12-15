package com.x13labs.remindercall.autoreply

/*
 * الرد التلقائي: كلشي بهالملف والملفات اللي جنبه Kotlin صافي بلا أندرويد،
 * لحتى نقدر نختبر كل قرار باختبارات عادية.
 */

enum class ChatApp { WHATSAPP, WHATSAPP_BUSINESS, TELEGRAM }

enum class Language(val code: String) {
    AR("ar"), EN("en"), TR("tr");

    companion object {
        fun of(code: String?): Language? = entries.firstOrNull { it.code == code }
    }
}

/** آخر رسالة بالإشعار، بعد ما فهمناه. النص بيضل بالذاكرة بس. */
data class Incoming(
    val app: ChatApp,
    val conversation: String,   // مفتاح المحادثة (بيتضمّن التطبيق)
    val sender: String,         // الاسم اللي بيطلع بالإشعار
    val text: String,
    val time: Long,             // وقت الرسالة (ملي ثانية)
    val isGroup: Boolean,
    val isSummary: Boolean,     // إشعار ملخّص متل "5 رسائل جديدة"
    val hasReplyAction: Boolean,
    val fromSelf: Boolean,      // رسالة إنت بعتّها
)

/** نتيجة كاشف اللغة (ML Kit): رمز اللغة وقديش متأكد. */
data class Detected(val code: String, val confidence: Float)

data class Config(
    val enabled: Boolean = false,
    val scheduleOn: Boolean = false,
    val startMinute: Int = 8 * 60,
    val endMinute: Int = 23 * 60,
    val useContacts: Boolean = true,
    val manualNames: Set<String> = emptySet(),
    val replyUnsaved: Boolean = false,
    val whatsappBusiness: Boolean = false,
    /** رد واحد لكل شخص كل هالقد دقيقة. */
    val rateLimitMinutes: Int = 360,
    /** أقل وقت بين رنتين Nudge من نفس الشخص. 0 = بيرن مع كل Nudge. */
    val nudgeGapMinutes: Int = 10,
    val nudgeWindowMinutes: Int = 30,
    val dryRun: Boolean = true,
    val defaultLanguage: Language = Language.AR,
    val name: String = "",
    val replies: Map<Language, String> = Templates.DEFAULT_REPLY,
    val confirms: Map<Language, String> = Templates.DEFAULT_CONFIRM,
)

enum class Reason {
    OFF, OUTSIDE_SCHEDULE, APP_OFF,
    GROUP, SUMMARY,
    NO_REPLY_ACTION,
    NOT_ALLOWED, BOT,
    OWN_MESSAGE, ECHO, ALREADY_HANDLED, OLD_MESSAGE, EMPTY,
    RATE_LIMITED,
}

sealed class Decision {
    data class Skip(val reason: Reason) : Decision()
    data class Reply(val language: Language, val text: String) : Decision()
    /** كتب "Nudge": منرن، ومنرد بتأكيد. */
    data class Nudge(val language: Language, val confirmText: String) : Decision()
}

/** اللي لازم نتذكّره بين الرسائل. ما فيه ولا نص رسالة. */
interface AutoReplyState {
    fun lastHandled(conversation: String): Long
    fun setLastHandled(conversation: String, time: Long)
    fun lastReply(sender: String): Long
    fun setLastReply(sender: String, time: Long)
    fun lastNudge(sender: String): Long
    fun setLastNudge(sender: String, time: Long)
    fun lastLanguage(sender: String): Language?
    fun setLastLanguage(sender: String, language: Language)
}
