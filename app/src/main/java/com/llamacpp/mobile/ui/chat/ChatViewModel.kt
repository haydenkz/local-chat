package com.llamacpp.mobile.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.Immutable
import com.llamacpp.mobile.data.remote.ChatStreamEvent
import com.llamacpp.mobile.data.remote.LlamaApi
import com.llamacpp.mobile.data.remote.dto.ChatCompletionRequestDto
import com.llamacpp.mobile.data.remote.dto.ChatMessageDto
import com.llamacpp.mobile.data.remote.dto.MessageDto
import com.llamacpp.mobile.data.remote.dto.TimingsDto
import com.llamacpp.mobile.data.remote.dto.UsageDto
import com.llamacpp.mobile.data.repo.ChatRepository
import com.llamacpp.mobile.data.repo.ServerRepository
import com.llamacpp.mobile.data.repo.SettingsRepository
import com.llamacpp.mobile.data.tools.ToolCallText
import com.llamacpp.mobile.data.tools.ToolRegistry
import com.llamacpp.mobile.domain.model.AttachedFile
import com.llamacpp.mobile.domain.model.ChatMessage
import com.llamacpp.mobile.domain.model.ChatRole
import com.llamacpp.mobile.domain.model.Conversation
import com.llamacpp.mobile.domain.model.LlamaModel
import com.llamacpp.mobile.domain.model.SamplerSettings
import com.llamacpp.mobile.domain.model.ServerConfig
import com.llamacpp.mobile.domain.model.ToolCall
import com.llamacpp.mobile.domain.model.composeMessageWithFiles
import com.llamacpp.mobile.domain.model.samplerSettingsFromParams
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

/**
 * Rapidly-updating live streaming buffers isolated into their own [StateFlow] so
 * token emissions only recompose the single active streaming bubble (never the
 * top bar, drawer, composer, or older messages).
 */
@Immutable
data class LiveStreamState(
    val conversationId: String? = null,
    val content: String = "",
    val reasoning: String = "",
    val thinkingMs: Long = 0L,
    val thinkingSince: Long? = null,
    val toolCalls: List<ToolCall> = emptyList(),
    val canSkipThinking: Boolean = false,
    val skippingThinking: Boolean = false,
)

/** Answer-vs-reasoning split for an in-flight streamed round. */
internal data class LiveRoundState(
    val content: String,
    val reasoning: String,
    /** True when visible answer text is streaming without an active tool-call signal. */
    val answerMode: Boolean,
)

/**
 * Keeps visible answer text independent of reasoning even after a tool-call
 * signal arrives, while stripping any tool-call markup from the answer.
 */
internal fun liveRoundState(
    rawContent: String,
    rawReasoning: String,
    toolSignal: Boolean,
): LiveRoundState {
    val visible = ToolCallText.strip(rawContent)
    return LiveRoundState(
        content = visible,
        reasoning = rawReasoning,
        answerMode = visible.isNotBlank() && !toolSignal,
    )
}

