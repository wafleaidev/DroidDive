package com.droiddive.network

import com.squareup.okhttp3.*
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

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
        suspendCancellableCoroutine<ActResult> { cont ->
            val json = """
                {
                  "text": $escape(text),
                  "ui_tree": $escape(uiTree),
                  "timestamp": "${java.time.Instant.now()}"
                }
            """.trimIndent()

            val body = RequestBody.create(json, MediaType.get("application/json; charset=utf-8")!!)
            val request = Request.Builder()
                .url("$baseUrl/act")
                .post(body)
                .build()

            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    cont.resume(ActResult("wait", null, null, false, "Relay failed."))
                }

                override fun onResponse(call: Call, response: Response) {
                    val body = response.body?.string() ?: "{}"
                    response.close()
                    cont.resume(parse(body))
                }
            })
        }
    }

    private fun parse(body: String): ActResult {
        // Minimal manual parse to avoid adding a JSON dep in v1.
        val action = extract(body, "action") ?: "wait"
        val target = extract(body, "target")
        val value = extract(body, "value")
        val confirm = extract(body, "confirm_required")?.equals("true", ignoreCase = true) ?: false
        val speak = extract(body, "speak") ?: "Done."
        return ActResult(action, target, value, confirm, speak)
    }

    private fun extract(json: String, key: String): String? {
        val pattern = "\"$key\"\\s*:\\s*\"([^\"]*)\"".toRegex()
        val m = pattern.find(json)
        return m?.groupValues?.getOrNull(1)
    }

    private fun escape(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")

    fun close() {
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }
}
