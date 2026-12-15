package com.x13labs.remindercall.autoreply

/** توحيد الأسماء لحتى نقارنها: أحرف صغيرة، بلا رموز وإيموجي، ومسافة وحدة بين الكلمات. */
object Names {
    fun normalize(s: String): String =
        s.lowercase()
            .map { if (it.isLetterOrDigit()) it else ' ' }
            .joinToString("")
            .split(' ')
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    private val phone = Regex("""^\+?[\d\s()\-]{7,}$""")

    /** واتساب بيكتب الرقم بدل الاسم إذا الشخص مو محفوظ. */
    fun isPhoneNumber(s: String) = phone.matches(s.trim())

    /** اسم بيخلص بـ bot (احتياط إضافي، البوتات غالباً بلا زر رد أصلاً). */
    fun looksLikeBot(s: String) = normalize(s).replace(" ", "").endsWith("bot")

    fun senderKey(app: ChatApp, sender: String) = app.name + ":" + normalize(sender)
}
