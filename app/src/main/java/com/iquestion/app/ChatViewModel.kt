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

    private val _serverAddress = MutableStateFlow(preferences.getString("server_address", "http://100.124.89.10:1234") ?: "")
    val serverAddress: StateFlow<String> = _serverAddress.asStateFlow()

    private val _chatProvider = MutableStateFlow(preferences.getString("chat_provider", "LOCAL") ?: "LOCAL")
    val chatProvider: StateFlow<String> = _chatProvider.asStateFlow()

    private val _geminiModel = MutableStateFlow(preferences.getString("gemini_model", "gemini-3.5-flash") ?: "gemini-3.5-flash")
    val geminiModel: StateFlow<String> = _geminiModel.asStateFlow()

    private val _geminiApiKey = MutableStateFlow(SecureKeyStore.load(application))
    val geminiApiKey: StateFlow<String> = _geminiApiKey.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _status = MutableStateFlow("NOT CONNECTED")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()

    fun clearChat() {
        _messages.value = emptyList()
        _status.value = if (_chatProvider.value == "GEMINI") "GEMINI READY" else if (_serverAddress.value.isBlank()) "NOT CONNECTED" else "READY"
    }

    fun saveServerAddress(address: String) {
        val cleaned = address.trim().trimEnd('/')
        _serverAddress.value = cleaned
        preferences.edit().putString("server_address", cleaned).apply()
        if (_chatProvider.value == "LOCAL") _status.value = if (cleaned.isBlank()) "NOT CONNECTED" else "READY"
    }

    fun saveGeminiSettings(apiKey: String, model: String) {
        val cleanedModel = model.trim().ifBlank { "gemini-3.5-flash" }
        _geminiApiKey.value = apiKey
        _geminiModel.value = cleanedModel
        SecureKeyStore.save(getApplication<Application>(), apiKey)
        preferences.edit().putString("gemini_model", cleanedModel).apply()
        if (_chatProvider.value == "GEMINI") _status.value = if (apiKey.isBlank()) "ADD GEMINI API KEY" else "GEMINI READY"
    }

    fun setChatProvider(provider: String) {
        if (provider != "LOCAL" && provider != "GEMINI") return
        _chatProvider.value = provider
        preferences.edit().putString("chat_provider", provider).apply()
        _status.value = if (provider == "GEMINI") {
            if (_geminiApiKey.value.isBlank()) "ADD GEMINI API KEY" else "GEMINI READY"
        } else {
            if (_serverAddress.value.isBlank()) "NOT CONNECTED" else "READY"
        }
    }

    fun send(rawText: String) {
        // Validate without trimming: the exact text entered is retained and sent.
        if (rawText.isBlank() || _sending.value) return
        val provider = _chatProvider.value
        val address = _serverAddress.value
        val apiKey = _geminiApiKey.value
        if (provider == "LOCAL") {
            if (address.isBlank()) { _status.value = "SET SERVER IN SETTINGS"; return }
            if (!address.startsWith("http://") && !address.startsWith("https://")) {
                _status.value = "INVALID SERVER ADDRESS"; return
            }
        } else if (apiKey.isBlank()) {
            _status.value = "ADD GEMINI API KEY IN SETTINGS"
            return
        }

        val userMessage = ChatMessage(UUID.randomUUID().toString(), "user", rawText)
        val assistantId = UUID.randomUUID().toString()
        _messages.update { it + userMessage }
        _sending.value = true
        _status.value = if (provider == "GEMINI") "CONNECTING TO GEMINI" else "CONNECTING"

        viewModelScope.launch {
            try {
                if (provider == "LOCAL") {
                    val client = LmStudioClient(address)
                    val modelId = client.getModelId()
                    _messages.update { it + ChatMessage(assistantId, "assistant", "") }
                    _status.value = "GENERATING"
                    client.streamChat(modelId, _messages.value.filter { it.id != assistantId }) { token ->
                        _messages.update { current -> current.map { message ->
                            if (message.id == assistantId) message.copy(text = message.text + token) else message
                        } }
                    }
                    _status.value = "CONNECTED"
                } else {
                    _status.value = "GENERATING WITH GEMINI"
                    val response = GeminiClient(apiKey, _geminiModel.value)
                        .generate(_messages.value.filter { it.id != assistantId })
                    _messages.update { it + ChatMessage(assistantId, "assistant", response) }
                    _status.value = "GEMINI CONNECTED"
                }
            } catch (error: Exception) {
                _status.value = "ERROR"
                val detail = error.message ?: "Unknown connection error"
                _messages.update { current -> current + ChatMessage(UUID.randomUUID().toString(), "assistant", "Connection error: $detail") }
            } finally {
                _sending.value = false
            }
        }
    }
}
