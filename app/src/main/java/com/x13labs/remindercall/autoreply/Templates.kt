package com.x13labs.remindercall.autoreply

/**
 * نصوص الرد. المستخدم بيقدر يغيّرها كلها من الإعدادات.
 * {name} بيتبدّل باسمه من الإعدادات، وإذا ما في اسم بيتبدّل بكلمة عامة.
 */
object Templates {
    val DEFAULT_REPLY = mapOf(
        Language.AR to "رد آلي: {name} في وقت دراسة الآن. إذا كان الأمر ضرورياً، اكتب كلمة Nudge وستصله رسالتك فوراً ليراها ويرد عليك.",
        Language.EN to "Automated reply: {name} is studying right now. If it's urgent, send the word Nudge and your message will be forwarded right away so they can see it and reply.",
        Language.TR to "Otomatik yanıt: {name} şu an ders çalışıyor. Acil bir durum varsa Nudge yazın; mesajınız hemen iletilecek ve size dönüş yapılacak.",
    )

    val DEFAULT_CONFIRM = mapOf(
        Language.AR to "تم التنبيه، سيرى {name} رسالتك قريباً.",
        Language.EN to "Done, {name} has been alerted and will see your message soon.",
        Language.TR to "Tamam, {name} uyarıldı ve mesajınızı yakında görecek.",
    )

    private val NO_NAME = mapOf(
        Language.AR to "صاحب هذا الرقم",
        Language.EN to "the owner of this number",
        Language.TR to "numara sahibi",
    )

    fun render(template: String, name: String, language: Language): String =
        template.replace("{name}", name.trim().ifEmpty { NO_NAME.getValue(language) }).trim()

    fun reply(config: Config, language: Language) =
        render(config.replies[language] ?: DEFAULT_REPLY.getValue(language), config.name, language)

    fun confirm(config: Config, language: Language) =
        render(config.confirms[language] ?: DEFAULT_CONFIRM.getValue(language), config.name, language)

    /** كل النصوص اللي ممكن نبعتها، لحتى ما نرد على ردّنا إذا رجع. */
    fun allRendered(config: Config): List<String> =
        Language.entries.flatMap { listOf(reply(config, it), confirm(config, it)) }
}
