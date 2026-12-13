package com.iquestion.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(
    serverAddress: String,
    geminiApiKey: String,
    geminiModel: String,
    onSave: (String) -> Unit,
    onSaveGemini: (String, String) -> Unit,
    onClearChat: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var address by remember(serverAddress) { mutableStateOf(serverAddress) }
    var apiKey by remember(geminiApiKey) { mutableStateOf(geminiApiKey) }
    var model by remember(geminiModel) { mutableStateOf(geminiModel) }
    var showClearConfirmation by remember { mutableStateOf(false) }
    val validAddress = address.trim().let { it.startsWith("http://") || it.startsWith("https://") }

    Column(
        modifier = modifier.background(Color.Black)
            .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
            .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Text("← BACK", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 14.sp,
            modifier = Modifier.clickable { onBack() }.padding(bottom = 36.dp))
        Text("SETTINGS", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 23.sp)
        Spacer(Modifier.height(36.dp))
        Text("LM STUDIO ADDRESS", color = Color.LightGray, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        Spacer(Modifier.height(12.dp))

        BasicTextField(
            value = address,
            onValueChange = { address = it },
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp, fontFamily = FontFamily.Monospace),
            modifier = Modifier.fillMaxWidth().border(1.dp, Color.Gray).padding(15.dp),
            decorationBox = { inner ->
                Box {
                    if (address.isEmpty()) Text("http://100.x.x.x:1234", color = Color.Gray,
                        fontSize = 14.sp, fontFamily = FontFamily.Monospace)
                    inner()
                }
            }
        )

        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier.fillMaxWidth()
                .background(if (validAddress) Color.White else Color(0xFF444444))
                .clickable(enabled = validAddress) { onSave(address); onBack() }
                .padding(15.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("SAVE", color = Color.Black, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
        }

        Spacer(Modifier.height(30.dp))
        HorizontalDivider(color = Color(0xFF333333))
        Spacer(Modifier.height(22.dp))
        Text("GEMINI CHAT", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 15.sp)
        Spacer(Modifier.height(10.dp))
        Text("API KEY (STORED ENCRYPTED ON THIS DEVICE)", color = Color.LightGray, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
        Spacer(Modifier.height(10.dp))
        BasicTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            textStyle = TextStyle(color = Color.White, fontSize = 13.sp, fontFamily = FontFamily.Monospace),
            modifier = Modifier.fillMaxWidth().border(1.dp, Color.Gray).padding(15.dp),
            decorationBox = { inner -> Box { if (apiKey.isEmpty()) Text("Paste Gemini API key", color = Color.Gray, fontSize = 13.sp, fontFamily = FontFamily.Monospace); inner() } }
        )
        Spacer(Modifier.height(14.dp))
        Text("MODEL", color = Color.LightGray, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
        Spacer(Modifier.height(10.dp))
        BasicTextField(
            value = model,
            onValueChange = { model = it },
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 13.sp, fontFamily = FontFamily.Monospace),
            modifier = Modifier.fillMaxWidth().border(1.dp, Color.Gray).padding(15.dp),
            decorationBox = { inner -> Box { if (model.isEmpty()) Text("gemini-3.5-flash", color = Color.Gray, fontSize = 13.sp, fontFamily = FontFamily.Monospace); inner() } }
        )
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier.fillMaxWidth().background(Color.White)
                .clickable { onSaveGemini(apiKey, model) }
                .padding(15.dp), contentAlignment = Alignment.Center
        ) { Text("SAVE GEMINI SETTINGS", color = Color.Black, fontFamily = FontFamily.Monospace, fontSize = 13.sp) }

        Spacer(Modifier.height(30.dp))
        HorizontalDivider(color = Color(0xFF333333))
        Spacer(Modifier.height(22.dp))
        Text("CLEAR CHAT", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 15.sp)
        Spacer(Modifier.height(10.dp))
        Text(
            "Permanently delete all messages in this conversation.",
            color = Color.Gray, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 17.sp
        )
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier.fillMaxWidth()
                .border(1.dp, Color(0xFF777777))
                .clickable { showClearConfirmation = true }
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("CLEAR CHAT", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        }

        Spacer(Modifier.height(30.dp))
        HorizontalDivider(color = Color(0xFF333333))
        Spacer(Modifier.height(22.dp))
        Text("ABOUT", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 15.sp)
        Spacer(Modifier.height(14.dp))
        Text(
            "i?\nVersion 0.1.0\n\nLocal chat via LM Studio.\nOptional cloud chat via Gemini.\nPhoto generation remains local.",
            color = Color.Gray, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 21.sp
        )
    }


    if (showClearConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearConfirmation = false },
            containerColor = Color(0xFF171717),
            title = {
                Text(
                    "CLEAR CHAT?",
                    color = Color.White,
                    fontFamily = FontFamily.Monospace
                )
            },
            text = {
                Text(
                    "This will permanently delete all messages in this conversation. This action cannot be undone.",
                    color = Color.LightGray,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearChat()
                        showClearConfirmation = false
                    }
                ) {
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
