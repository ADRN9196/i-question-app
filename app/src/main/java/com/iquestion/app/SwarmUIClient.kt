package com.iquestion.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class SwarmOptions(
    val models: List<String>,
    val loras: List<String>,
    val workflows: List<String>
)

data class GenerationProgress(
    val progress: Float,
    val statusText: String
)

data class RecoverableImage(
    val imagePath: String,
    val prompt: String,
    val timestamp: Long,
    val isFromInterruptedJob: Boolean,
    val bitmap: Bitmap? = null
)

data class PendingGenRecord(
    val requestId: String,
    val prompt: String,
    val model: String,
    val workflow: String,
    val startedAt: Long,
    val baselineTopImage: String?
)

class PendingJobStore(context: Context) {
    private val prefs = context.getSharedPreferences("swarm_pending_jobs", Context.MODE_PRIVATE)

    fun savePending(record: PendingGenRecord) {
        val json = JSONObject()
            .put("requestId", record.requestId)
            .put("prompt", record.prompt)
            .put("model", record.model)
            .put("workflow", record.workflow)
            .put("startedAt", record.startedAt)
            .put("baselineTopImage", record.baselineTopImage ?: "")
        prefs.edit().putString("active_job", json.toString()).apply()
    }

    fun getPending(): PendingGenRecord? {
        val raw = prefs.getString("active_job", null) ?: return null
        return try {
            val j = JSONObject(raw)
            PendingGenRecord(
                requestId = j.optString("requestId"),
                prompt = j.optString("prompt"),
                model = j.optString("model"),
                workflow = j.optString("workflow"),
                startedAt = j.optLong("startedAt", 0L),
                baselineTopImage = j.optString("baselineTopImage").takeIf { it.isNotBlank() }
            )
        } catch (_: Exception) {
            null
        }
    }

    fun clearPending() {
        prefs.edit().remove("active_job").apply()
    }

    fun markDismissed(paths: List<String>) {
        val existing = getDismissed().toMutableSet()
        existing.addAll(paths)
        prefs.edit().putStringSet("dismissed_paths", existing.toList().takeLast(100).toSet()).apply()
    }

    fun getDismissed(): Set<String> =
        prefs.getStringSet("dismissed_paths", emptySet()) ?: emptySet()
}

