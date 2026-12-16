package com.iquestion.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = application.getSharedPreferences("i_question_settings", 0)

    private val defaultColibriAddress = "http://100.124.89.10:8790/v1"
    private val storedColibriAddress = preferences.getString("server_address", null)
    private val initialColibriAddress = if (
        storedColibriAddress == null || storedColibriAddress == "http://100.124.89.10:1234" || storedColibriAddress == "http://100.124.89.10:8000/v1" || storedColibriAddress == "http://100.124.89.10:8000"
    ) {
        defaultColibriAddress.also { preferences.edit().putString("server_address", it).apply() }
    } else storedColibriAddress
    private val _serverAddress = MutableStateFlow(initialColibriAddress)
    val serverAddress: StateFlow<String> = _serverAddress.asStateFlow()

    private val defaultSwarmAddress = "http://100.124.89.10:7801"
    private val storedSwarmAddress = preferences.getString("swarm_address", null)
    private val initialSwarmAddress = if (storedSwarmAddress == null || storedSwarmAddress == "http://100.124.89.10:1234") {
        defaultSwarmAddress.also { preferences.edit().putString("swarm_address", it).apply() }
    } else storedSwarmAddress
    private val _swarmAddress = MutableStateFlow(initialSwarmAddress)
    val swarmAddress: StateFlow<String> = _swarmAddress.asStateFlow()
    val savedPhotoFolder: String? get() = preferences.getString("photo_folder", null)

    fun saveSwarmAddress(address: String) {
        val cleaned = address.trim().trimEnd('/')
        _swarmAddress.value = cleaned
        preferences.edit().putString("swarm_address", cleaned).apply()
    }

    fun savePhotoFolder(uri: String) { preferences.edit().putString("photo_folder", uri).apply() }

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _status = MutableStateFlow("NOT CONNECTED")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _activeModel = MutableStateFlow("NOT CHECKED")
    val activeModel: StateFlow<String> = _activeModel.asStateFlow()

    fun refreshColibriModel() {
        val address = _serverAddress.value
        if (address.isBlank()) {
            _activeModel.value = "SERVER ADDRESS NOT SET"
            return
        }
        _activeModel.value = "CHECKING..."
        viewModelScope.launch {
            try {
                _activeModel.value = ColibriClient(address).getLoadedModelId()
            } catch (error: Exception) {
                _activeModel.value = "UNAVAILABLE: ${error.message ?: "Connection error"}"
            }
        }
    }

    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()

    fun clearChat() {
        // Conversation messages are held only in memory; clearing removes them immediately.
        _messages.value = emptyList()
        _status.value = if (_serverAddress.value.isBlank()) "NOT CONNECTED" else "READY"
    }

    fun deleteMessage(messageId: String) {
        _messages.update { current -> current.filterNot { it.id == messageId } }
    }

    fun resendMessage(message: ChatMessage) {
        if (_sending.value) return
        val current = _messages.value
        val prompt = if (message.role == "user") {
            message.text
        } else {
            val selectedIndex = current.indexOfFirst { it.id == message.id }
            current.take(selectedIndex.coerceAtLeast(0)).lastOrNull { it.role == "user" }?.text.orEmpty()
        }
        if (prompt.isNotBlank()) send(prompt)
    }

    fun saveServerAddress(address: String) {
        val cleaned = address.trim().trimEnd('/')
        _serverAddress.value = cleaned
        preferences.edit().putString("server_address", cleaned).apply()
        _status.value = if (cleaned.isBlank()) "NOT CONNECTED" else "READY"
    }

    fun send(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _sending.value) return
        val address = _serverAddress.value
        if (address.isBlank()) {
            _status.value = "SET SERVER IN SETTINGS"
            return
        }
        if (!address.startsWith("http://") && !address.startsWith("https://")) {
            _status.value = "INVALID SERVER ADDRESS"
            return
        }

        val userMessage = ChatMessage(UUID.randomUUID().toString(), "user", text)
        val assistantId = UUID.randomUUID().toString()
        _messages.update { it + userMessage }
        _sending.value = true
        _status.value = "CONNECTING"

        viewModelScope.launch {
            try {
                val client = ColibriClient(address)
                // Discover the model currently exposed by COLIBRI on every send.
                // This avoids stale IDs after changing the loaded model on the PC.
                val modelId = client.getLoadedModelId()
                _activeModel.value = modelId
                _messages.update { it + ChatMessage(assistantId, "assistant", "") }
                _status.value = "GENERATING"

                client.streamChat(modelId, _messages.value.filter { it.id != assistantId }) { token ->
                    _messages.update { current ->
                        current.map { message ->
                            if (message.id == assistantId) message.copy(text = message.text + token)
                            else message
                        }
                    }
                }
                _status.value = "CONNECTED"
            } catch (error: Exception) {
                _status.value = "ERROR"
                val detail = error.message ?: "Unknown connection error"
                _messages.update { current ->
                    current + ChatMessage(UUID.randomUUID().toString(), "assistant", "Connection error: $detail")
                }
            } finally {
                _sending.value = false
            }
        }
    }
}
