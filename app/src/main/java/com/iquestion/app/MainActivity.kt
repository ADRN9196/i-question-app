package com.iquestion.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        window.decorView.systemUiVisibility = 0

        setContent {
            val vm: ChatViewModel = viewModel()
            val address by vm.serverAddress.collectAsState()
            val messages by vm.messages.collectAsState()
            val status by vm.status.collectAsState()
            val sending by vm.sending.collectAsState()
            var showSettings by remember { mutableStateOf(false) }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color.Black,
                    surface = Color(0xFF111111),
                    primary = Color.White,
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                if (showSettings) {
                    SettingsScreen(
                        serverAddress = address,
                        onSave = vm::saveServerAddress,
                        onClearChat = vm::clearChat,
                        onBack = { showSettings = false },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    ChatScreen(messages, status, sending, vm::send, { showSettings = true }, Modifier.fillMaxSize())
                }
            }
        }
    }
}
