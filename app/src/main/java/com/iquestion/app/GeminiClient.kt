package com.iquestion.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class GeminiClient(private val apiKey: String, private val model: String) {
    suspend fun generate(messages: List<ChatMessage>): String = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "Add your Gemini API key in Settings." }
        val safeModel = model.trim().ifBlank { "gemini-3.5-flash" }
        val contents = JSONArray()
        messages.filter { it.text.isNotEmpty() }.forEach { message ->
            contents.put(
                JSONObject()
                    .put("role", if (message.role == "assistant") "model" else "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", message.text)))
            )
        }
        val payload = JSONObject().put("contents", contents)
        val connection = (URL("https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 120_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        try {
            connection.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload.toString()) }
            val code = connection.responseCode
            if (code !in 200..299) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                error("Gemini returned HTTP $code${if (detail.isNotBlank()) ": $detail" else ""}")
            }
            val response = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val candidates = response.optJSONArray("candidates") ?: JSONArray()
            if (candidates.length() == 0) error("Gemini returned no response. Check the model and API key.")
            val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
            buildString {
                for (index in 0 until parts.length()) {
                    val part = parts.optJSONObject(index) ?: continue
                    append(part.optString("text", ""))
                }
            }.ifBlank { error("Gemini returned an empty response.") }
        } finally {
            connection.disconnect()
        }
    }
}