class SwarmUIClient(private val baseAddress: String) {
    private val normalizedBase = baseAddress.trim().trimEnd('/')

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private fun post(path: String, body: JSONObject): JSONObject {
        val req = Request.Builder()
            .url("$normalizedBase/API/$path")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        http.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (raw.isBlank()) throw IOException("Empty response from SwarmUI ($path, HTTP ${resp.code})")
            val json = JSONObject(raw)
            if (json.has("error")) throw IllegalStateException(json.optString("error"))
            if (!resp.isSuccessful) throw IOException("SwarmUI HTTP ${resp.code}: $raw")
            return json
        }
    }

    private suspend fun <T> withRetry(
        maxAttempts: Int = 3,
        initialDelayMs: Long = 900L,
        onRetryStatus: ((String) -> Unit)? = null,
        block: suspend (attempt: Int) -> T
    ): T {
        var currentDelay = initialDelayMs
        var lastError: Throwable? = null
        for (attempt in 1..maxAttempts) {
            try {
                return block(attempt)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t
                if (attempt == maxAttempts) break
                onRetryStatus?.invoke("RETRYING ($attempt/${maxAttempts - 1})...")
                delay(currentDelay)
                currentDelay *= 2
            }
        }
        throw lastError ?: IOException("Request failed after $maxAttempts attempts.")
    }

    suspend fun loadOptions(): SwarmOptions = withContext(Dispatchers.IO) {
        withRetry(maxAttempts = 2) {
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

            val workflowSet = linkedSetOf("DEFAULT")
            values("Workflows").forEach { workflowSet.add(it) }
            val listArr = params.optJSONArray("list")
            if (listArr != null) {
                for (i in 0 until listArr.length()) {
                    val paramObj = listArr.optJSONObject(i) ?: continue
                    if (paramObj.optString("id") == "comfyworkflow") {
                        val vals = paramObj.optJSONArray("values")
                        if (vals != null) {
                            for (j in 0 until vals.length()) {
                                vals.optString(j).takeIf { it.isNotBlank() }?.let { workflowSet.add(it) }
                            }
                        }
                    }
                }
            }
            try {
                val wfResp = post("ComfyListWorkflows", JSONObject().put("session_id", session))
                val wfArr = wfResp.optJSONArray("workflows")
                if (wfArr != null) {
                    for (i in 0 until wfArr.length()) {
                        val entry = wfArr.opt(i)
                        val name = when (entry) {
                            is JSONObject -> entry.optString("name").ifBlank { entry.optString("title") }
                            else -> entry?.toString().orEmpty()
                        }
                        if (name.isNotBlank()) workflowSet.add(name)
                    }
                }
            } catch (_: Exception) {
            }

            SwarmOptions(
                models = values("Stable-Diffusion"),
                loras = values("LoRA"),
                workflows = workflowSet.toList()
            )
        }
    }

    suspend fun generateWithProgress(
        requestId: String = UUID.randomUUID().toString(),
        prompt: String,
        model: String,
        workflow: String,
        width: Int,
        height: Int,
        steps: Int,
        cfg: Float,
        lora1: String?,
        strength1: Float,
        lora2: String?,
        strength2: Float,
        onProgress: (GenerationProgress) -> Unit
    ): Pair<String, Bitmap> = withContext(Dispatchers.IO) {
        withRetry(
            maxAttempts = 2,
            onRetryStatus = { msg -> onProgress(GenerationProgress(0.05f, msg)) }
        ) {
            onProgress(GenerationProgress(0.03f, "OPENING SESSION..."))
            val session = post("GetNewSession", JSONObject()).optString("session_id")
            require(session.isNotBlank()) { "Could not create a SwarmUI session." }

            val body = JSONObject()
                .put("session_id", session)
                .put("images", 1)
                .put("prompt", prompt)
                .put("model", model)
                .put("width", width)
                .put("height", height)
                .put("steps", steps)
                .put("cfgscale", cfg)
                .put("donotsave", false)
                .put("_client_request_id", requestId)

            if (workflow.isNotBlank() && workflow != "DEFAULT") {
                body.put("comfyworkflow", workflow)
            }

            val loras = JSONArray()
            val weights = JSONArray()
            if (!lora1.isNullOrBlank()) {
                loras.put(lora1)
                weights.put(strength1.toString())
            }
            if (!lora2.isNullOrBlank()) {
                loras.put(lora2)
                weights.put(strength2.toString())
            }
            if (loras.length() > 0) {
                body.put("loras", loras)
                body.put("lorasweights", weights)
            }

            val imagePath = try {
                runWebSocketGeneration(body, onProgress)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                onProgress(GenerationProgress(0.15f, "GENERATING (HTTP FALLBACK)..."))
                val result = post("GenerateText2Image", body)
                val images = result.optJSONArray("images")
                    ?: throw IllegalStateException("SwarmUI returned no images.")
                images.optString(0).also {
                    require(it.isNotBlank()) { "SwarmUI returned an empty image path." }
                }
            }

            onProgress(GenerationProgress(0.95f, "DOWNLOADING IMAGE..."))
            val bitmap = downloadBitmap(imagePath)
                ?: throw IllegalStateException("Could not decode generated image.")
            onProgress(GenerationProgress(1f, "GENERATION COMPLETE"))
            imagePath to bitmap
        }
    }

    private suspend fun runWebSocketGeneration(
        payload: JSONObject,
        onProgress: (GenerationProgress) -> Unit
    ): String = suspendCancellableCoroutine { cont ->
        val wsUrl = when {
            normalizedBase.startsWith("https://") -> "wss://" + normalizedBase.removePrefix("https://") + "/API/GenerateText2ImageWS"
            normalizedBase.startsWith("http://") -> "ws://" + normalizedBase.removePrefix("http://") + "/API/GenerateText2ImageWS"
            else -> "ws://$normalizedBase/API/GenerateText2ImageWS"
        }
        val completed = AtomicBoolean(false)
        val req = Request.Builder().url(wsUrl).build()

        val socket = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                onProgress(GenerationProgress(0.08f, "QUEUED ON SWARMUI..."))
                webSocket.send(payload.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (completed.get()) return
                try {
                    val msg = JSONObject(text)
                    if (msg.has("error")) {
                        if (completed.compareAndSet(false, true)) {
                            webSocket.close(1000, "error")
                            cont.resumeWithException(IllegalStateException(msg.optString("error")))
                        }
                        return
                    }

                    val statusObj = msg.optJSONObject("status")
                    if (statusObj != null) {
                        val waiting = statusObj.optInt("waiting_gens", 0)
                        val loading = statusObj.optInt("loading_models", 0)
                        val live = statusObj.optInt("live_gens", 0)
                        val label = when {
                            loading > 0 -> "LOADING MODEL..."
                            waiting > 0 && live == 0 -> "QUEUED ($waiting AHEAD)..."
                            live > 0 -> "SAMPLING..."
                            else -> "PROCESSING..."
                        }
                        onProgress(GenerationProgress(0.12f, label))
                    }

                    val progressObj = msg.optJSONObject("gen_progress")
                    if (progressObj != null) {
                        val overall = progressObj.optDouble("overall_percent", -1.0)
                        val current = progressObj.optDouble("current_percent", -1.0)
                        val pct = when {
                            current >= 0.0 -> current.toFloat()
                            overall >= 0.0 -> overall.toFloat()
                            else -> 0.25f
                        }.coerceIn(0.05f, 0.92f)
                        val pctInt = (pct * 100).toInt()
                        onProgress(GenerationProgress(pct, "SAMPLING · $pctInt%"))
                    }

                    val imageObj = msg.optJSONObject("image")
                    if (imageObj != null) {
                        val path = imageObj.optString("image")
                        if (path.isNotBlank() && completed.compareAndSet(false, true)) {
                            webSocket.close(1000, "done")
                            cont.resume(path)
                        }
                        return
                    }

                    val imagesArr = msg.optJSONArray("images")
                    if (imagesArr != null && imagesArr.length() > 0) {
                        val first = imagesArr.opt(0)
                        val path = when (first) {
                            is JSONObject -> first.optString("image")
                            else -> first?.toString().orEmpty()
                        }
                        if (path.isNotBlank() && completed.compareAndSet(false, true)) {
                            webSocket.close(1000, "done")
                            cont.resume(path)
                        }
                    }
                } catch (_: Exception) {
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (completed.compareAndSet(false, true)) {
                    cont.resumeWithException(t)
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (completed.compareAndSet(false, true)) {
                    cont.resumeWithException(IOException("SwarmUI socket closed before image completed ($reason)."))
                }
            }
        })

        cont.invokeOnCancellation {
            completed.set(true)
            socket.cancel()
        }
    }

    suspend fun listRecentImages(limit: Int = 12): List<RecoverableImage> = withContext(Dispatchers.IO) {
        val session = post("GetNewSession", JSONObject()).optString("session_id")
        if (session.isBlank()) return@withContext emptyList()
        val resp = post(
            "ListImages",
            JSONObject()
                .put("session_id", session)
                .put("path", "")
                .put("depth", 3)
                .put("sortBy", "Date")
                .put("sortReverse", true)
        )
        val files = resp.optJSONArray("files") ?: return@withContext emptyList()
        val out = mutableListOf<RecoverableImage>()
        for (i in 0 until minOf(files.length(), limit)) {
            val item = files.optJSONObject(i) ?: continue
            val src = item.optString("src").takeIf { it.isNotBlank() } ?: continue
            val fullPath = if (src.startsWith("View/") || src.startsWith("Output/") || src.startsWith("http")) {
                src
            } else {
                "View/local/raw/${src.trimStart('/')}"
            }
            val metaRaw = item.optString("metadata")
            val prompt = try {
                JSONObject(metaRaw).optJSONObject("sui_image_params")?.optString("prompt").orEmpty()
            } catch (_: Exception) {
                ""
            }
            val ts = item.optLong("date", System.currentTimeMillis())
            out.add(
                RecoverableImage(
                    imagePath = fullPath,
                    prompt = prompt,
                    timestamp = ts,
                    isFromInterruptedJob = false
                )
            )
        }
        out
    }

    suspend fun downloadBitmap(imagePath: String, maxDimension: Int? = null): Bitmap? = withContext(Dispatchers.IO) {
        val imageUrl = if (imagePath.startsWith("http")) {
            imagePath
        } else {
            "$normalizedBase/${imagePath.trimStart('/')}"
        }
        val req = Request.Builder().url(imageUrl).get().build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val bytes = resp.body?.bytes() ?: return@withContext null
            if (maxDimension == null) {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
            }
        }
    }
}
