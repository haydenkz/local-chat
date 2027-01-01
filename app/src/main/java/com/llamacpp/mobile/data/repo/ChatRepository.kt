package com.llamacpp.mobile.data.repo

import com.llamacpp.mobile.data.local.ChatDao
import com.llamacpp.mobile.data.local.toDomain
import com.llamacpp.mobile.data.local.toEntity
import com.llamacpp.mobile.data.remote.dto.ChatCompletionRequestDto
import com.llamacpp.mobile.data.remote.dto.ChatMessageDto
import com.llamacpp.mobile.data.remote.dto.JsonSchemaWrapperDto
import com.llamacpp.mobile.data.remote.dto.ResponseFormatDto
import com.llamacpp.mobile.data.remote.dto.StreamOptionsDto
import com.llamacpp.mobile.data.remote.dto.ToolCallDto
import com.llamacpp.mobile.data.remote.dto.ToolDto
import com.llamacpp.mobile.data.remote.dto.ToolFunctionCallDto
import com.llamacpp.mobile.domain.model.ChatMessage
import com.llamacpp.mobile.domain.model.ChatRole
import com.llamacpp.mobile.domain.model.Conversation
import com.llamacpp.mobile.domain.model.SamplerSettings
import com.llamacpp.mobile.domain.model.ToolCall
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

private val dateMessageFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH)

internal fun formatDateMessage(now: ZonedDateTime): String =
    "Today is ${now.format(dateMessageFormat)}."

internal fun shouldInsertDateMessage(lastDateMessageAt: Instant?, now: ZonedDateTime): Boolean =
    lastDateMessageAt == null ||
        now.toLocalDate().isAfter(lastDateMessageAt.atZone(now.zone).toLocalDate())

