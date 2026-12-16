package com.iquestion.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** OpenAI-compatible HTTP client for JustVugg/colibri. */
class ColibriClient(baseAddress: String) {
    private val base = baseAddress.trim().trimEnd('/').removeSuffix("/v1")

    private fun open(path: String): HttpURLConnection {
        return (URL("$base/v1/$path").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 180_000
            setRequestProperty("Content-Type", "application/json")
        }
    }

    /** Returns the single model exposed by this persistent COLIBRI server process. */
    suspend fun getLoadedModelId(): String = withContext(Dispatchers.IO) {
        val connection = open("models")
        try {
            connection.requestMethod = "GET"
            val code = connection.responseCode
            if (code !in 200..299) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                error("COLIBRI returned HTTP $code${if (detail.isNotBlank()) ": $detail" else ""}")
            }
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val models = json.optJSONArray("data") ?: JSONArray()
            val loaded = (0 until models.length()).mapNotNull { index ->
                models.optJSONObject(index)?.optString("id")?.takeIf { it.isNotBlank() }
            }.distinct()
            when (loaded.size) {
                0 -> error("COLIBRI did not report a loaded model. Start or load a model in COLIBRI first.")
                1 -> loaded.single()
                else -> error("COLIBRI reported multiple models; refusing to guess which one is active: ${loaded.joinToString()}")
            }
        } finally {
            connection.disconnect()
        }
    }

    suspend fun streamChat(
        modelId: String,
        messages: List<ChatMessage>,
        onToken: (String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val connection = open("chat/completions")
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Accept", "text/event-stream")

            val history = JSONArray()
            history.put(JSONObject().put("role", "system").put("content", AiPrompt.SYSTEM))
            messages.forEach { message ->
                history.put(JSONObject().put("role", message.role).put("content", message.text))
            }

            val payload = JSONObject()
                .put("model", modelId)
                .put("messages", history)
                .put("stream", true)
                .put("temperature", 0.4)

            connection.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload.toString()) }

            val code = connection.responseCode
            if (code !in 200..299) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                error("COLIBRI returned HTTP $code${if (detail.isNotBlank()) ": $detail" else ""}")
            }

            connection.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    if (!line.startsWith("data:")) return@forEach
                    val data = line.removePrefix("data:").trim()
                    if (data.isEmpty() || data == "[DONE]") return@forEach
                    try {
                        val choices = JSONObject(data).optJSONArray("choices") ?: return@forEach
                        if (choices.length() == 0) return@forEach
                        val delta = choices.getJSONObject(0).optJSONObject("delta") ?: return@forEach
                        val token = delta.optString("content", "")
                        if (token.isNotEmpty()) onToken(token)
                    } catch (_: org.json.JSONException) {
                        // Ignore non-chat stream events.
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}
