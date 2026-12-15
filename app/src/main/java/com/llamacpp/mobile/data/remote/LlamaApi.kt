package com.llamacpp.mobile.data.remote

import com.llamacpp.mobile.data.remote.dto.ChatCompletionChunkDto
import com.llamacpp.mobile.data.remote.dto.ChatCompletionRequestDto
import com.llamacpp.mobile.data.remote.dto.ControlRequestDto
import com.llamacpp.mobile.data.remote.dto.ControlResponseDto
import com.llamacpp.mobile.data.remote.dto.ErrorDto
import com.llamacpp.mobile.data.remote.dto.ErrorEnvelope
import com.llamacpp.mobile.data.remote.dto.HealthDto
import com.llamacpp.mobile.data.remote.dto.ModelListDto
import com.llamacpp.mobile.data.remote.dto.ModelNameRequestDto
import com.llamacpp.mobile.data.remote.dto.PropsDto
import com.llamacpp.mobile.data.remote.dto.toDomain
import com.llamacpp.mobile.domain.model.LlamaModel
import com.llamacpp.mobile.domain.model.ServerConfig
import com.llamacpp.mobile.domain.model.ServerHealth
import com.llamacpp.mobile.domain.model.ServerProps
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.io.IOException

class ApiException(val statusCode: Int, override val message: String) : Exception(message)

/** Parsed events emitted while streaming a chat completion. */
sealed interface ChatStreamEvent {
    data class Chunk(val chunk: ChatCompletionChunkDto) : ChatStreamEvent
    data class Failed(val message: String) : ChatStreamEvent
}

