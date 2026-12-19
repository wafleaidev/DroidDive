package com.droiddive.network

import com.squareup.okhttp3.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ActResult(
    val action: String,
    val target: String?,
    val value: String?,
    val confirmRequired: Boolean,
    val speak: String
)

/** HTTP client to the DroidDive relay on the server (Tailscale IP). */
class NimRelayClient(private val baseUrl: String) {

    private val client = OkHttpClient()

    suspend fun act(text: String, uiTree: String): ActResult = withContext(Dispatchers.IO) {
        val json = buildString {
            append("{")
            append("\"text\":").append(quote(text))
            append(",\"ui_tree\":").append(quote(uiTree))
            append(",\"timestamp\":\"").append(java.time.Instant.now().toString()).append("\"")
            append("}")
        }

        val body = RequestBody.create(json, MediaType.get("application/json; charset=utf-8")!!)
        val request = Request.Builder()
            .url("$baseUrl/act")
            .post(body)
            .build()

        withContext(Dispatchers.Default) {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string() ?: "{}"
                parse(body)
            }
        }
    }

    private fun parse(body: String): ActResult {
        // Minimal manual parse: handles string and null values.
        val action = extractString(body, "action") ?: "wait"
        val target = extractString(body, "target")
        val value = extractString(body, "value")
        val confirm = extractString(body, "confirm_required")?.equals("true", ignoreCase = true) ?: false
        val speak = extractString(body, "speak") ?: "Done."
        return ActResult(action, target, value, confirm, speak)
    }

    /** Extracts a JSON string value for the given key, or null if absent/null. */
    private fun extractString(json: String, key: String): String? {
        // Match "key": "value" or "key":null
        val strPattern = "\"\\Q$key\\E\"\\s*:\\s*\"([^\"]*)\"".toRegex()
        val strMatch = strPattern.find(json)
        if (strMatch != null) return strMatch.groupValues[1]

        val nullPattern = "\"\\Q$key\\E\"\\s*:\\s*null".toRegex()
        return if (nullPattern.find(json) != null) null else null
    }

    private fun quote(s: String): String {
        val sb = StringBuilder()
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> sb.append(ch)
            }
        }
        sb.append('"')
        return sb.toString()
    }

    fun close() {
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }
}