class ChatRepository(
    private val dao: ChatDao,
    private val json: Json,
    private val transactionRunner: suspend (suspend () -> Long) -> Long = { block -> block() },
    private val nowProvider: () -> ZonedDateTime = { ZonedDateTime.now() },
) {
    fun conversations(serverId: String): Flow<List<Conversation>> =
        dao.conversations(serverId).map { list -> list.map { it.toDomain() } }

    fun searchConversations(serverId: String, query: String): Flow<List<Conversation>> =
        dao.searchConversations(serverId, query).map { list -> list.map { it.toDomain() } }

    fun messages(conversationId: String): Flow<List<ChatMessage>> =
        dao.messages(conversationId).map { list -> list.map { it.toDomain(json) } }

    /** Formats a conversation and its messages as clean Markdown for sharing/exporting. */
    suspend fun exportMarkdown(conversationId: String): String? {
        val conv = conversation(conversationId) ?: return null
        val rows = dao.messages(conversationId).map { it.map { m -> m.toDomain(json) } }.first()
        return buildString {
            append("# ").append(conv.title).append("\n\n")
            conv.model?.let { append("_Model: ").append(it).append("_\n\n") }
            rows.forEach { msg ->
                when (msg.role) {
                    ChatRole.User -> {
                        append("## You\n\n").append(msg.content.trim()).append("\n\n")
                    }
                    ChatRole.Assistant -> {
                        if (msg.content.isNotBlank()) {
                            append("## Assistant\n\n").append(msg.content.trim()).append("\n\n")
                        }
                    }
                    ChatRole.Harness -> {
                        if (msg.content.isNotBlank()) {
                            append("_").append(msg.content.trim()).append("_\n\n")
                        }
                    }
                    else -> Unit
                }
            }
        }.trim()
    }

    suspend fun createConversation(
        serverId: String,
        model: String?,
        systemPrompt: String,
    ): Conversation {
        val now = System.currentTimeMillis()
        val conversation = Conversation(
            id = UUID.randomUUID().toString(),
            serverId = serverId,
            title = DEFAULT_TITLE,
            model = model,
            systemPrompt = systemPrompt,
            createdAt = now,
            updatedAt = now,
        )
        dao.upsertConversation(conversation.toEntity())
        return conversation
    }

    suspend fun renameConversation(id: String, title: String) =
        dao.renameConversation(id, title, System.currentTimeMillis())

    suspend fun conversation(id: String): Conversation? = dao.getConversation(id)?.toDomain()

    suspend fun deleteConversation(id: String) = dao.deleteConversationCascade(id)

    suspend fun setConversationModel(id: String, model: String?) =
        dao.setModel(id, model, System.currentTimeMillis())

    suspend fun setConversationSystemPrompt(id: String, prompt: String) =
        dao.setSystemPrompt(id, prompt, System.currentTimeMillis())

    suspend fun insertMessage(message: ChatMessage): Long =
        dao.insertMessageAndTouch(message.toEntity(json), System.currentTimeMillis())

    /**
     * Inserts a user message, first appending a persisted harness date message when
     * this is the conversation's first user message or the local calendar day has
     * advanced since the previous date message. The text is fixed once written.
     */
    suspend fun insertUserMessage(message: ChatMessage): Long {
        require(message.role == ChatRole.User) { "insertUserMessage expects a user message" }
        val now = nowProvider()
        val nowMillis = now.toInstant().toEpochMilli()
        return transactionRunner {
            val lastDateMessageAt = dao
                .lastMessageCreatedAt(message.conversationId, ChatRole.Harness.wire)
                ?.let(Instant::ofEpochMilli)
            val dateMessageEntity = if (shouldInsertDateMessage(lastDateMessageAt, now)) {
                ChatMessage(
                    conversationId = message.conversationId,
                    role = ChatRole.Harness,
                    content = formatDateMessage(now),
                    createdAt = nowMillis,
                ).toEntity(json)
            } else {
                null
            }
            val userEntity = message.copy(createdAt = nowMillis).toEntity(json)
            dao.insertUserMessageWithDateMessage(dateMessageEntity, userEntity, nowMillis)
        }
    }

    suspend fun updateMessage(message: ChatMessage) = dao.updateMessage(message.toEntity(json))

    suspend fun deleteMessage(id: Long) = dao.deleteMessage(id)

    suspend fun deleteMessagesFrom(conversationId: String, fromId: Long) =
        dao.deleteMessagesFrom(conversationId, fromId)

    suspend fun autoTitleFromFirstMessage(conversationId: String, text: String) {
        val conversation = dao.getConversation(conversationId) ?: return
        if (conversation.title != DEFAULT_TITLE) return
        val title = text.trim().lineSequence().firstOrNull()?.take(48)?.trim().orEmpty()
        if (title.isNotBlank()) dao.renameConversation(conversationId, title, System.currentTimeMillis())
    }

    fun buildRequest(
        model: String?,
        systemPrompt: String,
        history: List<ChatMessage>,
        settings: SamplerSettings,
        tools: List<ToolDto>? = null,
        isLlamaServer: Boolean = true,
        sendSamplerOverrides: Boolean = true,
    ): ChatCompletionRequestDto = buildChatCompletionRequest(
        model = model,
        systemPrompt = systemPrompt,
        history = history,
        settings = settings,
        json = json,
        tools = tools,
        isLlamaServer = isLlamaServer,
        sendSamplerOverrides = sendSamplerOverrides,
    )

    companion object {
        const val DEFAULT_TITLE = "Untitled conversation"
    }
}