class LlamaApi(
    private val plainClient: OkHttpClient,
    private val streamClient: OkHttpClient,
    private val json: Json,
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    // ---- helpers ----------------------------------------------------------

    /** Builds a URL under the server root, stripping a trailing `/v1` if the user included one. */
    internal fun rootEndpoint(server: ServerConfig, path: String): HttpUrl {
        val base = server.normalizedBaseUrl
        val root = if (base.endsWith("/v1", ignoreCase = true)) base.dropLast(3) else base
        return (root + path).toHttpUrl()
    }

    /**
     * Builds an OpenAI `/v1/...` endpoint, avoiding double `/v1/v1` when the user
     * enters a base URL that already ends in `/v1` (e.g. `https://api.openai.com/v1`
     * or `http://host:11434/v1`).
     */
    internal fun v1Endpoint(server: ServerConfig, path: String): HttpUrl {
        val base = server.normalizedBaseUrl
        val prefix = if (base.endsWith("/v1", ignoreCase = true)) base else "$base/v1"
        return (prefix + path).toHttpUrl()
    }

    private fun Request.Builder.auth(apiKey: String?): Request.Builder = apply {
        if (!apiKey.isNullOrBlank()) header("Authorization", "Bearer ${apiKey.trim()}")
    }

    private inline fun <reified T> bodyJson(value: T): okhttp3.RequestBody =
        json.encodeToString(value).toRequestBody(jsonMedia)

    /** Enqueues the call so coroutine cancellation cancels the request instead of blocking an IO thread. */
    private suspend fun executeRaw(
        request: Request,
        client: OkHttpClient = plainClient,
    ): Pair<Int, String> = suspendCancellableCoroutine { cont ->
        val call = client.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(
            object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: IOException) {
                    if (cont.isActive) cont.resumeWith(Result.failure(e))
                }

                override fun onResponse(call: okhttp3.Call, response: Response) {
                    val result = runCatching { response.use { it.code to it.body.string() } }
                    if (cont.isActive) cont.resumeWith(result)
                }
            },
        )
    }

    private suspend fun executeText(request: Request): String {
        val (code, text) = executeRaw(request)
        if (code !in 200..299) throw ApiException(code, errorMessage(code, text))
        return text
    }

    private suspend inline fun <reified T> executeJson(request: Request): T {
        val text = executeText(request)
        return json.decodeFromString(text)
    }

    private fun errorMessage(code: Int, body: String): String {
        val errorEl = runCatching { json.decodeFromString<ErrorEnvelope>(body).error }.getOrNull()
        val msg = when (errorEl) {
            is JsonPrimitive -> errorEl.contentOrNull
            is JsonObject -> runCatching {
                json.decodeFromJsonElement(ErrorDto.serializer(), errorEl).message
            }.getOrNull()
            else -> null
        }
        return msg?.takeIf { it.isNotBlank() } ?: "HTTP $code"
    }

    // ---- endpoints --------------------------------------------------------

    /**
     * Checks server reachability. Tries llama.cpp's `/health` first; for generic
     * OpenAI-compatible servers (Ollama, LM Studio, vLLM, OpenRouter, OpenAI, …)
     * that don't expose `/health`, falls back to `GET /v1/models`.
     */
    suspend fun health(server: ServerConfig, model: String? = null): ServerHealth {
        return try {
            val healthBuilder = rootEndpoint(server, "/health").newBuilder()
            if (!model.isNullOrBlank()) healthBuilder.addQueryParameter("model", model)
            val healthReq = Request.Builder().url(healthBuilder.build()).get().auth(server.apiKey).build()
            val (code, text) = executeRaw(healthReq)
            val status = runCatching { json.decodeFromString<HealthDto>(text) }.getOrNull()?.status
            if (code in 200..299 && status.equals("ok", ignoreCase = true)) {
                return ServerHealth(ok = true, status = "ok", isLlamaServer = true)
            }
            // Fallback for standard OpenAI-compatible endpoints (or gateways that block `/health`).
            val modelsReq = Request.Builder().url(v1Endpoint(server, "/models")).get().auth(server.apiKey).build()
            val (mCode, mText) = executeRaw(modelsReq)
            if (mCode in 200..299 && runCatching { json.decodeFromString<ModelListDto>(mText) }.isSuccess) {
                ServerHealth(ok = true, status = "ok", isLlamaServer = false)
            } else if (mCode == 401 || mCode == 403) {
                ServerHealth(ok = false, status = "unauthorized", message = errorMessage(mCode, mText))
            } else {
                ServerHealth(ok = false, status = status ?: "error", message = errorMessage(mCode, mText))
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            ServerHealth(ok = false, status = "unreachable", message = t.message)
        }
    }

    suspend fun props(server: ServerConfig, model: String? = null): ServerProps {
        val builder = rootEndpoint(server, "/props").newBuilder()
        if (!model.isNullOrBlank()) builder.addQueryParameter("model", model)
        val request = Request.Builder().url(builder.build()).get().auth(server.apiKey).build()
        val dto: PropsDto = executeJson(request)
        return dto.toDomain()
    }

    suspend fun models(server: ServerConfig): List<LlamaModel> {
        val request = Request.Builder().url(v1Endpoint(server, "/models")).get().auth(server.apiKey).build()
        val dto: ModelListDto = executeJson(request)
        return dto.data.map { it.toDomain() }
    }

    fun streamChat(server: ServerConfig, request: ChatCompletionRequestDto): Flow<ChatStreamEvent> =
        callbackFlow {
            val url = runCatching { v1Endpoint(server, "/chat/completions") }.getOrElse { error ->
                trySend(ChatStreamEvent.Failed(error.message ?: "Invalid server URL"))
                close()
                return@callbackFlow
            }
            val httpRequest = Request.Builder()
                .url(url)
                .header("Accept", "text/event-stream")
                .post(bodyJson(request))
                .auth(server.apiKey)
                .build()

            val listener = object : EventSourceListener() {
                override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                    if (data == "[DONE]") {
                        close()
                        return
                    }
                    val chunk = runCatching {
                        json.decodeFromString<ChatCompletionChunkDto>(data)
                    }.getOrNull()
                    val streamError = chunk?.error?.message?.takeIf { it.isNotBlank() }
                    if (streamError != null) {
                        trySend(ChatStreamEvent.Failed(streamError))
                        close()
                        return
                    }
                    if (chunk != null) trySend(ChatStreamEvent.Chunk(chunk))
                }

                override fun onClosed(eventSource: EventSource) {
                    close()
                }

                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    val message = if (response != null) {
                        response.use { res ->
                            val text = runCatching { res.body.string() }.getOrDefault("")
                            runCatching { errorMessage(res.code, text) }.getOrDefault("HTTP ${res.code}")
                        }
                    } else {
                        t?.message ?: "Connection failed"
                    }
                    trySend(ChatStreamEvent.Failed(message))
                    close()
                }
            }

            val source = EventSources.createFactory(streamClient).newEventSource(httpRequest, listener)
            awaitClose { source.cancel() }
        }.buffer(Channel.UNLIMITED)

    /** Non-streaming chat completion (used e.g. for generating conversation titles). */
    suspend fun chatCompletion(
        server: ServerConfig,
        request: ChatCompletionRequestDto,
    ): ChatCompletionChunkDto {
        val httpRequest = Request.Builder()
            .url(v1Endpoint(server, "/chat/completions"))
            .post(bodyJson(request))
            .auth(server.apiKey)
            .build()
        return executeJson(httpRequest)
    }

    /**
     * Asks llama-server to end the active reasoning block early so the model
     * proceeds straight to its answer. Requires `reasoning_control = true` on
     * the original completion request.
     */
    suspend fun endReasoning(server: ServerConfig, model: String?, completionId: String): Boolean {
        val request = Request.Builder()
            .url(v1Endpoint(server, "/chat/completions/control"))
            .post(bodyJson(ControlRequestDto(id = completionId, action = "reasoning_end", model = model)))
            .auth(server.apiKey)
            .build()
        return try {
            executeJson<ControlResponseDto>(request).success
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun loadModel(server: ServerConfig, model: String): String {
        val request = Request.Builder()
            .url(rootEndpoint(server, "/models/load"))
            .post(bodyJson(ModelNameRequestDto(model)))
            .auth(server.apiKey)
            .build()
        return executeText(request)
    }

    suspend fun slots(server: ServerConfig, model: String): String {
        val url = rootEndpoint(server, "/slots").newBuilder().addQueryParameter("model", model).build()
        val request = Request.Builder().url(url).get().auth(server.apiKey).build()
        return executeText(request)
    }

    /** GET a path and return the body as-is (e.g. `/metrics` is Prometheus text). */
    suspend fun rawText(server: ServerConfig, path: String, model: String? = null): String {
        val builder = rootEndpoint(server, path).newBuilder()
        if (!model.isNullOrBlank()) builder.addQueryParameter("model", model)
        val request = Request.Builder().url(builder.build()).get().auth(server.apiKey).build()
        return executeText(request)
    }
}

// ---- DTO -> domain mappers -------------------------------------------------

private fun PropsDto.toDomain(): ServerProps {
    val numeric = defaultGenerationSettings?.params
        ?.mapNotNull { (key, value) -> (value as? JsonPrimitive)?.doubleOrNull?.let { key to it } }
        ?.toMap()
        .orEmpty()
    return ServerProps(
        role = role,
        modelAlias = modelAlias,
        modelPath = modelPath,
        buildInfo = buildInfo,
        maxInstances = maxInstances,
        modelsAutoload = modelsAutoload,
        corsProxyEnabled = corsProxyEnabled,
        chatTemplate = chatTemplate,
        samplingDefaults = numeric,
    )
}
