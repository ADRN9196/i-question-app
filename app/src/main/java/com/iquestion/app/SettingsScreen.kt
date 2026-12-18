package com.iquestion.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(
    colibriAddress: String,
    lmStudioAddress: String,
    selectedEngine: String,
    swarmAddress: String,
    onSaveColibri: (String) -> Unit,
    onSaveLmStudio: (String) -> Unit,
    onSelectEngine: (String) -> Unit,
    onSaveSwarm: (String) -> Unit,
    onClearChat: () -> Unit,
    activeModel: String,
    onRefreshModel: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var colibri by remember(colibriAddress) { mutableStateOf(colibriAddress) }
    var lmStudio by remember(lmStudioAddress) { mutableStateOf(lmStudioAddress) }
    var swarm by remember(swarmAddress) { mutableStateOf(swarmAddress) }
    var showClearConfirmation by remember { mutableStateOf(false) }

    @Composable
    fun field(value: String, onValueChange: (String) -> Unit, hint: String) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 13.sp, fontFamily = FontFamily.Monospace),
            modifier = Modifier.fillMaxWidth().border(1.dp, Color.Gray).padding(13.dp),
            decorationBox = { inner -> Box {
                if (value.isEmpty()) Text(hint, color = Color.Gray, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                inner()
            } }
        )
    }

    @Composable
    fun saveButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
        Box(
            Modifier.fillMaxWidth()
                .background(if (enabled) Color.White else Color(0xFF444444))
                .clickable(enabled = enabled, onClick = onClick)
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) { Text(label, color = Color.Black, fontFamily = FontFamily.Monospace, fontSize = 12.sp) }
    }

    Column(
        modifier = modifier.background(Color.Black)
            .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
            .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Text("← BACK", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 14.sp,
            modifier = Modifier.clickable { onBack() }.padding(bottom = 28.dp))
        Text("SETTINGS", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 23.sp)
        Spacer(Modifier.height(26.dp))

        Text("CHAT ENGINE", color = Color.LightGray, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("COLIBRI", "LM STUDIO").forEach { engine ->
                Box(
                    Modifier.weight(1f)
                        .border(1.dp, if (selectedEngine == engine) Color.White else Color.Gray)
                        .background(if (selectedEngine == engine) Color.White else Color.Black)
                        .clickable { onSelectEngine(engine); onRefreshModel() }
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(engine, color = if (selectedEngine == engine) Color.Black else Color.White,
                        fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        HorizontalDivider(color = Color(0xFF333333))
        Spacer(Modifier.height(20.dp))

        Text("COLIBRI BASE URL", color = Color.LightGray, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        Spacer(Modifier.height(9.dp))
        field(colibri, { colibri = it }, "http://[computer-name].[private-dns-code].ts.net")
        Spacer(Modifier.height(10.dp))
        saveButton("SAVE COLIBRI URL", colibri.startsWith("http://") || colibri.startsWith("https://")) {
            onSaveColibri(colibri)
        }

        Spacer(Modifier.height(20.dp))
        Text("LM STUDIO BASE URL", color = Color.LightGray, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        Spacer(Modifier.height(9.dp))
        field(lmStudio, { lmStudio = it }, "http://100.124.89.10:1234")
        Spacer(Modifier.height(10.dp))
        saveButton("SAVE LM STUDIO URL", lmStudio.startsWith("http://") || lmStudio.startsWith("https://")) {
            onSaveLmStudio(lmStudio)
        }

        Spacer(Modifier.height(20.dp))
        Text("ACTIVE ENGINE MODEL", color = Color.LightGray, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        Spacer(Modifier.height(8.dp))
        Text(activeModel, color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp)
        Spacer(Modifier.height(8.dp))
        Text("REFRESH MODEL", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 11.sp,
            modifier = Modifier.clickable { onRefreshModel() }.border(1.dp, Color.Gray).padding(horizontal = 12.dp, vertical = 9.dp))

        Spacer(Modifier.height(24.dp))
        HorizontalDivider(color = Color(0xFF333333))
        Spacer(Modifier.height(20.dp))
        Text("SWARMUI ADDRESS", color = Color.LightGray, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        Spacer(Modifier.height(9.dp))
        field(swarm, { swarm = it }, "http://100.124.89.10:7801")
        Spacer(Modifier.height(10.dp))
        saveButton("SAVE SWARMUI ADDRESS", swarm.startsWith("http://") || swarm.startsWith("https://")) {
            onSaveSwarm(swarm)
        }

        Spacer(Modifier.height(24.dp))
        HorizontalDivider(color = Color(0xFF333333))
        Spacer(Modifier.height(20.dp))
        Text("CLEAR CHAT", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 15.sp)
        Spacer(Modifier.height(8.dp))
        Text("Permanently delete all messages in this conversation.",
            color = Color.Gray, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 17.sp)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().border(1.dp, Color(0xFF777777))
            .clickable { showClearConfirmation = true }.padding(13.dp), contentAlignment = Alignment.Center) {
            Text("CLEAR CHAT", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        }

        Spacer(Modifier.height(24.dp))
        HorizontalDivider(color = Color(0xFF333333))
        Spacer(Modifier.height(20.dp))
        Text("ABOUT", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 15.sp)
        Spacer(Modifier.height(12.dp))
        Text("i?\nVersion 0.1.0\n\nA minimal interface for local AI.\nChat via COLIBRI or LM Studio.\nRemote access via Tailscale.",
            color = Color.Gray, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 21.sp)
    }

    if (showClearConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearConfirmation = false },
            containerColor = Color(0xFF171717),
            title = { Text("CLEAR CHAT?", color = Color.White, fontFamily = FontFamily.Monospace) },
            text = { Text("This will permanently delete all messages in this conversation. This action cannot be undone.",
                color = Color.LightGray, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
            confirmButton = {
                TextButton(onClick = { onClearChat(); showClearConfirmation = false }) {
                    Text("CLEAR", color = Color.White, fontFamily = FontFamily.Monospace)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmation = false }) {
                    Text("CANCEL", color = Color.LightGray, fontFamily = FontFamily.Monospace)
                }
            }
        )
    }
}