@Immutable
data class ContextTelemetry(
    val usedTokens: Long,
    val maxTokens: Long?,
    val promptTokens: Int?,
    val cachedTokens: Int?,
    val completionTokens: Int?,
    val tokensPerSecond: Double?,
) {
    val fillFraction: Float?
        get() = maxTokens?.takeIf { it > 0L }?.let { (usedTokens.toFloat() / it.toFloat()).coerceIn(0f, 1f) }

    val cacheHitPercent: Int?
        get() {
            val prompt = promptTokens?.takeIf { it > 0 } ?: return null
            val cached = cachedTokens?.takeIf { it > 0 } ?: return null
            return ((cached.toDouble() / prompt.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        }
}

@Immutable
data class ChatUiState(
    val servers: List<ServerConfig> = emptyList(),
    val server: ServerConfig? = null,
    val serverOnline: Boolean? = null,
    /** True when the active endpoint exposes llama.cpp extensions (`/health` ok or `/props`). */
    val isLlamaServer: Boolean = false,
    val models: List<LlamaModel> = emptyList(),
    val loadingModels: Boolean = false,
    val modelsError: String? = null,
    val pendingModelIds: Set<String> = emptySet(),
    val conversations: List<Conversation> = emptyList(),
    val searchQuery: String = "",
    val conversationsLoaded: Boolean = false,
    val selectedId: String? = null,
    val activeConversation: Conversation? = null,
    val selectedModelId: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val settings: SamplerSettings = SamplerSettings(),
    val settingsCustomized: Boolean = false,
    /** True when the server actually reported real per-model sampler defaults via `/props`. */
    val modelDefaultsLoaded: Boolean = false,
    val disabledTools: Set<String> = emptySet(),
    val isStreaming: Boolean = false,
    val streamingConversationId: String? = null,
    val error: String? = null,
    val tokensPerSecond: Double? = null,
    val statusMessage: String? = null,
) {
    val conversation: Conversation?
        get() = conversations.firstOrNull { it.id == selectedId }
            ?: activeConversation?.takeIf { it.id == selectedId }
    val activeModelId: String? get() = selectedModelId ?: conversation?.model
    val selectedModel: LlamaModel? get() = models.firstOrNull { it.id == activeModelId }

    val contextTelemetry: ContextTelemetry?
        get() {
            val last = messages.lastOrNull {
                it.role == ChatRole.Assistant && (it.promptTokenCount != null || it.tokenCount != null)
            } ?: return null
            val used = ((last.promptTokenCount ?: 0) + (last.tokenCount ?: 0)).toLong()
            if (used <= 0L) return null
            return ContextTelemetry(
                usedTokens = used,
                maxTokens = selectedModel?.meta?.nCtx?.takeIf { it > 0L },
                promptTokens = last.promptTokenCount,
                cachedTokens = last.cachedTokenCount,
                completionTokens = last.tokenCount,
                tokensPerSecond = last.tokensPerSecond,
            )
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val api: LlamaApi,
    private val chatRepository: ChatRepository,
    private val serverRepository: ServerRepository,
    private val settingsRepository: SettingsRepository,
    private val toolRegistry: ToolRegistry,
    private val appScope: CoroutineScope,
    private val onGenerationActive: (active: Boolean, status: String, onStop: (() -> Unit)?) -> Unit = { _, _, _ -> },
) : ViewModel() {

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private val _liveStream = MutableStateFlow(LiveStreamState())
    val liveStream: StateFlow<LiveStreamState> = _liveStream.asStateFlow()

    private var streamJob: Job? = null
    private var titleJob: Job? = null
    private var modelLoadJob: Job? = null
    private var settingsPersistJob: Job? = null
    private var pendingSettingsSave: Pair<String?, SamplerSettings>? = null

    private var activeServerId: String? = null
    private var completionId: String? = null
    private var streamingServer: ServerConfig? = null
    private var streamingModelId: String? = null

    init {
        viewModelScope.launch {
            serverRepository.servers
                .catch { emit(emptyList()) }
                .collect { list -> _state.update { it.copy(servers = list) } }
        }
        viewModelScope.launch {
            serverRepository.activeServer.distinctUntilChanged()
                .catch { emit(_state.value.server ?: ServerRepository.defaultServer()) }
                .collect { server ->
                    val switched = activeServerId != null && activeServerId != server.id
                    activeServerId = server.id
                    if (switched) {
                        stop()
                        modelLoadJob?.cancel()
                        val remembered = runCatching { settingsRepository.lastModel(server.id).first() }.getOrNull()
                        _state.update {
                            it.copy(
                                server = server,
                                serverOnline = null,
                                isLlamaServer = false,
                                models = emptyList(),
                                modelsError = null,
                                pendingModelIds = emptySet(),
                                searchQuery = "",
                                conversationsLoaded = false,
                                selectedId = null,
                                activeConversation = null,
                                selectedModelId = remembered,
                                messages = emptyList(),
                                statusMessage = null,
                                error = null,
                            )
                        }
                    } else {
                        val remembered = if (_state.value.selectedModelId == null) {
                            runCatching { settingsRepository.lastModel(server.id).first() }.getOrNull()
                        } else {
                            null
                        }
                        _state.update {
                            it.copy(
                                server = server,
                                selectedModelId = it.selectedModelId ?: remembered,
                            )
                        }
                    }
                    refreshModels()
                    refreshHealth()
                }
        }
        viewModelScope.launch {
            combine(
                serverRepository.activeServer.map { it.id }.distinctUntilChanged(),
                _state.map { it.searchQuery.trim() }.distinctUntilChanged(),
            ) { serverId, query -> serverId to query }
                .flatMapLatest { (serverId, query) ->
                    val flow = if (query.isBlank()) {
                        chatRepository.conversations(serverId)
                    } else {
                        chatRepository.searchConversations(serverId, query)
                    }
                    flow.catch { emit(emptyList()) }
                }
                .collect { list ->
                    _state.update { current ->
                        val matched = list.firstOrNull { it.id == current.selectedId }
                        current.copy(
                            conversations = list,
                            conversationsLoaded = true,
                            activeConversation = matched ?: current.activeConversation?.takeIf { it.id == current.selectedId },
                        )
                    }
                }
        }
        viewModelScope.launch {
            _state.map { it.selectedId }.distinctUntilChanged()
                .collectLatest { id ->
                    val conv = if (id == null) null else runCatching { chatRepository.conversation(id) }.getOrNull()
                    _state.update { current ->
                        if (current.selectedId == id) current.copy(activeConversation = conv) else current
                    }
                }
        }
        viewModelScope.launch {
            _state.map { it.selectedId }.distinctUntilChanged()
                .flatMapLatest { id ->
                    if (id == null) flowOf(emptyList()) else chatRepository.messages(id).catch { emit(emptyList()) }
                }
                .collect { messages -> _state.update { it.copy(messages = messages) } }
        }
        viewModelScope.launch {
            combine(
                _state.map { it.activeModelId }.distinctUntilChanged(),
                serverRepository.activeServer.distinctUntilChanged()
                    .catch { emit(_state.value.server ?: ServerRepository.defaultServer()) },
                // Re-fetch `/props` once a router-mode model finishes transitioning to loaded!
                _state.map { it.selectedModel?.isLoaded == true }.distinctUntilChanged(),
            ) { modelId, server, _ -> modelId to server }
                .collectLatest { (modelId, server) ->
                    loadModelSamplerSettings(modelId, server)
                }
        }
        viewModelScope.launch {
            settingsRepository.disabledTools
                .catch { emit(_state.value.disabledTools) }
                .collect { disabled -> _state.update { it.copy(disabledTools = disabled) } }
        }
    }

    override fun onCleared() {
        onGenerationActive(false, "", null)
        pendingSettingsSave?.let { (modelId, settings) ->
            pendingSettingsSave = null
            appScope.launch { runCatching { settingsRepository.saveSampler(modelId, settings) } }
        }
    }

    // ---- server & model management ----------------------------------------

    fun switchServer(serverId: String) {
        if (serverId == _state.value.server?.id) return
        viewModelScope.launch { serverRepository.setActive(serverId) }
    }

    private suspend fun loadModelSamplerSettings(modelId: String?, server: ServerConfig) {
        val saved = modelId?.let { id ->
            runCatching { settingsRepository.savedSampler(id).first() }.getOrNull()
        }
        val props = modelId?.let { id ->
            runCatching { api.props(server, id) }.getOrNull()
        }
        val reportedParams = props?.samplingDefaults?.takeIf { it.isNotEmpty() }
        if (saved != null) {
            _state.update {
                it.copy(
                    isLlamaServer = it.isLlamaServer || props != null,
                    settings = saved,
                    settingsCustomized = true,
                    modelDefaultsLoaded = reportedParams != null,
                )
            }
        } else {
            _state.update {
                it.copy(
                    isLlamaServer = it.isLlamaServer || props != null,
                    settings = reportedParams?.let(::samplerSettingsFromParams) ?: SamplerSettings(),
                    settingsCustomized = false,
                    modelDefaultsLoaded = reportedParams != null,
                )
            }
        }
    }

    fun setSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun refreshHealth() {
        val server = _state.value.server ?: return
        if (server.normalizedBaseUrl.isBlank()) {
            _state.update { it.copy(serverOnline = false) }
            return
        }
        viewModelScope.launch {
            val health = api.health(server)
            if (_state.value.server?.id == server.id) {
                _state.update {
                    it.copy(
                        serverOnline = health.ok,
                        isLlamaServer = it.isLlamaServer || health.isLlamaServer,
                    )
                }
            }
        }
    }

    fun refreshModels() {
        val server = _state.value.server ?: return
        viewModelScope.launch {
            _state.update { it.copy(loadingModels = true) }
            val result = fetchModels(server)
            if (_state.value.server?.id != server.id) return@launch
            result.onSuccess(::applyModels).onFailure { failure ->
                _state.update {
                    it.copy(
                        loadingModels = false,
                        modelsError = failure.message ?: "Could not load models",
                    )
                }
            }
        }
    }

    private suspend fun fetchModels(server: ServerConfig): Result<List<LlamaModel>> =
        runCatching { api.models(server) }

    private fun applyModels(list: List<LlamaModel>) {
        _state.update { current ->
            val hidden = current.server?.hiddenModels?.toSet().orEmpty()
            val visible = list.filterNot { it.id in hidden }
            val validSelection = current.selectedModelId?.takeIf { id -> list.any { it.id == id } }
            val fallback = validSelection
                ?: current.conversation?.model?.takeIf { id -> list.any { it.id == id } }
                ?: visible.firstOrNull { it.isLoaded }?.id
                ?: visible.firstOrNull()?.id
                ?: list.firstOrNull()?.id
            current.copy(
                models = list,
                loadingModels = false,
                modelsError = null,
                selectedModelId = validSelection ?: fallback,
            )
        }
    }

    fun loadModel(id: String) {
        val server = _state.value.server ?: return
        modelLoadJob?.cancel()
        modelLoadJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    pendingModelIds = setOf(id),
                    statusMessage = "Loading ${shortName(id)}…",
                )
            }
            val failure = runCatching { api.loadModel(server, id) }.exceptionOrNull()
            if (failure is CancellationException) throw failure
            if (failure != null) {
                showTransientStatus("Load failed: ${failure.message}")
                _state.update { it.copy(pendingModelIds = it.pendingModelIds - id) }
                return@launch
            }
            waitForModelState(server, id)
        }
    }

    private suspend fun waitForModelState(server: ServerConfig, id: String) {
        try {
            repeat(90) {
                fetchModels(server).getOrNull()?.let { list ->
                    if (_state.value.server?.id == server.id) applyModels(list)
                }
                if (_state.value.models.firstOrNull { it.id == id }?.isLoaded == true) return
                delay(1_000L)
            }
        } finally {
            withContext(NonCancellable) {
                _state.update { it.copy(pendingModelIds = it.pendingModelIds - id, statusMessage = null) }
            }
        }
    }

    private fun showTransientStatus(message: String) {
        viewModelScope.launch {
            _state.update { it.copy(statusMessage = message) }
            delay(4_000L)
            _state.update { current -> if (current.statusMessage == message) current.copy(statusMessage = null) else current }
        }
    }

    private fun shortName(id: String): String = id.substringAfterLast('/').take(28)

    // ---- conversations ----------------------------------------------------

    fun newConversation() {
        _state.update { it.copy(selectedId = null, error = null) }
    }

    fun selectConversation(id: String) {
        val model = _state.value.conversations.firstOrNull { it.id == id }?.model
        _state.update {
            it.copy(
                selectedId = id,
                selectedModelId = model ?: it.selectedModelId,
                error = null,
            )
        }
    }

    fun deleteConversation(id: String) {
        if (_state.value.streamingConversationId == id) stop()
        viewModelScope.launch {
            chatRepository.deleteConversation(id)
            if (_state.value.selectedId == id) _state.update { it.copy(selectedId = null) }
        }
    }

    fun renameConversation(id: String, title: String) {
        val cleaned = title.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch { chatRepository.renameConversation(id, cleaned) }
    }

    suspend fun exportMarkdown(conversationId: String): String? =
        chatRepository.exportMarkdown(conversationId)

    fun selectModel(modelId: String) {
        _state.update { it.copy(selectedModelId = modelId) }
        val server = _state.value.server
        if (server != null) {
            viewModelScope.launch { settingsRepository.setLastModel(server.id, modelId) }
        }
        val conversation = _state.value.conversation
        if (conversation != null) {
            viewModelScope.launch { chatRepository.setConversationModel(conversation.id, modelId) }
        }
        val model = _state.value.models.firstOrNull { it.id == modelId }
        if (model != null && model.needsLoad) {
            loadModel(modelId)
        } else {
            refreshModels()
        }
    }

    fun updateSettings(settings: SamplerSettings) {
        val prevSystemPrompt = _state.value.settings.systemPrompt
        val modelId = _state.value.activeModelId
        _state.update { it.copy(settings = settings, settingsCustomized = true) }
        pendingSettingsSave = modelId to settings

        if (settings.systemPrompt != prevSystemPrompt) {
            _state.value.conversation?.let { conversation ->
                viewModelScope.launch {
                    chatRepository.setConversationSystemPrompt(conversation.id, settings.systemPrompt)
                }
            }
        }

        settingsPersistJob?.cancel()
        settingsPersistJob = viewModelScope.launch {
            delay(SETTINGS_PERSIST_DEBOUNCE_MS)
            pendingSettingsSave = null
            settingsRepository.saveSampler(modelId, settings)
        }
    }

    fun resetSettings() {
        settingsPersistJob?.cancel()
        pendingSettingsSave = null
        viewModelScope.launch {
            val modelId = _state.value.activeModelId
            settingsRepository.clearSampler(modelId)
            val server = _state.value.server
            val reportedParams = if (modelId != null && server != null) {
                runCatching { api.props(server, modelId) }.getOrNull()?.samplingDefaults?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
            val reset = reportedParams?.let(::samplerSettingsFromParams) ?: SamplerSettings()
            _state.value.conversation?.let { conversation ->
                chatRepository.setConversationSystemPrompt(conversation.id, reset.systemPrompt)
            }
            _state.update {
                it.copy(
                    settings = reset,
                    settingsCustomized = false,
                    modelDefaultsLoaded = reportedParams != null,
                )
            }
        }
    }

    // ---- generation -------------------------------------------------------

    fun send(
        text: String,
        images: List<String> = emptyList(),
        files: List<AttachedFile> = emptyList(),
    ) {
        if (text.isBlank() && images.isEmpty() && files.isEmpty()) return
        val composed = composeMessageWithFiles(text, files)
        val titleSeed = text.trim().ifBlank { files.firstOrNull()?.name ?: "Image" }

        launchGeneration(_state.value.selectedId) {
            val model = _state.value.activeModelId ?: defaultModelId()
            if (model.isNullOrBlank()) {
                _state.update { it.copy(error = "Select a model before sending.") }
                return@launchGeneration null
            }
            var conversation = _state.value.conversation
            if (conversation == null) {
                val serverId = _state.value.server?.id ?: return@launchGeneration null
                conversation = chatRepository.createConversation(
                    serverId = serverId,
                    model = model,
                    systemPrompt = _state.value.settings.systemPrompt,
                )
                _state.update {
                    it.copy(
                        selectedId = conversation.id,
                        selectedModelId = it.selectedModelId ?: model,
                        streamingConversationId = conversation.id,
                    )
                }
            }
            chatRepository.insertMessage(
                ChatMessage(
                    conversationId = conversation.id,
                    role = ChatRole.User,
                    content = composed,
                    images = images,
                ),
            )
            chatRepository.autoTitleFromFirstMessage(conversation.id, titleSeed)
            conversation.id
        }
    }

    fun stop() {
        streamJob?.cancel()
    }

    fun skipThinking() {
        val id = completionId ?: return
        val server = streamingServer ?: return
        val model = streamingModelId
        if (_liveStream.value.skippingThinking) return
        _liveStream.update { it.copy(skippingThinking = true) }
        viewModelScope.launch {
            runCatching { api.endReasoning(server, model, id) }
            _liveStream.update { it.copy(skippingThinking = false) }
        }
    }

    fun regenerate() {
        launchGeneration(_state.value.selectedId) {
            val conversation = _state.value.conversation ?: return@launchGeneration null
            val messages = _state.value.messages
            val lastUserIdx = messages.indexOfLast { it.role == ChatRole.User }
            val firstAfterUser = messages.getOrNull(lastUserIdx + 1) ?: return@launchGeneration null
            chatRepository.deleteMessagesFrom(conversation.id, firstAfterUser.id)
            conversation.id
        }
    }

    fun editMessage(message: ChatMessage, newText: String) {
        launchGeneration(message.conversationId) {
            chatRepository.deleteMessagesFrom(message.conversationId, message.id)
            chatRepository.insertMessage(
                message.copy(id = 0L, content = newText, error = null, createdAt = System.currentTimeMillis()),
            )
            message.conversationId
        }
    }

    fun retry() {
        launchGeneration(_state.value.selectedId) {
            val conversation = _state.value.conversation ?: return@launchGeneration null
            val messages = _state.value.messages
            val lastUserIdx = messages.indexOfLast { it.role == ChatRole.User }
            if (lastUserIdx < 0) return@launchGeneration null
            val firstAfterUser = messages.getOrNull(lastUserIdx + 1)
            if (firstAfterUser != null) {
                chatRepository.deleteMessagesFrom(conversation.id, firstAfterUser.id)
            }
            conversation.id
        }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    // ---- internals --------------------------------------------------------

    private inline fun updateIfSelected(conversationId: String, block: (ChatUiState) -> ChatUiState) {
        _state.update { current -> if (current.selectedId == conversationId) block(current) else current }
    }

    private fun beginStreaming(conversationId: String?) {
        _state.update { it.copy(isStreaming = true, streamingConversationId = conversationId, error = null) }
    }

    private fun clearStreaming() {
        _liveStream.value = LiveStreamState()
        _state.update {
            it.copy(
                isStreaming = false,
                streamingConversationId = null,
            )
        }
    }

    private fun launchGeneration(conversationId: String?, prepare: suspend () -> String?) {
        if (_state.value.isStreaming) return
        titleJob?.cancel()
        beginStreaming(conversationId)
        streamJob = viewModelScope.launch {
            try {
                val resolvedId = prepare() ?: return@launch
                runCompletion(resolvedId)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                _state.update { it.copy(error = t.message) }
            } finally {
                clearStreaming()
            }
        }
    }

    private suspend fun runCompletion(conversationId: String) {
        val snapshot = _state.value
        val server = snapshot.server ?: return
        val conversation = chatRepository.conversation(conversationId) ?: return
        val model = snapshot.activeModelId ?: conversation.model ?: return
        val enabledToolNames = toolRegistry.all().map { it.name }.filterNot { it in snapshot.disabledTools }.toSet()
        var tools = toolRegistry.definitions(enabledToolNames).takeIf { it.isNotEmpty() }
        val systemPrompt = snapshot.settings.systemPrompt.ifBlank { conversation.systemPrompt }
        val sendSamplers = snapshot.settingsCustomized || snapshot.modelDefaultsLoaded

        _liveStream.value = LiveStreamState(conversationId = conversationId)
        _state.update {
            it.copy(
                isStreaming = true,
                streamingConversationId = conversationId,
            )
        }
        updateIfSelected(conversationId) { it.copy(error = null, tokensPerSecond = null) }
        completionId = null
        streamingServer = server
        streamingModelId = model
        onGenerationActive(true, "Generating with ${shortName(model)}…", ::stop)

        var thinkingCursor = System.currentTimeMillis()
        try {
            var iterations = 0
            var lastOutcome: StreamOutcome? = null
            var retriedWithoutTools = false

            while (iterations < MAX_TOOL_ITERATIONS) {
                iterations++
                val history = chatRepository.messages(conversationId).first()
                if (history.isEmpty()) break
                val request = chatRepository.buildRequest(
                    model = model,
                    systemPrompt = systemPrompt,
                    history = history,
                    settings = snapshot.settings,
                    tools = tools,
                    isLlamaServer = snapshot.isLlamaServer,
                    sendSamplerOverrides = sendSamplers,
                )
                val outcome = streamOnce(
                    server = server,
                    request = request,
                    model = model,
                    conversationId = conversationId,
                    thinkingSince = thinkingCursor,
                )

                // Graceful fallback: if the model/server rejects `tools`, retry once without tools.
                if (iterations == 1 &&
                    !retriedWithoutTools &&
                    tools != null &&
                    !outcome.answered &&
                    isToolsUnsupportedError(outcome.failure)
                ) {
                    retriedWithoutTools = true
                    tools = null
                    iterations = 0
                    thinkingCursor = System.currentTimeMillis()
                    updateIfSelected(conversationId) { it.copy(error = null) }
                    showTransientStatus("Model doesn't support tools — answered directly")
                    continue
                }

                lastOutcome = outcome
                thinkingCursor = outcome.endedAt
                if (outcome.failure != null || outcome.toolCalls.isEmpty()) break

                // Execute all tool calls requested in this pass IN PARALLEL, preserving order.
                val completed = java.util.concurrent.ConcurrentHashMap<String, String>()
                try {
                    val results = coroutineScope {
                        outcome.toolCalls.map { call ->
                            async {
                                val output = toolRegistry.execute(call)
                                completed[call.id] = output
                                call to output
                            }
                        }.awaitAll()
                    }
                    results.forEach { (call, output) ->
                        chatRepository.insertMessage(
                            ChatMessage(
                                conversationId = conversationId,
                                role = ChatRole.Tool,
                                content = output,
                                toolCallId = call.id,
                                toolName = call.name,
                            ),
                        )
                    }
                } catch (e: CancellationException) {
                    withContext(NonCancellable) {
                        outcome.toolCalls.forEach { call ->
                            chatRepository.insertMessage(
                                ChatMessage(
                                    conversationId = conversationId,
                                    role = ChatRole.Tool,
                                    content = completed[call.id] ?: "(cancelled)",
                                    toolCallId = call.id,
                                    toolName = call.name,
                                ),
                            )
                        }
                    }
                    throw e
                }
            }

            if (lastOutcome?.failure == null && lastOutcome?.toolCalls?.isNotEmpty() == true) {
                val history = chatRepository.messages(conversationId).first()
                if (history.isNotEmpty()) {
                    val request = chatRepository.buildRequest(
                        model = model,
                        systemPrompt = systemPrompt,
                        history = history,
                        settings = snapshot.settings,
                        tools = null,
                        isLlamaServer = snapshot.isLlamaServer,
                        sendSamplerOverrides = sendSamplers,
                    )
                    val outcome = streamOnce(
                        server = server,
                        request = request,
                        model = model,
                        conversationId = conversationId,
                        thinkingSince = thinkingCursor,
                        acceptTextToolCalls = false,
                    )
                    if (outcome.failure == null && !outcome.answered) {
                        updateIfSelected(conversationId) {
                            it.copy(error = "Stopped after $MAX_TOOL_ITERATIONS tool calls without a final answer.")
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            updateIfSelected(conversationId) { it.copy(error = t.message) }
        } finally {
            withContext(NonCancellable) {
                onGenerationActive(false, "", null)
                clearStreaming()
                completionId = null
                streamingServer = null
                streamingModelId = null
            }
        }

        titleJob = viewModelScope.launch {
            maybeGenerateTitle(conversationId, server, model, isLlamaServer = snapshot.isLlamaServer)
        }
    }

    private suspend fun maybeGenerateTitle(
        conversationId: String,
        server: ServerConfig,
        model: String,
        isLlamaServer: Boolean,
    ) {
        val messages = chatRepository.messages(conversationId).first()
        val answered = messages.count { it.role == ChatRole.Assistant && it.content.isNotBlank() }
        if (answered != 1) return

        val user = messages.firstOrNull { it.role == ChatRole.User }?.content?.take(600) ?: return
        val assistant = messages.firstOrNull { it.role == ChatRole.Assistant && it.content.isNotBlank() }
            ?.content?.take(600).orEmpty()

        val prompt = buildString {
            append("Write a short, specific title (3 to 6 words) for the conversation below. ")
            append("Reply with only the title — no quotes, no trailing punctuation.\n\n")
            append("User: ").append(user).append('\n')
            if (assistant.isNotBlank()) append("Assistant: ").append(assistant).append('\n')
        }

        val title = runCatching {
            api.chatCompletion(
                server,
                ChatCompletionRequestDto(
                    model = model,
                    messages = listOf(ChatMessageDto(ChatRole.User.wire, JsonPrimitive(prompt))),
                    stream = false,
                    temperature = 0.3f,
                    maxTokens = 64,
                    cachePrompt = if (isLlamaServer) false else null,
                    reasoningEffort = if (isLlamaServer) "none" else null,
                    chatTemplateKwargs = if (isLlamaServer) buildJsonObject { put("enable_thinking", false) } else null,
                ),
            )
        }.getOrNull()
            ?.choices?.firstOrNull()?.message
            ?.let(::utilityText)
            ?.let(::sanitizeTitle)

        if (!title.isNullOrBlank()) chatRepository.renameConversation(conversationId, title)
    }

    private fun sanitizeTitle(raw: String): String =
        raw.lineSequence().firstOrNull().orEmpty()
            .trim()
            .trim('"', '\'', '“', '”', '`', '*', '#', '.', ':', ' ')
            .take(60)
            .trim()

    private fun utilityText(message: MessageDto): String? {
        message.content?.takeIf { it.isNotBlank() }?.let { return it }
        return message.effectiveReasoning
            ?.lineSequence()
            ?.map { it.trim() }
            ?.lastOrNull { it.isNotBlank() }
    }

    private class ToolCallAccumulator {
        var id: String = ""
        var name: String = ""
        val arguments = StringBuilder()
    }

    private class StreamOutcome(
        val toolCalls: List<ToolCall>,
        val failure: String?,
        val answered: Boolean,
        val endedAt: Long,
    )

    private suspend fun streamOnce(
        server: ServerConfig,
        request: ChatCompletionRequestDto,
        model: String,
        conversationId: String,
        thinkingSince: Long,
        acceptTextToolCalls: Boolean = true,
    ): StreamOutcome {
        val startedAt = System.currentTimeMillis()
        val content = StringBuilder()
        val reasoning = StringBuilder()
        val toolAcc = linkedMapOf<Int, ToolCallAccumulator>()
        var timings: TimingsDto? = null
        var usage: UsageDto? = null
        var failure: String? = null
        var cancelled: CancellationException? = null
        var lastEmit = 0L
        var thinkingEndedAt: Long? = null
        val reasoningArmed = request.reasoningControl == true
        completionId = null
        _liveStream.update {
            it.copy(
                conversationId = conversationId,
                thinkingSince = thinkingSince,
                canSkipThinking = false,
                skippingThinking = false,
            )
        }

        fun endThinking(now: Long) {
            if (thinkingEndedAt != null) return
            thinkingEndedAt = now
            _liveStream.update {
                it.copy(
                    thinkingMs = it.thinkingMs + (now - thinkingSince),
                    thinkingSince = null,
                    canSkipThinking = false,
                )
            }
        }

        fun resumeThinking() {
            val ended = thinkingEndedAt ?: return
            thinkingEndedAt = null
            _liveStream.update {
                it.copy(
                    thinkingMs = it.thinkingMs - (ended - thinkingSince),
                    thinkingSince = thinkingSince,
                )
            }
        }

        fun pendingToolCalls(): List<ToolCall> =
            toolAcc.entries.filter { it.value.name.isNotBlank() }.map { (index, acc) ->
                ToolCall(id = acc.id.ifBlank { "pending-$index" }, name = acc.name, arguments = acc.arguments.toString())
            }

        fun flush(round: LiveRoundState) {
            val think = round.reasoning
            val tools = pendingToolCalls()
            val canSkip = reasoningArmed && completionId != null && !round.answerMode && think.isNotBlank() && tools.isEmpty()
            _liveStream.update {
                it.copy(
                    content = round.content,
                    reasoning = think,
                    toolCalls = tools,
                    canSkipThinking = canSkip,
                )
            }
        }

        try {
            api.streamChat(server, request).collect { event ->
                when (event) {
                    is ChatStreamEvent.Chunk -> {
                        event.chunk.id?.let { completionId = it }
                        event.chunk.choices.firstOrNull()?.delta?.let { delta ->
                            delta.content?.let { content.append(it) }
                            delta.effectiveReasoning?.let { reasoning.append(it) }
                            delta.toolCalls?.forEach { tc ->
                                val index = tc.index
                                    ?: toolAcc.entries.firstOrNull { tc.id != null && it.value.id == tc.id }?.key
                                    ?: toolAcc.size
                                val acc = toolAcc.getOrPut(index) { ToolCallAccumulator() }
                                if (!tc.id.isNullOrBlank()) acc.id = tc.id
                                tc.function?.name?.takeIf { it.isNotBlank() }?.let { acc.name = it }
                                tc.function?.arguments?.let { acc.arguments.append(it) }
                            }
                        }
                        event.chunk.timings?.let { timings = it }
                        event.chunk.usage?.let { usage = it }

                        val now = System.currentTimeMillis()
                        val interval = when {
                            content.length < 2_000 -> 60L
                            content.length < 8_000 -> 100L
                            else -> 160L
                        }
                        if (now - lastEmit >= interval) {
                            lastEmit = now
                            val raw = content.toString()
                            val toolSignal = toolAcc.isNotEmpty() || ToolCallText.hasMarkup(raw)
                            val round = liveRoundState(raw, reasoning.toString(), toolSignal)
                            if (toolSignal) resumeThinking() else if (round.answerMode) endThinking(now)
                            flush(round)
                        }
                    }

                    is ChatStreamEvent.Failed -> failure = event.message
                }
            }
        } catch (t: Throwable) {
            if (t is CancellationException) cancelled = t else failure = t.message
        }
        val endedAt = System.currentTimeMillis()
        val extracted = ToolCallText.extract(content.toString())
        val toolPass = cancelled == null && (toolAcc.isNotEmpty() || (acceptTextToolCalls && extracted.toolCalls.isNotEmpty()))
        if (toolPass) resumeThinking()
        endThinking(endedAt)

        val text = extracted.content
        val think = reasoning.toString()
        val toolCalls = if (cancelled != null) {
            emptyList()
        } else {
            toolAcc.values.mapNotNull { acc ->
                if (acc.name.isBlank()) {
                    null
                } else {
                    ToolCall(
                        id = acc.id.ifBlank { UUID.randomUUID().toString() },
                        name = acc.name,
                        arguments = acc.arguments.toString(),
                    )
                }
            }.ifEmpty { if (acceptTextToolCalls) extracted.toolCalls else emptyList() }
        }

        val predictedTokens = timings?.predictedN ?: usage?.completionTokens
        val durationMs = timings?.predictedMs ?: (endedAt - startedAt).toDouble().takeIf { predictedTokens != null && it > 0.0 }
        val speed = timings?.predictedPerSecond ?: if (predictedTokens != null && durationMs != null && durationMs > 0.0) {
            predictedTokens / (durationMs / 1_000.0)
        } else {
            null
        }
        val promptTokens = usage?.promptTokens
            ?: timings?.let { (it.promptN ?: 0) + (it.cacheN ?: 0) }?.takeIf { it > 0 }
        val cachedTokens = usage?.promptTokensDetails?.cachedTokens ?: timings?.cacheN

        val assistant = if (text.isNotBlank() || think.isNotBlank() || toolCalls.isNotEmpty()) {
            ChatMessage(
                conversationId = conversationId,
                role = ChatRole.Assistant,
                content = text,
                reasoning = think,
                model = model,
                tokenCount = predictedTokens,
                durationMs = durationMs,
                promptTokenCount = promptTokens,
                cachedTokenCount = cachedTokens,
                tokensPerSecond = speed,
                toolCalls = toolCalls,
                thinkingMs = (thinkingEndedAt ?: endedAt) - thinkingSince,
                error = failure,
            )
        } else {
            null
        }

        val rowId = assistant?.let { withContext(NonCancellable) { chatRepository.insertMessage(it) } }
        _state.update { current ->
            if (current.selectedId != conversationId) return@update current
            val messages = if (assistant != null && rowId != null && current.messages.none { it.id == rowId }) {
                current.messages + assistant.copy(id = rowId)
            } else {
                current.messages
            }
            current.copy(
                messages = messages,
                error = failure.takeIf { assistant == null },
                tokensPerSecond = speed,
            )
        }
        // Persist the assistant message into the visible turn before clearing the
        // live buffer so the streamed content hands over without a visible gap.
        _liveStream.update {
            it.copy(
                content = "",
                reasoning = "",
                toolCalls = emptyList(),
                canSkipThinking = false,
                skippingThinking = false,
                thinkingSince = if (toolPass) endedAt else null,
            )
        }
        cancelled?.let { throw it }
        return StreamOutcome(toolCalls, failure, answered = text.isNotBlank(), endedAt = endedAt)
    }

    private fun defaultModelId(): String? =
        _state.value.models.firstOrNull { it.isLoaded }?.id
            ?: _state.value.models.firstOrNull()?.id

    companion object {
        private const val MAX_TOOL_ITERATIONS = 12
        private const val SETTINGS_PERSIST_DEBOUNCE_MS = 400L

        internal fun isToolsUnsupportedError(error: String?): Boolean {
            val lower = error?.lowercase() ?: return false
            return lower.contains("does not support tools") ||
                lower.contains("do not support tools") ||
                lower.contains("tools is not supported") ||
                lower.contains("tools are not supported") ||
                lower.contains("not support function") ||
                lower.contains("cannot use tools") ||
                lower.contains("enable-auto-tool-choice") ||
                (lower.contains("tool") && lower.contains("jinja"))
        }
    }
}
