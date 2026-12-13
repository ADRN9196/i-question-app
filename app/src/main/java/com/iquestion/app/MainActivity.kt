package com.iquestion.app

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        window.decorView.systemUiVisibility = 0

        setContent {
            val vm: ChatViewModel = viewModel()
            val address by vm.serverAddress.collectAsState()
            val swarmAddress by vm.swarmAddress.collectAsState()
            val messages by vm.messages.collectAsState()
            val status by vm.status.collectAsState()
            val sending by vm.sending.collectAsState()
            var showSettings by remember { mutableStateOf(false) }
            var selectedTab by remember { mutableStateOf("CHAT") }
            var saveFolder by remember { mutableStateOf(vm.savedPhotoFolder) }
            val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                if (uri != null) {
                    try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Exception) { }
                    val selectedFolder = uri.toString(); saveFolder = selectedFolder; vm.savePhotoFolder(selectedFolder)
                    val root = DocumentFile.fromTreeUri(this@MainActivity, uri)
                    if (root?.findFile(".nomedia") == null) root?.createFile("application/octet-stream", ".nomedia")
                }
            }
            fun saveBitmap(bitmap: Bitmap): Boolean {
                val uri = saveFolder?.let { android.net.Uri.parse(it) } ?: return false
                return try {
                    val root = DocumentFile.fromTreeUri(this@MainActivity, uri) ?: return false
                    if (root.findFile(".nomedia") == null) root.createFile("application/octet-stream", ".nomedia")
                    val filename = "i-question-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.png"
                    val file = root.createFile("image/png", filename) ?: return false
                    contentResolver.openOutputStream(file.uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: return false
                    true
                } catch (_: Exception) { false }
            }

            MaterialTheme(colorScheme = darkColorScheme(background = Color.Black, surface = Color(0xFF111111), primary = Color.White, onBackground = Color.White, onSurface = Color.White)) {
                when {
                    showSettings -> SettingsScreen(
                        serverAddress = address, swarmAddress = swarmAddress,
                        onSave = vm::saveServerAddress, onSaveSwarm = vm::saveSwarmAddress,
                        onClearChat = vm::clearChat, onBack = { showSettings = false }, modifier = Modifier.fillMaxSize()
                    )
                    selectedTab == "CHAT" -> Column(Modifier.fillMaxSize().background(Color.Black)) {
                        ChatScreen(messages = messages, status = status, sending = sending, onSend = vm::send,
                            onSettings = { showSettings = true }, onClearChat = vm::clearChat,
                            modifier = Modifier.weight(1f).fillMaxWidth())
                        BottomTabs(selectedTab) { selectedTab = it }
                    }
                    else -> Column(Modifier.fillMaxSize().background(Color.Black)) {
                        PhotoScreen(swarmAddress = swarmAddress, onSettings = { showSettings = true },
                            onPickSaveFolder = { folderPicker.launch(null) }, onSaveImage = ::saveBitmap,
                            modifier = Modifier.weight(1f).fillMaxWidth())
                        BottomTabs(selectedTab) { selectedTab = it }
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomTabs(selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().height(52.dp).background(Color.Black), verticalAlignment = Alignment.CenterVertically) {
        listOf("CHAT", "PHOTO").forEach { tab ->
            Box(Modifier.weight(1f).fillMaxHeight().clickable { onSelect(tab) }, contentAlignment = Alignment.Center) {
                Text(tab, color = if (selected == tab) Color.White else Color.Gray, fontSize = 10.sp, letterSpacing = 1.sp)
            }
        }
    }
}
