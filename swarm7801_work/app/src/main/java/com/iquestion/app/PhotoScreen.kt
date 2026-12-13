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
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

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
    var prompt by remember { mutableStateOf("") }
    var ratio by remember { mutableStateOf("TALL") }
    var resolution by remember { mutableFloatStateOf(1024f) }
    var steps by remember { mutableFloatStateOf(9f) }
    var cfg by remember { mutableFloatStateOf(1f) }
    var model by remember { mutableStateOf("Zimage/SwarmUI_Z-Image-Turbo-FP8Mix.safetensors") }
    var models by remember { mutableStateOf(emptyList<String>()) }
    var loras by remember { mutableStateOf(emptyList<String>()) }
    var lora1 by remember { mutableStateOf("") }
    var lora2 by remember { mutableStateOf("") }
    var strength1 by remember { mutableFloatStateOf(0.8f) }
    var strength2 by remember { mutableFloatStateOf(0.65f) }
    var enabled1 by remember { mutableStateOf(false) }
    var enabled2 by remember { mutableStateOf(false) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var generating by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("CONNECT TO SWARMUI") }
    var error by remember { mutableStateOf<String?>(null) }
    var showSaveResult by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val client = remember(swarmAddress) { SwarmUIClient(swarmAddress) }
    val (width, height) = when (ratio) {
        "WIDE" -> (resolution.toInt() to (resolution * 2f / 3f).toInt())
        "SQUARE" -> (resolution.toInt() to resolution.toInt())
        else -> ((resolution * 2f / 3f).toInt() to resolution.toInt())
    }

    LaunchedEffect(swarmAddress) {
        try {
            val options = client.loadOptions()
            models = options.first
            loras = options.second
            status = "SWARMUI CONNECTED · ${loras.size} LORAS"
        } catch (e: Exception) { status = "SWARMUI OFFLINE"; error = e.message }
    }

    Column(modifier.background(Color.Black).padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
        .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
        Row(Modifier.fillMaxWidth().height(58.dp).border(0.5.dp, Color(0xFF333333)).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("i?", color = Color.White, fontFamily = PhotoMono, fontSize = 20.sp)
            Spacer(Modifier.width(18.dp))
            Text("PHOTO", color = Color.White, fontFamily = PhotoMono, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text("⚙", color = Color.White, fontSize = 19.sp, modifier = Modifier.clickable { onSettings() })
        }
        ModeTabs(selectedMode, onModeSelect)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp)) {
            Box(Modifier.fillMaxWidth().height(230.dp).border(1.dp, Color(0xFF444444)).background(Color(0xFF101010)), contentAlignment = Alignment.Center) {
                if (bitmap != null) Image(bitmap!!.asImageBitmap(), contentDescription = "Generated image", modifier = Modifier.fillMaxSize())
                else Text("IMAGE PREVIEW", color = Color.Gray, fontFamily = PhotoMono, fontSize = 11.sp)
            }
            Spacer(Modifier.height(12.dp))
            Text(status, color = Color.Gray, fontFamily = PhotoMono, fontSize = 9.sp)
            Spacer(Modifier.height(16.dp))
            Text("PROMPT", color = Color.LightGray, fontFamily = PhotoMono, fontSize = 10.sp)
            Spacer(Modifier.height(8.dp))
            BasicTextField(prompt, { prompt = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp).border(1.dp, Color(0xFF555555), RoundedCornerShape(2.dp)).padding(12.dp), textStyle = TextStyle(color = Color.White, fontFamily = PhotoMono, fontSize = 13.sp), decorationBox = { inner -> Box { if (prompt.isEmpty()) Text("Describe the image...", color = Color.Gray, fontFamily = PhotoMono, fontSize = 13.sp); inner() } })
            Spacer(Modifier.height(18.dp))
            SectionLabel("IMAGE SETTINGS")
            Text("ASPECT RATIO", color = Color.Gray, fontFamily = PhotoMono, fontSize = 9.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("TALL", "WIDE", "SQUARE").forEach { item ->
                    Box(Modifier.weight(1f).border(1.dp, if (ratio == item) Color.White else Color(0xFF555555)).clickable { ratio = item }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) { Text(item, color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp) }
                }
            }
            SliderRow("RESOLUTION", "${width} × ${height}", resolution, 768f, 1536f, 64f) { resolution = it }
            SliderRow("STEPS", steps.toInt().toString(), steps, 4f, 40f, 1f) { steps = it }
            SliderRow("CFG", String.format("%.1f", cfg), cfg, 0f, 5f, 0.5f) { cfg = it }
            Spacer(Modifier.height(8.dp))
            SectionLabel("MODEL")
            Text(model, color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp)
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
                Text("CHOOSE FOLDER", color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp, modifier = Modifier.clickable { onPickSaveFolder() }.border(1.dp, Color.Gray).padding(10.dp))
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(48.dp).background(if (generating) Color(0xFF555555) else Color.White).clickable(enabled = !generating && prompt.isNotBlank()) {
                generating = true; status = "GENERATING..."; error = null
                scope.launch {
                    try {
                        val result = client.generate(prompt, model, width, height, steps.toInt(), cfg,
                            if (enabled1) lora1 else null, strength1, if (enabled2) lora2 else null, strength2)
                        bitmap = result.second; status = "GENERATION COMPLETE"
                    } catch (e: Exception) { status = "GENERATION FAILED"; error = e.message }
                    finally { generating = false }
                }
            }, contentAlignment = Alignment.Center) { Text(if (generating) "GENERATING..." else "GENERATE", color = Color.Black, fontFamily = PhotoMono, fontSize = 12.sp) }
            if (bitmap != null) {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().border(1.dp, Color.Gray).clickable { showSaveResult = true }.padding(12.dp), contentAlignment = Alignment.Center) { Text("SAVE GENERATED IMAGE", color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (error != null) AlertDialog(onDismissRequest = { error = null }, containerColor = Color(0xFF171717), title = { Text("SWARMUI", color = Color.White, fontFamily = PhotoMono) }, text = { Text(error ?: "", color = Color.LightGray, fontFamily = PhotoMono, fontSize = 12.sp) }, confirmButton = { TextButton(onClick = { error = null }) { Text("OK", color = Color.White) } })
    if (showSaveResult) AlertDialog(onDismissRequest = { showSaveResult = false }, containerColor = Color(0xFF171717), title = { Text("SAVE IMAGE", color = Color.White, fontFamily = PhotoMono) }, text = { Text("Save the generated image to your selected folder?", color = Color.LightGray, fontFamily = PhotoMono, fontSize = 12.sp) }, confirmButton = { TextButton(onClick = { showSaveResult = false; if (bitmap != null && !onSaveImage(bitmap!!)) error = "Choose a save folder in Photo Mode first." }) { Text("SAVE", color = Color.White) } }, dismissButton = { TextButton(onClick = { showSaveResult = false }) { Text("CANCEL", color = Color.Gray) } })
}

@Composable private fun SectionLabel(value: String) { Text(value, color = Color.White, fontFamily = PhotoMono, fontSize = 11.sp); Spacer(Modifier.height(10.dp)) }
@Composable private fun SliderRow(label: String, valueLabel: String, value: Float, min: Float, max: Float, step: Float, onChange: (Float) -> Unit) {
    Column(Modifier.padding(top = 12.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Text(label, color = Color.Gray, fontFamily = PhotoMono, fontSize = 9.sp); Spacer(Modifier.weight(1f)); Text(valueLabel, color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp) }; Slider(value, { onChange((min + ((it - min) / step).toInt() * step).coerceIn(min, max)) }, valueRange = min..max) }
}
@Composable private fun SimpleChoice(label: String, values: List<String>, selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Box(Modifier.fillMaxWidth().border(1.dp, Color(0xFF555555)).clickable { expanded = !expanded }.padding(10.dp)) { Text(if (expanded) "HIDE $label LIST" else "CHOOSE $label ▾", color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp) }
        if (expanded) values.take(100).forEach { item -> Text(item, color = if (item == selected) Color.White else Color.Gray, fontFamily = PhotoMono, fontSize = 10.sp, modifier = Modifier.fillMaxWidth().clickable { onSelect(item); expanded = false }.padding(9.dp)) }
    }
}
@Composable private fun LoraSlot(label: String, enabled: Boolean, onEnabled: (Boolean) -> Unit, options: List<String>, selected: String, onSelected: (String) -> Unit, strength: Float, onStrength: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().border(1.dp, Color(0xFF444444)).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text(label, color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp); Spacer(Modifier.weight(1f)); Text(if (enabled) "ON" else "OFF", color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp, modifier = Modifier.clickable { onEnabled(!enabled) }.padding(6.dp)) }
        Spacer(Modifier.height(6.dp))
        if (options.isEmpty()) Text("Connect to SwarmUI to load LoRAs", color = Color.Gray, fontFamily = PhotoMono, fontSize = 9.sp)
        else SimpleChoice(label, options, selected, onSelected)
        Row(verticalAlignment = Alignment.CenterVertically) { Text("STRENGTH", color = Color.Gray, fontFamily = PhotoMono, fontSize = 9.sp); Spacer(Modifier.weight(1f)); Text(String.format("%.2f", strength), color = Color.White, fontFamily = PhotoMono, fontSize = 10.sp) }
        Slider(strength, { onStrength((it * 100).toInt() / 100f) }, valueRange = 0f..2f)
    }
}
