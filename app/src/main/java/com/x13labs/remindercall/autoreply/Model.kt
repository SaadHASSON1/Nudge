package com.x13labs.remindercall.autoreply

/*
 * الرد التلقائي: كلشي بهالملف والملفات اللي جنبه Kotlin صافي بلا أندرويد،
 * لحتى نقدر نختبر كل قرار باختبارات عادية.
 */

enum class ChatApp { WHATSAPP, WHATSAPP_BUSINESS, TELEGRAM }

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
    val rateLimitHours: Int = 6,
    val nudgeWindowMinutes: Int = 30,
    val dryRun: Boolean = true,
    val name: String = "",
    /** رسالة الرد ورسالة التأكيد، بلغة وحدة يختارها المستخدم. التطبيق بيترجمها للغة المرسل. */
    val reply: String = Templates.DEFAULT_REPLY,
    val confirm: String = Templates.DEFAULT_CONFIRM,
    /** لغة الرسالتين (رمز متل ar أو en). إذا ما عرفنا لغة المرسل، منبعت بهاللغة. */
    val messageLanguage: String = "ar",
    /** ترجمات انبعتت قبل، لحتى نعرف ردّنا إذا رجعلنا. */
    val knownTexts: Set<String> = emptySet(),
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
    /** text بلغة رسالة المستخدم؛ التطبيق بيترجمه لـ language قبل ما يبعته. */
    data class Reply(val language: String, val text: String) : Decision()
    /** كتب "Nudge": منرن، ومنرد بتأكيد. */
    data class Nudge(val language: String, val confirmText: String) : Decision()
}

/** اللي لازم نتذكّره بين الرسائل. ما فيه ولا نص رسالة. */
interface AutoReplyState {
    fun lastHandled(conversation: String): Long
    fun setLastHandled(conversation: String, time: Long)
    fun lastReply(sender: String): Long
    fun setLastReply(sender: String, time: Long)
    fun lastNudge(sender: String): Long
    fun setLastNudge(sender: String, time: Long)
    fun lastLanguage(sender: String): String?
    fun setLastLanguage(sender: String, language: String)
}
