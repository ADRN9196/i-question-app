package com.iquestion.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Mono = FontFamily.Monospace

@Composable
fun ChatScreen(
    messages: List<ChatMessage>,
    status: String,
    sending: Boolean,
    onSend: (String) -> Unit,
    onSettings: () -> Unit,
    onClearChat: () -> Unit,
    onDeleteMessage: (String) -> Unit,
    onResendMessage: (ChatMessage) -> Unit,
    selectedMode: String,
    onModeSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var input by remember { mutableStateOf("") }
    var showClearConfirmation by remember { mutableStateOf(false) }
    var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(messages.size, messages.lastOrNull()?.text) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Column(
        modifier = modifier
            .background(Color.Black)
            .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
            .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
            .imePadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(58.dp)
                .border(0.5.dp, Color(0xFF333333)).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("i?", color = Color.White, fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 20.sp)
            Spacer(Modifier.weight(1f))
            Text(status, color = Color.Gray, fontFamily = Mono, fontSize = 9.sp)
            Text("  ⧉", color = Color.White, fontSize = 19.sp,
                modifier = Modifier.clickable {
                    val transcript = messages.joinToString("\n\n") {
                        (if (it.role == "user") "YOU" else "i?") + "\n" + it.text
                    }
                    if (transcript.isNotBlank()) clipboard.setText(AnnotatedString(transcript))
                }.padding(start = 10.dp))
            Text("⚙", color = Color.White, fontSize = 19.sp,
                modifier = Modifier.clickable { onSettings() }.padding(start = 12.dp))
        }

        ModeTabs(selectedMode, onModeSelect)

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(messages, key = { it.id }) { message ->
                MessageBubble(message, onLongPress = { selectedMessage = message })
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().border(0.5.dp, Color(0xFF333333)).padding(12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier.size(36.dp).clickable { showClearConfirmation = true },
                contentAlignment = Alignment.Center
            ) { Text("⌫", color = Color.White, fontSize = 20.sp, fontFamily = Mono) }
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f).heightIn(min = 46.dp, max = 140.dp)
                    .border(1.dp, Color(0xFF555555), RoundedCornerShape(2.dp)).padding(12.dp),
                textStyle = TextStyle(color = Color.White, fontFamily = Mono, fontSize = 14.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (!sending && input.isNotBlank()) {
                        onSend(input); input = ""; keyboard?.hide()
                    }
                }),
                decorationBox = { inner ->
                    Box {
                        if (input.isEmpty()) Text("Message...", color = Color.Gray, fontFamily = Mono, fontSize = 14.sp)
                        inner()
                    }
                }
            )
            Box(
                modifier = Modifier.size(46.dp)
                    .background(if (sending) Color(0xFF777777) else Color.White)
                    .clickable(enabled = !sending && input.isNotBlank()) {
                        onSend(input); input = ""; keyboard?.hide()
                    },
                contentAlignment = Alignment.Center
            ) { Text("↑", color = Color.Black, fontSize = 24.sp, fontFamily = Mono) }
        }
    }

    selectedMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { selectedMessage = null },
            containerColor = Color(0xFF171717),
            title = { Text("MESSAGE", color = Color.White, fontFamily = Mono) },
            text = { Text("Choose an action for this message.", color = Color.LightGray, fontFamily = Mono, fontSize = 12.sp) },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(message.text))
                        selectedMessage = null
                    }) { Text("COPY", color = Color.White, fontFamily = Mono) }
                    TextButton(onClick = {
                        onDeleteMessage(message.id)
                        selectedMessage = null
                    }) { Text("DELETE", color = Color.White, fontFamily = Mono) }
                    TextButton(onClick = {
                        onResendMessage(message)
                        selectedMessage = null
                    }, enabled = !sending) { Text("RESEND", color = Color.White, fontFamily = Mono) }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedMessage = null }) {
                    Text("CLOSE", color = Color.LightGray, fontFamily = Mono)
                }
            }
        )
    }

    if (showClearConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearConfirmation = false },
            containerColor = Color(0xFF171717),
            title = { Text("CLEAR CHAT?", color = Color.White, fontFamily = Mono) },
            text = { Text("This will clear the current conversation. This action cannot be undone.", color = Color.LightGray, fontFamily = Mono, fontSize = 12.sp) },
            confirmButton = {
                TextButton(onClick = { onClearChat(); showClearConfirmation = false }) {
                    Text("CLEAR", color = Color.White, fontFamily = Mono)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmation = false }) {
                    Text("CANCEL", color = Color.LightGray, fontFamily = Mono)
                }
            }
        )
    }
}

@Composable
private fun MessageBubble(message: ChatMessage, onLongPress: () -> Unit) {
    val isUser = message.role == "user"
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Text(if (isUser) "YOU" else "i?", color = Color.Gray, fontSize = 10.sp,
            fontFamily = Mono, modifier = Modifier.padding(bottom = 5.dp))
        Box(
            modifier = Modifier.widthIn(max = 310.dp)
                .background(if (isUser) Color.White else Color(0xFF202020), RoundedCornerShape(2.dp))
                .pointerInput(message.id, message.text) {
                    detectTapGestures(onLongPress = { _ -> onLongPress() })
                }
                .padding(13.dp)
        ) {
            Text(message.text, color = if (isUser) Color.Black else Color.White,
                fontFamily = Mono, fontSize = 14.sp, lineHeight = 21.sp)
        }
    }
}
