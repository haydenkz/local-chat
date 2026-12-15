package com.llamacpp.mobile.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.llamacpp.mobile.data.repo.SettingsRepository
import com.llamacpp.mobile.data.tools.ChatTool
import com.llamacpp.mobile.data.tools.PythonTool
import com.llamacpp.mobile.data.tools.ToolRegistry
import com.llamacpp.mobile.data.tools.WebSearchTool
import com.llamacpp.mobile.domain.model.baseUrlError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ToolCheckState(
    val testing: Boolean = false,
    val ok: Boolean? = null,
    val message: String? = null,
)

class ToolsViewModel(
    registry: ToolRegistry,
    private val pythonTool: PythonTool,
    private val webSearchTool: WebSearchTool,
    private val settingsRepository: SettingsRepository,
    private val appScope: CoroutineScope,
) : ViewModel() {

    val tools: List<ChatTool> = registry.all()

    val disabled: StateFlow<Set<String>> = settingsRepository.disabledTools
        .catch { emit(emptySet()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private val _pythonTest = MutableStateFlow(ToolCheckState())
    val pythonTest: StateFlow<ToolCheckState> = _pythonTest.asStateFlow()

    private val _searxngUrl = MutableStateFlow("")
    val searxngUrl: StateFlow<String> = _searxngUrl.asStateFlow()

    private val _searxngError = MutableStateFlow<String?>(null)
    val searxngError: StateFlow<String?> = _searxngError.asStateFlow()

    private val _searxngTest = MutableStateFlow(ToolCheckState())
    val searxngTest: StateFlow<ToolCheckState> = _searxngTest.asStateFlow()

    private var persistJob: Job? = null
    private var pendingSearxngSave: String? = null

    init {
        viewModelScope.launch {
            _searxngUrl.value = runCatching { settingsRepository.searxngUrl.first() }.getOrDefault("")
        }
    }

    override fun onCleared() {
        pendingSearxngSave?.let { url ->
            pendingSearxngSave = null
            appScope.launch { runCatching { settingsRepository.setSearxngUrl(url) } }
        }
    }

    fun setEnabled(name: String, enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setToolEnabled(name, enabled) }
    }

    fun setSearxngUrl(url: String) {
        _searxngUrl.value = url
        _searxngTest.value = ToolCheckState()
        val trimmed = url.trim()
        val err = if (trimmed.isEmpty()) null else baseUrlError(trimmed)
        _searxngError.value = err
        if (err != null) {
            persistJob?.cancel()
            pendingSearxngSave = null
            return
        }

        pendingSearxngSave = trimmed
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            delay(400L)
            pendingSearxngSave = null
            settingsRepository.setSearxngUrl(trimmed)
        }
    }

    fun testSearxng() {
        if (_searxngTest.value.testing) return
        val url = _searxngUrl.value.trim()
        val err = baseUrlError(url)
        if (err != null) {
            _searxngError.value = err
            return
        }
        viewModelScope.launch {
            _searxngTest.value = ToolCheckState(testing = true)
            val result = webSearchTool.testSearxng(url)
            _searxngTest.value = result.fold(
                onSuccess = { ToolCheckState(testing = false, ok = true, message = it) },
                onFailure = { ToolCheckState(testing = false, ok = false, message = it.message ?: "Failed") },
            )
        }
    }

    fun testPython() {
        if (_pythonTest.value.testing) return
        viewModelScope.launch {
            _pythonTest.value = ToolCheckState(testing = true)
            val result = pythonTool.testRuntime()
            _pythonTest.value = result.fold(
                onSuccess = { ToolCheckState(testing = false, ok = true, message = it) },
                onFailure = { ToolCheckState(testing = false, ok = false, message = it.message ?: "Failed") },
            )
        }
    }
}
