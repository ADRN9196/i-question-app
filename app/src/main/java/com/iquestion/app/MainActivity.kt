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
            val colibriAddress by vm.colibriAddress.collectAsState()
            val lmStudioAddress by vm.lmStudioAddress.collectAsState()
            val selectedEngine by vm.selectedEngine.collectAsState()
            val swarmAddress by vm.swarmAddress.collectAsState()
            val messages by vm.messages.collectAsState()
            val status by vm.status.collectAsState()
            val activeModel by vm.activeModel.collectAsState()
            val sending by vm.sending.collectAsState()
            var showSettings by remember { mutableStateOf(false) }
            LaunchedEffect(showSettings, selectedEngine) { if (showSettings) vm.refreshActiveModel() }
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
                        colibriAddress = colibriAddress, lmStudioAddress = lmStudioAddress,
                        selectedEngine = selectedEngine, swarmAddress = swarmAddress,
                        onSaveColibri = vm::saveColibriAddress, onSaveLmStudio = vm::saveLmStudioAddress,
                        onSelectEngine = vm::selectEngine, onSaveSwarm = vm::saveSwarmAddress,
                        onClearChat = vm::clearChat, activeModel = activeModel,
                        onRefreshModel = vm::refreshActiveModel,
                        onBack = { showSettings = false }, modifier = Modifier.fillMaxSize()
                    )
                    selectedTab == "CHAT" -> Column(Modifier.fillMaxSize().background(Color.Black)) {
                        ChatScreen(messages = messages, status = status, sending = sending, onSend = vm::send,
                            onSettings = { showSettings = true }, onClearChat = vm::clearChat,
                            onDeleteMessage = vm::deleteMessage, onResendMessage = vm::resendMessage,
                            selectedMode = selectedTab, onModeSelect = { selectedTab = it },
                            modifier = Modifier.fillMaxSize())
                    }
                    else -> Column(Modifier.fillMaxSize().background(Color.Black)) {
                        PhotoScreen(swarmAddress = swarmAddress, onSettings = { showSettings = true },
                            onPickSaveFolder = { folderPicker.launch(null) }, onSaveImage = ::saveBitmap,
                            selectedMode = selectedTab, onModeSelect = { selectedTab = it },
                            modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

