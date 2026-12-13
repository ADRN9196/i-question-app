package com.iquestion.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class SwarmUIClient(private val baseAddress: String) {
    private fun post(path: String, body: JSONObject): JSONObject {
        val connection = (URL("${baseAddress.trimEnd('/')}/API/$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 180000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val response = stream.bufferedReader().use { it.readText() }
            val json = JSONObject(response)
            if (json.has("error")) throw IllegalStateException(json.optString("error"))
            return json
        } finally { connection.disconnect() }
    }

    suspend fun loadOptions(): Pair<List<String>, List<String>> = withContext(Dispatchers.IO) {
        val session = post("GetNewSession", JSONObject()).optString("session_id")
        require(session.isNotBlank()) { "SwarmUI did not return a session ID." }
        val params = post("ListT2IParams", JSONObject().put("session_id", session))
        val models = params.optJSONObject("models") ?: JSONObject()
        fun values(key: String): List<String> {
            val array = models.optJSONArray(key) ?: return emptyList()
            return (0 until array.length()).mapNotNull { i ->
                val item = array.opt(i)
                when (item) {
                    is JSONArray -> item.optString(0).takeIf(String::isNotBlank)
                    else -> item?.toString()?.takeIf(String::isNotBlank)
                }
            }
        }
        values("Stable-Diffusion") to values("LoRA")
    }

    suspend fun generate(
        prompt: String, model: String, width: Int, height: Int, steps: Int, cfg: Float,
        lora1: String?, strength1: Float, lora2: String?, strength2: Float
    ): Pair<String, Bitmap> = withContext(Dispatchers.IO) {
        val session = post("GetNewSession", JSONObject()).optString("session_id")
        require(session.isNotBlank()) { "Could not create a SwarmUI session." }
        val body = JSONObject()
            .put("session_id", session).put("images", 1)
            .put("prompt", prompt).put("model", model)
            .put("width", width).put("height", height)
            .put("steps", steps).put("cfgscale", cfg)
        val loras = JSONArray(); val weights = JSONArray()
        if (!lora1.isNullOrBlank()) { loras.put(lora1); weights.put(strength1.toString()) }
        if (!lora2.isNullOrBlank()) { loras.put(lora2); weights.put(strength2.toString()) }
        if (loras.length() > 0) { body.put("loras", loras); body.put("lorasweights", weights) }
        val result = post("GenerateText2Image", body)
        val images = result.optJSONArray("images") ?: throw IllegalStateException("SwarmUI returned no images.")
        val imagePath = images.optString(0)
        require(imagePath.isNotBlank()) { "SwarmUI returned an empty image path." }
        val imageUrl = if (imagePath.startsWith("http")) imagePath else baseAddress.trimEnd('/') + "/" + imagePath.trimStart('/')
        val connection = URL(imageUrl).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000; connection.readTimeout = 60000
        val bitmap = connection.inputStream.use { BitmapFactory.decodeStream(it) }
            ?: throw IllegalStateException("Could not read the generated image.")
        imagePath to bitmap
    }
}
