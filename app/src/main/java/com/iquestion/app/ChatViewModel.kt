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

    private val defaultColibriAddress = "http://[computer-name].[private-dns-code].ts.net"
    private val storedColibriAddress = preferences.getString("colibri_address", null)
        ?: preferences.getString("server_address", null)
    private val initialColibriAddress = if (
        storedColibriAddress.isNullOrBlank() ||
        storedColibriAddress == "http://100.124.89.10:8790/v1" ||
        storedColibriAddress == "http://100.124.89.10:8000/v1" ||
        storedColibriAddress == "http://100.124.89.10:8000" ||
        storedColibriAddress == "http://100.124.89.10:1234"
    ) defaultColibriAddress else storedColibriAddress

    private val _colibriAddress = MutableStateFlow(initialColibriAddress)
    val colibriAddress: StateFlow<String> = _colibriAddress.asStateFlow()

    private val defaultLmStudioAddress = "http://100.124.89.10:1234"
    private val storedLmStudioAddress = preferences.getString("lmstudio_address", null)
    private val _lmStudioAddress = MutableStateFlow(storedLmStudioAddress ?: defaultLmStudioAddress)
    val lmStudioAddress: StateFlow<String> = _lmStudioAddress.asStateFlow()

    private val _selectedEngine = MutableStateFlow(
        preferences.getString("chat_engine", "COLIBRI") ?: "COLIBRI"
    )
    val selectedEngine: StateFlow<String> = _selectedEngine.asStateFlow()

    private val defaultSwarmAddress = "http://100.124.89.10:7801"
    private val storedSwarmAddress = preferences.getString("swarm_address", null)
    private val initialSwarmAddress = if (storedSwarmAddress == null || storedSwarmAddress == "http://100.124.89.10:1234") {
        defaultSwarmAddress.also { preferences.edit().putString("swarm_address", it).apply() }
    } else storedSwarmAddress
    private val _swarmAddress = MutableStateFlow(initialSwarmAddress)
    val swarmAddress: StateFlow<String> = _swarmAddress.asStateFlow()
    val savedPhotoFolder: String? get() = preferences.getString("photo_folder", null)

    fun saveColibriAddress(address: String) {
        val cleaned = address.trim().trimEnd('/')
        _colibriAddress.value = cleaned
        preferences.edit().putString("colibri_address", cleaned).putString("server_address", cleaned).apply()
        _status.value = "READY"
    }

    fun saveLmStudioAddress(address: String) {
        val cleaned = address.trim().trimEnd('/')
        _lmStudioAddress.value = cleaned
        preferences.edit().putString("lmstudio_address", cleaned).apply()
        _status.value = "READY"
    }

    fun selectEngine(engine: String) {
        if (engine != "COLIBRI" && engine != "LM STUDIO") return
        _selectedEngine.value = engine
        preferences.edit().putString("chat_engine", engine).apply()
        _activeModel.value = "NOT CHECKED"
        _status.value = "READY"
    }

    private fun activeAddress(): String =
        if (_selectedEngine.value == "LM STUDIO") _lmStudioAddress.value else _colibriAddress.value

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

    fun refreshActiveModel() {
        val address = activeAddress()
        if (address.isBlank() || address.contains("[computer-name]")) {
            _activeModel.value = "SET THE ${_selectedEngine.value} ADDRESS IN SETTINGS"
            return
        }
        _activeModel.value = "CHECKING..."
        viewModelScope.launch {
            try {
                _activeModel.value = if (_selectedEngine.value == "LM STUDIO") {
                    LmStudioClient(address).getModelId()
                } else {
                    ColibriClient(address).getLoadedModelId()
                }
            } catch (error: Exception) {
                _activeModel.value = "UNAVAILABLE: ${error.message ?: "Connection error"}"
            }
        }
    }

    // Kept as a compatibility alias for existing UI call sites.
    fun refreshColibriModel() = refreshActiveModel()

    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()

    fun clearChat() {
        _messages.value = emptyList()
        _status.value = if (activeAddress().isBlank()) "NOT CONNECTED" else "READY"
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

    // Compatibility for any existing references to the old single-server save method.
    fun saveServerAddress(address: String) = saveColibriAddress(address)

    fun send(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _sending.value) return
        val engine = _selectedEngine.value
        val address = activeAddress()
        if (address.isBlank() || address.contains("[computer-name]")) {
            _status.value = "SET ${engine} ADDRESS IN SETTINGS"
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
                if (engine == "LM STUDIO") {
                    val client = LmStudioClient(address)
                    val modelId = client.getModelId()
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
                } else {
                    val client = ColibriClient(address)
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
