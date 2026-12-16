package com.iquestion.app

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.util.UUID

private val PhotoMono = FontFamily.Monospace

@Composable
fun PhotoScreen(
    swarmAddress: String,
    onSettings: () -> Unit,
    onPickSaveFolder: () -> Unit,
    onSaveImage: (Bitmap) -> Boolean,
    selectedMode: String,
    onModeSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val pendingStore = remember { PendingJobStore(context) }
    val generationMutex = remember { Mutex() }

    var prompt by remember { mutableStateOf("") }
    var ratio by remember { mutableStateOf("TALL") }
    var resolution by remember { mutableFloatStateOf(1024f) }
    var steps by remember { mutableFloatStateOf(9f) }
    var cfg by remember { mutableFloatStateOf(1f) }
    var model by remember { mutableStateOf("Zimage/SwarmUI_Z-Image-Turbo-FP8Mix.safetensors") }
    var models by remember { mutableStateOf(emptyList<String>()) }
    var workflow by remember { mutableStateOf("DEFAULT") }
    var workflows by remember { mutableStateOf(listOf("DEFAULT")) }
    var loras by remember { mutableStateOf(emptyList<String>()) }
    var lora1 by remember { mutableStateOf("") }
    var lora2 by remember { mutableStateOf("") }
    var strength1 by remember { mutableFloatStateOf(0.8f) }
    var strength2 by remember { mutableFloatStateOf(0.65f) }
    var enabled1 by remember { mutableStateOf(false) }
    var enabled2 by remember { mutableStateOf(false) }

    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var generating by remember { mutableStateOf(false) }
    var activeSignature by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var status by remember { mutableStateOf("CONNECT TO SWARMUI") }
    var error by remember { mutableStateOf<String?>(null) }
    var canRetryLast by remember { mutableStateOf(false) }
    var showSaveResult by remember { mutableStateOf(false) }

    var showRecoveryDialog by remember { mutableStateOf(false) }
    var loadingRecovery by remember { mutableStateOf(false) }
    var recoverableItems by remember { mutableStateOf(emptyList<RecoverableImage>()) }
    var recoveryNotice by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    val client = remember(swarmAddress) { SwarmUIClient(swarmAddress) }
    val (width, height) = when (ratio) {
        "WIDE" -> (resolution.toInt() to (resolution * 2f / 3f).toInt())
        "SQUARE" -> (resolution.toInt() to resolution.toInt())
        else -> ((resolution * 2f / 3f).toInt() to resolution.toInt())
    }

    suspend fun scanRecoverableGenerations(autoOpenIfInterrupted: Boolean) {
        loadingRecovery = true
        recoveryNotice = null
        try {
            val pending = pendingStore.getPending()
            val dismissed = pendingStore.getDismissed()
            val recent = client.listRecentImages(limit = 10)
                .filterNot { it.imagePath in dismissed }

            val marked = recent.map { item ->
                val isInterruptedMatch = pending != null &&
                    item.imagePath != pending.baselineTopImage
                item.copy(
                    prompt = item.prompt.ifBlank { if (isInterruptedMatch) pending?.prompt.orEmpty() else "" },
                    isFromInterruptedJob = isInterruptedMatch
                )
            }

            val withThumbs = marked.map { item ->
                val thumb = try {
                    client.downloadBitmap(item.imagePath, maxDimension = 320)
                } catch (_: Exception) {
                    null
                }
                item.copy(bitmap = thumb)
            }

            recoverableItems = withThumbs
            if (autoOpenIfInterrupted && pending != null && withThumbs.any { it.isFromInterruptedJob }) {
                showRecoveryDialog = true
            }
        } catch (e: Exception) {
            recoveryNotice = "RECOVERY SCAN FAILED: ${e.message}"
        } finally {
            loadingRecovery = false
        }
    }

    fun startGeneration() {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty() || generating) return

        val signature = listOf(
            cleanPrompt, model, workflow, width, height, steps.toInt(), cfg,
            if (enabled1) "$lora1:$strength1" else "",
            if (enabled2) "$lora2:$strength2" else ""
        ).joinToString("|")

        if (activeSignature == signature || !generationMutex.tryLock()) return

        activeSignature = signature
        generating = true
        progress = 0.02f
        status = "INITIALIZING..."
        error = null
        canRetryLast = false

        scope.launch {
            val requestId = UUID.randomUUID().toString()
            try {
                val baselineTop = try {
                    client.listRecentImages(limit = 1).firstOrNull()?.imagePath
                } catch (_: Exception) {
                    null
                }
                pendingStore.savePending(
                    PendingGenRecord(
                        requestId = requestId,
                        prompt = cleanPrompt,
                        model = model,
                        workflow = workflow,
                        startedAt = System.currentTimeMillis(),
                        baselineTopImage = baselineTop
                    )
                )

                val result = client.generateWithProgress(
                    requestId = requestId,
                    prompt = cleanPrompt,
                    model = model,
                    workflow = workflow,
                    width = width,
                    height = height,
                    steps = steps.toInt(),
                    cfg = cfg,
                    lora1 = if (enabled1) lora1 else null,
                    strength1 = strength1,
                    lora2 = if (enabled2) lora2 else null,
                    strength2 = strength2,
                    onProgress = { update ->
                        progress = update.progress
                        status = update.statusText
                    }
                )
                bitmap = result.second
                progress = 1f
                status = "GENERATION COMPLETE"
                pendingStore.clearPending()
            } catch (e: Exception) {
                status = "GENERATION FAILED"
                error = e.message ?: "Unknown SwarmUI error."
                canRetryLast = true
            } finally {
                generating = false
                activeSignature = null
                if (generationMutex.isLocked) {
                    generationMutex.unlock()
                }
            }
        }
    }

    LaunchedEffect(swarmAddress) {
        try {
            val options = client.loadOptions()
            models = options.models
            loras = options.loras
            workflows = options.workflows
            if (workflow !in workflows) workflow = "DEFAULT"
            status = "SWARMUI CONNECTED · ${loras.size} LORAS · ${workflows.size} WF"
            scanRecoverableGenerations(autoOpenIfInterrupted = true)
        } catch (e: Exception) {
            status = "SWARMUI OFFLINE"
            error = e.message
        }
    }

    Column(
        modifier
            .background(Color.Black)
            .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
            .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(58.dp)
                .border(0.5.dp, Color(0xFF333333))
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("i?", color = Color.White, fontFamily = PhotoMono, fontSize = 20.sp)
            Spacer(Modifier.width(18.dp))
            Text("PHOTO", color = Color.White, fontFamily = PhotoMono, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text(
                "RECOVER",
                color = if (pendingStore.getPending() != null) Color.White else Color.Gray,
                fontFamily = PhotoMono,
                fontSize = 10.sp,
                modifier = Modifier
                    .border(1.dp, if (pendingStore.getPending() != null) Color.White else Color(0xFF444444))
                    .clickable {
                        showRecoveryDialog = true
                        scope.launch { scanRecoverableGenerations(autoOpenIfInterrupted = false) }
                    }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            )
            Spacer(Modifier.width(14.dp))
            Text("⚙", color = Color.White, fontSize = 19.sp, modifier = Modifier.clickable { onSettings() })
        }

        ModeTabs(selectedMode, onModeSelect)

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .border(1.dp, Color(0xFF444444))
                    .background(Color(0xFF101010)),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap!!.asImageBitmap(),
                        contentDescription = "Generated image",
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text("IMAGE PREVIEW", color = Color.Gray, fontFamily = PhotoMono, fontSize = 11.sp)
                }
            }

            Spacer(Modifier.height(10.dp))

            if (generating || progress > 0f) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = Color.White,
                    trackColor = Color(0xFF2B2B2B)
                )
                Spacer(Modifier.height(6.dp))
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    status,
                    color = if (canRetryLast) Color.White else Color.Gray,
                    fontFamily = PhotoMono,
                    fontSize = 9.sp,
                    modifier = Modifier.weight(1f)
                )
                if (canRetryLast && !generating) {
                    Text(
                        "RETRY",
                        color = Color.White,
                        fontFamily = PhotoMono,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .border(1.dp, Color.White)
                            .clickable { startGeneration() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("PROMPT", color = Color.LightGray, fontFamily = PhotoMono, fontSize = 10.sp)
            Spacer(Modifier.height(8.dp))
            BasicTextField(
                prompt,
                { prompt = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 84.dp)
                    .border(1.dp, Color(0xFF555555), RoundedCornerShape(2.dp))
                    .padding(12.dp),
                textStyle = TextStyle(color = Color.White, fontFamily = PhotoMono, fontSize = 13.sp),
                decorationBox = { inner ->
                    Box {
                        if (prompt.isEmpty()) {
                            Text("Describe the image...", color = Color.Gray, fontFamily = PhotoMono, fontSize = 13.sp)
                        }
                        inner()
                    }
                }
            )

            Spacer(Modifier.height(18.dp))
            SectionLabel("IMAGE SETTINGS")
            Text("ASPECT RATIO", color = Color.Gray, fontFamily = PhotoMono, fontSize = 9.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("TALL", "WIDE", "SQUARE").forEach { item ->
                    Box(
                        Modifier
                            .weight(1f)
                            .border(1.dp, if (ratio == item) Color.White else Color(0xFF555555))
                            .clickable { ratio = item }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(item, color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp)
                    }
                }
            }
            SliderRow("RESOLUTION", "${width} × ${height}", resolution, 768f, 1536f, 64f) { resolution = it }
            SliderRow("STEPS", steps.toInt().toString(), steps, 4f, 40f, 1f) { steps = it }
            SliderRow("CFG", String.format("%.1f", cfg), cfg, 0f, 5f, 0.5f) { cfg = it }

            Spacer(Modifier.height(12.dp))
            SectionLabel("WORKFLOW")
            Text(workflow, color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp)
            Spacer(Modifier.height(6.dp))
            if (workflows.size > 1) {
                SimpleChoice("WORKFLOW", workflows, workflow) { workflow = it }
            }

            Spacer(Modifier.height(14.dp))
            SectionLabel("MODEL")
            Text(model, color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp)
            Spacer(Modifier.height(6.dp))
            if (models.isNotEmpty()) {
                SimpleChoice("MODEL", models, model) { model = it }
            }

            Spacer(Modifier.height(14.dp))
            SectionLabel("LORA SLOTS")
            LoraSlot("LORA 1", enabled1, { enabled1 = it }, loras, lora1, { lora1 = it }, strength1, { strength1 = it })
            Spacer(Modifier.height(10.dp))
            LoraSlot("LORA 2", enabled2, { enabled2 = it }, loras, lora2, { lora2 = it }, strength2, { strength2 = it })

            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("SAVE TO", color = Color.LightGray, fontFamily = PhotoMono, fontSize = 10.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    "CHOOSE FOLDER",
                    color = Color.White,
                    fontFamily = PhotoMono,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .clickable { onPickSaveFolder() }
                        .border(1.dp, Color.Gray)
                        .padding(10.dp)
                )
            }

            Spacer(Modifier.height(16.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(if (generating) Color(0xFF555555) else Color.White)
                    .clickable(enabled = !generating && prompt.isNotBlank()) { startGeneration() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (generating) "GENERATING... ${(progress * 100).toInt()}%" else "GENERATE",
                    color = Color.Black,
                    fontFamily = PhotoMono,
                    fontSize = 12.sp
                )
            }

            if (bitmap != null) {
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color.Gray)
                        .clickable { showSaveResult = true }
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("SAVE GENERATED IMAGE", color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (error != null) {
        AlertDialog(
            onDismissRequest = { error = null },
            containerColor = Color(0xFF171717),
            title = { Text("SWARMUI", color = Color.White, fontFamily = PhotoMono) },
            text = { Text(error ?: "", color = Color.LightGray, fontFamily = PhotoMono, fontSize = 12.sp) },
            dismissButton = {
                if (canRetryLast && !generating) {
                    TextButton(onClick = {
                        error = null
                        startGeneration()
                    }) {
                        Text("RETRY", color = Color.White, fontFamily = PhotoMono)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { error = null }) {
                    Text("OK", color = Color.White, fontFamily = PhotoMono)
                }
            }
        )
    }

    if (showSaveResult) {
        AlertDialog(
            onDismissRequest = { showSaveResult = false },
            containerColor = Color(0xFF171717),
            title = { Text("SAVE IMAGE", color = Color.White, fontFamily = PhotoMono) },
            text = { Text("Save the generated image to your selected folder?", color = Color.LightGray, fontFamily = PhotoMono, fontSize = 12.sp) },
            confirmButton = {
                TextButton(onClick = {
                    showSaveResult = false
                    if (bitmap != null && !onSaveImage(bitmap!!)) {
                        error = "Choose a save folder in Photo Mode first."
                    }
                }) {
                    Text("SAVE", color = Color.White, fontFamily = PhotoMono)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveResult = false }) {
                    Text("CANCEL", color = Color.Gray, fontFamily = PhotoMono)
                }
            }
        )
    }

    if (showRecoveryDialog) {
        AlertDialog(
            onDismissRequest = { showRecoveryDialog = false },
            containerColor = Color(0xFF111111),
            title = {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("RECOVER OUTPUTS", color = Color.White, fontFamily = PhotoMono, fontSize = 13.sp)
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (loadingRecovery) "SCANNING..." else "REFRESH",
                        color = Color.Gray,
                        fontFamily = PhotoMono,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .border(1.dp, Color(0xFF444444))
                            .clickable(enabled = !loadingRecovery) {
                                scope.launch { scanRecoverableGenerations(autoOpenIfInterrupted = false) }
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            },
            text = {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (recoveryNotice != null) {
                        Text(recoveryNotice!!, color = Color.LightGray, fontFamily = PhotoMono, fontSize = 10.sp)
                    }
                    if (loadingRecovery && recoverableItems.isEmpty()) {
                        Text("CHECKING SWARMUI HISTORY...", color = Color.Gray, fontFamily = PhotoMono, fontSize = 10.sp)
                    } else if (recoverableItems.isEmpty()) {
                        Text("NO UNSAVED OUTPUTS FOUND.", color = Color.Gray, fontFamily = PhotoMono, fontSize = 10.sp)
                    } else {
                        recoverableItems.forEach { item ->
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        if (item.isFromInterruptedJob) Color.White else Color(0xFF444444)
                                    )
                                    .background(Color.Black)
                                    .padding(8.dp)
                            ) {
                                if (item.isFromInterruptedJob) {
                                    Text(
                                        "INTERRUPTED GENERATION RECOVERED",
                                        color = Color.White,
                                        fontFamily = PhotoMono,
                                        fontSize = 8.sp
                                    )
                                    Spacer(Modifier.height(6.dp))
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier
                                            .size(68.dp)
                                            .border(1.dp, Color(0xFF333333))
                                            .background(Color(0xFF161616)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (item.bitmap != null) {
                                            Image(
                                                bitmap = item.bitmap.asImageBitmap(),
                                                contentDescription = "Recovered thumbnail",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Text("NO PREVIEW", color = Color.Gray, fontFamily = PhotoMono, fontSize = 8.sp)
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            item.prompt.ifBlank { item.imagePath.substringAfterLast('/') },
                                            color = Color.White,
                                            fontFamily = PhotoMono,
                                            fontSize = 10.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                "SAVE",
                                                color = Color.Black,
                                                fontFamily = PhotoMono,
                                                fontSize = 9.sp,
                                                modifier = Modifier
                                                    .background(Color.White)
                                                    .clickable {
                                                        scope.launch {
                                                            val full = client.downloadBitmap(item.imagePath)
                                                            if (full != null && onSaveImage(full)) {
                                                                pendingStore.markDismissed(listOf(item.imagePath))
                                                                pendingStore.clearPending()
                                                                recoverableItems = recoverableItems.filterNot { it.imagePath == item.imagePath }
                                                                status = "RECOVERED IMAGE SAVED"
                                                            } else {
                                                                recoveryNotice = "CHOOSE A SAVE FOLDER FIRST."
                                                            }
                                                        }
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                            Text(
                                                "LOAD",
                                                color = Color.White,
                                                fontFamily = PhotoMono,
                                                fontSize = 9.sp,
                                                modifier = Modifier
                                                    .border(1.dp, Color.Gray)
                                                    .clickable {
                                                        scope.launch {
                                                            val full = client.downloadBitmap(item.imagePath)
                                                            if (full != null) {
                                                                bitmap = full
                                                                pendingStore.clearPending()
                                                                status = "LOADED RECOVERED IMAGE"
                                                                showRecoveryDialog = false
                                                            }
                                                        }
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                            Text(
                                                "HIDE",
                                                color = Color.Gray,
                                                fontFamily = PhotoMono,
                                                fontSize = 9.sp,
                                                modifier = Modifier
                                                    .border(1.dp, Color(0xFF444444))
                                                    .clickable {
                                                        pendingStore.markDismissed(listOf(item.imagePath))
                                                        pendingStore.clearPending()
                                                        recoverableItems = recoverableItems.filterNot { it.imagePath == item.imagePath }
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingStore.clearPending()
                    showRecoveryDialog = false
                }) {
                    Text("CLOSE", color = Color.White, fontFamily = PhotoMono)
                }
            }
        )
    }
}

@Composable private fun SectionLabel(value: String) {
    Text(value, color = Color.White, fontFamily = PhotoMono, fontSize = 11.sp)
    Spacer(Modifier.height(10.dp))
}

@Composable private fun SliderRow(label: String, valueLabel: String, value: Float, min: Float, max: Float, step: Float, onChange: (Float) -> Unit) {
    Column(Modifier.padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color.Gray, fontFamily = PhotoMono, fontSize = 9.sp)
            Spacer(Modifier.weight(1f))
            Text(valueLabel, color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp)
        }
        Slider(value, { onChange((min + ((it - min) / step).toInt() * step).coerceIn(min, max)) }, valueRange = min..max)
    }
}

@Composable private fun SimpleChoice(label: String, values: List<String>, selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .border(1.dp, Color(0xFF555555))
                .clickable { expanded = !expanded }
                .padding(10.dp)
        ) {
            Text(if (expanded) "HIDE $label LIST" else "CHOOSE $label ▾", color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp)
        }
        if (expanded) {
            values.take(100).forEach { item ->
                Text(
                    item,
                    color = if (item == selected) Color.White else Color.Gray,
                    fontFamily = PhotoMono,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(item); expanded = false }
                        .padding(9.dp)
                )
            }
        }
    }
}

@Composable private fun LoraSlot(label: String, enabled: Boolean, onEnabled: (Boolean) -> Unit, options: List<String>, selected: String, onSelected: (String) -> Unit, strength: Float, onStrength: (Float) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF444444))
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp)
            Spacer(Modifier.weight(1f))
            Text(
                if (enabled) "ON" else "OFF",
                color = Color.White,
                fontFamily = PhotoMono,
                fontSize = 10.sp,
                modifier = Modifier
                    .clickable { onEnabled(!enabled) }
                    .padding(6.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        if (options.isEmpty()) {
            Text("Connect to SwarmUI to load LoRAs", color = Color.Gray, fontFamily = PhotoMono, fontSize = 9.sp)
        } else {
            SimpleChoice(label, options, selected, onSelected)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("STRENGTH", color = Color.Gray, fontFamily = PhotoMono, fontSize = 9.sp)
            Spacer(Modifier.weight(1f))
            Text(String.format("%.2f", strength), color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp)
        }
        Slider(strength, { onStrength((it * 100).toInt() / 100f) }, valueRange = 0f..2f)
    }
}
