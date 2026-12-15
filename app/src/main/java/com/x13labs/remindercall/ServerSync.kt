package com.x13labs.remindercall

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * لما تلغي من التطبيق تذكير بعته Claude، منخبّر السيرفر كمان،
 * لحتى ما يضل ظاهر بقائمة Claude (list_reminders).
 * بيستعمل الرابط الشخصي تبع هالتلفون (Push.connectorUrl).
 */
object ServerSync {

    fun cancelOnServer(context: android.content.Context, id: String) {
        val url = Push.connectorUrl(context)
        if (url.isEmpty() || !id.startsWith("claude_")) return
        Thread {
            runCatching {
                val body = JSONObject()
                    .put("jsonrpc", "2.0")
                    .put("id", 1)
                    .put("method", "tools/call")
                    .put(
                        "params",
                        JSONObject().put("name", "cancel_reminder").put("arguments", JSONObject().put("id", id)),
                    )
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 10_000
                conn.readTimeout = 15_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                conn.inputStream.use { it.readBytes() }
                conn.disconnect()
            }
        }.start()
    }
}