internal fun buildChatCompletionRequest(
    model: String?,
    systemPrompt: String,
    history: List<ChatMessage>,
    settings: SamplerSettings,
    json: Json,
    tools: List<ToolDto>? = null,
    isLlamaServer: Boolean = true,
    sendSamplerOverrides: Boolean = true,
): ChatCompletionRequestDto {
    val activeTools = tools?.takeIf { it.isNotEmpty() }
    val system = buildSystemPrompt(systemPrompt, toolsEnabled = activeTools != null)
    val messages = buildRequestMessages(history, system)

    val disableReasoning = !settings.reasoning || settings.reasoningEffort.equals("none", ignoreCase = true)
    val reasoningEffort = when {
        disableReasoning -> if (isLlamaServer) "none" else null
        settings.reasoningEffort.isNotBlank() -> settings.reasoningEffort
        else -> null
    }
    val chatTemplateKwargs = if (isLlamaServer && disableReasoning) {
        buildJsonObject { put("enable_thinking", false) }
    } else {
        null
    }
    val responseFormat = parseResponseFormat(settings.jsonSchema, json)

    // When the user hasn't customized sampler sliders, omit overrides so every server
    // (llama.cpp, Ollama, LM Studio, OpenRouter, OpenAI) uses its authentic model defaults.
    val sendSamplers = sendSamplerOverrides

    return ChatCompletionRequestDto(
        model = model,
        messages = messages,
        stream = true,
        streamOptions = StreamOptionsDto(includeUsage = true),
        temperature = if (sendSamplers) settings.temperature else null,
        topP = if (sendSamplers) settings.topP else null,
        presencePenalty = if (sendSamplers) settings.presencePenalty.takeIf { it != 0f } else null,
        frequencyPenalty = if (sendSamplers) settings.frequencyPenalty.takeIf { it != 0f } else null,
        maxTokens = if (sendSamplers) settings.maxTokens.takeIf { it > 0 } else null,
        seed = if (sendSamplers) settings.seed.takeIf { it >= 0 } else null,
        stop = settings.stop.takeIf { it.isNotEmpty() },
        reasoningEffort = reasoningEffort,
        responseFormat = responseFormat,
        tools = activeTools,
        toolChoice = if (activeTools != null) "auto" else null,
        // llama.cpp extensions — omitted for generic OpenAI-compatible servers so strict endpoints don't 400.
        topK = if (isLlamaServer && sendSamplers) settings.topK else null,
        minP = if (isLlamaServer && sendSamplers) settings.minP else null,
        repeatLastN = if (isLlamaServer && sendSamplers && settings.repeatPenalty != 1f) settings.repeatLastN else null,
        repeatPenalty = if (isLlamaServer && sendSamplers && settings.repeatPenalty != 1f) settings.repeatPenalty else null,
        dynatempRange = if (isLlamaServer && sendSamplers && settings.dynatempRange > 0f) settings.dynatempRange else null,
        dynatempExponent = if (isLlamaServer && sendSamplers && settings.dynatempRange > 0f) settings.dynatempExponent else null,
        xtcProbability = if (isLlamaServer && sendSamplers && settings.xtcProbability > 0f) settings.xtcProbability else null,
        xtcThreshold = if (isLlamaServer && sendSamplers && settings.xtcProbability > 0f) settings.xtcThreshold else null,
        typicalP = if (isLlamaServer && sendSamplers && settings.typicalP < 1f) settings.typicalP else null,
        dryMultiplier = if (isLlamaServer && sendSamplers && settings.dryMultiplier > 0f) settings.dryMultiplier else null,
        dryBase = if (isLlamaServer && sendSamplers && settings.dryMultiplier > 0f) settings.dryBase else null,
        dryAllowedLength = if (isLlamaServer && sendSamplers && settings.dryMultiplier > 0f) settings.dryAllowedLength else null,
        mirostat = if (isLlamaServer && sendSamplers && settings.mirostat != 0) settings.mirostat else null,
        mirostatTau = if (isLlamaServer && sendSamplers && settings.mirostat != 0) settings.mirostatTau else null,
        mirostatEta = if (isLlamaServer && sendSamplers && settings.mirostat != 0) settings.mirostatEta else null,
        reasoningControl = if (isLlamaServer && !disableReasoning) true else null,
        chatTemplateKwargs = chatTemplateKwargs,
        cachePrompt = if (isLlamaServer) settings.cachePrompt else null,
        nKeep = if (isLlamaServer && sendSamplers) settings.nKeep.takeIf { it > 0 } else null,
    )
}

internal fun parseResponseFormat(rawSchema: String, json: Json): ResponseFormatDto? {
    val trimmed = rawSchema.trim()
    if (trimmed.isEmpty()) return null
    val parsed = runCatching { json.parseToJsonElement(trimmed) }.getOrNull() as? JsonObject ?: return null
    return ResponseFormatDto(
        type = "json_schema",
        jsonSchema = JsonSchemaWrapperDto(name = "response", strict = false, schema = parsed),
    )
}

/**
 * Maps stored history to wire messages.
 *
 * - Blank assistant rows without tool calls (e.g. a failed turn) are dropped:
 *   some chat templates reject empty assistant content.
 * - Unanswered tool calls followed by a later non-tool message (e.g. when a turn
 *   was stopped mid-tool) are stripped so llama-server's chat template does not
 *   reject the conversation with HTTP 400.
 */
