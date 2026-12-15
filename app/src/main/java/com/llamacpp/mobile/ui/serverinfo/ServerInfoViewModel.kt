package com.llamacpp.mobile.ui.serverinfo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.llamacpp.mobile.data.remote.LlamaApi
import com.llamacpp.mobile.data.repo.ServerRepository
import com.llamacpp.mobile.domain.model.LlamaModel
import com.llamacpp.mobile.domain.model.ServerConfig
import com.llamacpp.mobile.domain.model.ServerProps
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

data class ServerInfoUiState(
    val server: ServerConfig? = null,
    val props: ServerProps? = null,
    val models: List<LlamaModel> = emptyList(),
    val selectedModel: String? = null,
    val slotsJson: String? = null,
    val slotsError: String? = null,
    val metricsText: String? = null,
    val metricsError: String? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

class ServerInfoViewModel(
    private val api: LlamaApi,
    private val serverRepository: ServerRepository,
) : ViewModel() {

    private val prettyJson = Json { prettyPrint = true; ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(ServerInfoUiState())
    val state: StateFlow<ServerInfoUiState> = _state.asStateFlow()

    private var refreshJob: Job? = null
    private var runtimeJob: Job? = null

    init {
        viewModelScope.launch {
            serverRepository.activeServer
                .distinctUntilChanged()
                .catch { emit(ServerRepository.defaultServer()) }
                .collect { server ->
                    _state.update {
                        it.copy(
                            server = server,
                            props = null,
                            models = emptyList(),
                            selectedModel = null,
                            slotsJson = null,
                            slotsError = null,
                            metricsText = null,
                            metricsError = null,
                            error = null,
                        )
                    }
                    refresh()
                }
        }
    }

    fun selectModel(model: String) {
        _state.update {
            it.copy(
                selectedModel = model,
                slotsJson = null,
                slotsError = null,
                metricsText = null,
                metricsError = null,
            )
        }
        loadRuntime(model)
    }

    fun refresh() {
        val server = _state.value.server ?: return
        refreshJob?.cancel()
        runtimeJob?.cancel()
        refreshJob = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val propsResult = runCatching { api.props(server) }
            val modelsResult = runCatching { api.models(server) }
            val props = propsResult.getOrNull()
            val models = modelsResult.getOrDefault(emptyList())
            val selected = _state.value.selectedModel?.takeIf { id -> models.any { it.id == id } }
                ?: models.firstOrNull { it.isLoaded }?.id
                ?: models.firstOrNull()?.id
            val error = if (propsResult.isFailure && modelsResult.isFailure) {
                modelsResult.exceptionOrNull()?.message
                    ?: propsResult.exceptionOrNull()?.message
                    ?: "Could not reach server"
            } else {
                null
            }
            _state.update {
                it.copy(
                    props = props,
                    models = models,
                    selectedModel = selected,
                    loading = false,
                    error = error,
                )
            }
            selected?.let { loadRuntime(it) }
        }
    }

    private fun loadRuntime(model: String) {
        val server = _state.value.server ?: return
        runtimeJob?.cancel()
        runtimeJob = viewModelScope.launch {
            val slots = runCatching { api.slots(server, model) }
            _state.update {
                it.copy(
                    slotsJson = slots.getOrNull()?.let(::pretty),
                    slotsError = slots.exceptionOrNull()?.message,
                )
            }

            // `/metrics` is Prometheus text, not JSON.
            val metrics = runCatching { api.rawText(server, "/metrics", model) }
            _state.update {
                it.copy(
                    metricsText = metrics.getOrNull(),
                    metricsError = metrics.exceptionOrNull()?.message,
                )
            }
        }
    }

    private fun pretty(raw: String): String =
        runCatching {
            prettyJson.encodeToString(JsonElement.serializer(), prettyJson.parseToJsonElement(raw))
        }.getOrDefault(raw)
}
