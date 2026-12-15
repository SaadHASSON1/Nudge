package com.x13labs.remindercall.autoreply

/**
 * رسالة الرد ورسالة التأكيد. المستخدم بيكتبهن بلغة وحدة، والتطبيق بيترجمهن للغة المرسل.
 * {name} بيتبدّل باسمه من الإعدادات، وإذا ما في اسم بيتبدّل بكلمة عامة.
 */
object Templates {
    const val DEFAULT_REPLY =
        "رد آلي: {name} في وقت دراسة الآن. إذا كان الأمر ضرورياً، اكتب كلمة Nudge وستصله رسالتك فوراً ليراها ويرد عليك."
    const val DEFAULT_CONFIRM = "تم التنبيه، سيرى {name} رسالتك قريباً."

    const val DEFAULT_REPLY_EN =
        "Automated reply: {name} is studying right now. If it's urgent, send the word Nudge and your message will be forwarded right away so they can see it and reply."
    const val DEFAULT_CONFIRM_EN = "Done, {name} has been alerted and will see your message soon."

    private val NO_NAME = mapOf(
        "ar" to "صاحب الحساب",
        "en" to "the account owner",
        "tr" to "hesap sahibi",
    )

    fun render(template: String, name: String, language: String): String =
        template.replace("{name}", name.trim().ifEmpty { NO_NAME[language] ?: NO_NAME.getValue("en") }).trim()

    fun reply(config: Config) = render(config.reply, config.name, config.messageLanguage)

    fun confirm(config: Config) = render(config.confirm, config.name, config.messageLanguage)

    /** كل النصوص اللي ممكن نبعتها، لحتى ما نرد على ردّنا إذا رجع. */
    fun allSent(config: Config): List<String> = listOf(reply(config), confirm(config)) + config.knownTexts
}