internal fun buildRequestMessages(history: List<ChatMessage>, system: String): List<ChatMessageDto> = buildList {
    if (system.isNotBlank()) {
        add(ChatMessageDto(ChatRole.System.wire, JsonPrimitive(system)))
    }
    val nonSystem = history.filter { it.role != ChatRole.System }
    nonSystem.forEachIndexed { index, message ->
        when (message.role) {
            ChatRole.Tool -> add(
                ChatMessageDto(
                    role = ChatRole.Tool.wire,
                    content = JsonPrimitive(message.content),
                    toolCallId = message.toolCallId,
                    name = message.toolName,
                ),
            )

            ChatRole.Assistant -> {
                val toolCalls = sanitizeToolCalls(nonSystem, index, message.toolCalls)
                if (message.content.isBlank() && toolCalls.isEmpty()) return@forEachIndexed
                val content = when {
                    message.images.isNotEmpty() -> contentFor(message)
                    message.content.isBlank() && toolCalls.isNotEmpty() -> null
                    else -> JsonPrimitive(message.content)
                }
                // Keep historical assistant rendering independent of turn position so the
                // cached prompt prefix never changes when a turn ends. Templates that render
                // reasoning_content (DeepSeek, Qwen 3/3.5+, GLM, llama.cpp) need it on every
                // stored assistant message. Trade-off: always resending reasoning grows the
                // prompt for every stored turn, which is accepted to keep the prefix stable.
                add(
                    ChatMessageDto(
                        role = message.role.wire,
                        content = content,
                        reasoningContent = message.reasoning.takeIf { it.isNotBlank() },
                        toolCalls = toolCalls.takeIf { it.isNotEmpty() }?.map { it.toDto() },
                    ),
                )
            }

            ChatRole.User -> add(
                ChatMessageDto(
                    role = message.role.wire,
                    content = if (message.images.isNotEmpty()) contentFor(message) else JsonPrimitive(message.content),
                ),
            )

            ChatRole.Harness -> add(
                ChatMessageDto(
                    role = ChatRole.System.wire,
                    content = JsonPrimitive(message.content),
                ),
            )

            ChatRole.System -> Unit
        }
    }
}

/**
 * Keeps tool calls when they are still pending at the end of history OR answered
 * by following `tool` messages before the next non-tool turn; drops orphaned calls
 * that were interrupted before another turn began.
 */
private fun sanitizeToolCalls(
    messages: List<ChatMessage>,
    assistantIndex: Int,
    toolCalls: List<ToolCall>,
): List<ToolCall> {
    if (toolCalls.isEmpty()) return emptyList()
    val answeredIds = HashSet<String>()
    var sawLaterTurn = false
    for (i in (assistantIndex + 1) until messages.size) {
        val next = messages[i]
        if (next.role == ChatRole.Tool) {
            next.toolCallId?.let(answeredIds::add)
        } else {
            sawLaterTurn = true
            break
        }
    }
    if (!sawLaterTurn) return toolCalls
    return toolCalls.filter { it.id in answeredIds }
}

private fun ToolCall.toDto(): ToolCallDto = ToolCallDto(
    id = id,
    type = "function",
    function = ToolFunctionCallDto(name = name, arguments = normalizeToolArguments(arguments)),
)

private val argsJson = Json { ignoreUnknownKeys = true; isLenient = true }

/** Strict OpenAI/vLLM servers reject empty or non-JSON `tool_calls[].function.arguments`. */
internal fun normalizeToolArguments(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "{}"
    val parsed = runCatching { argsJson.parseToJsonElement(trimmed) }.getOrNull()
    return if (parsed is JsonObject) trimmed else "{}"
}

private fun contentFor(message: ChatMessage) =
    if (message.images.isEmpty()) {
        JsonPrimitive(message.content)
    } else {
        buildJsonArray {
            if (message.content.isNotBlank()) {
                add(
                    buildJsonObject {
                        put("type", "text")
                        put("text", message.content)
                    },
                )
            }
            message.images.forEach { uri ->
                add(
                    buildJsonObject {
                        put("type", "image_url")
                        putJsonObject("image_url") { put("url", uri) }
                    },
                )
            }
        }
    }

/**
 * When tools are enabled, prepend static tool-use guidance. This sits at the very
 * start of every request, so it must never contain wall-clock values: mutable
 * prefixes invalidate the server's prompt cache. Current date context belongs in
 * the append-only conversation history (harness date messages) instead.
 */
internal fun buildSystemPrompt(systemPrompt: String, toolsEnabled: Boolean): String = buildString {
    if (toolsEnabled) {
        append("When a tool is needed, call it directly and keep going; do not narrate between tool calls. ")
            .append("Only write your final answer once you have everything you need.\n\n")
    }
    append(systemPrompt)
}.trim()
