package com.x13labs.remindercall

import org.json.JSONObject

/**
 * تذكير واحد: إيمتى لازم يرن، وشو الجملة اللي رح تنحكى بالصوت.
 *
 * fromClaude = false يعني إنت ضفته من التطبيق (أو تأجيل).
 * fromClaude = true يعني Claude بعته فوراً عن طريق Firebase.
 */
data class Reminder(
    val id: String,
    val timeMillis: Long,
    val text: String,
    val fromClaude: Boolean = false,
    val speak: String? = null, // الجملة اللي بتنقرا، إذا بدها تكون غير text (متل التأجيل)
    val repeatDays: Int = 0,   // أيام التكرار (بت لكل يوم، متل Calendar.SUNDAY..SATURDAY). 0 = مرة وحدة
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("time", timeMillis)
        .put("text", text)
        .put("claude", fromClaude)
        .apply { if (speak != null) put("speak", speak) }
        .put("rep", repeatDays)

    companion object {
        fun fromJson(o: JSONObject) = Reminder(
            id = o.getString("id"),
            timeMillis = o.getLong("time"),
            text = o.getString("text"),
            fromClaude = o.optBoolean("claude"),
            speak = o.optString("speak").ifEmpty { null },
            repeatDays = o.optInt("rep"),
        )
    }
}
