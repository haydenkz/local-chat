package com.llamacpp.mobile

import com.llamacpp.mobile.data.remote.dto.ChatCompletionRequestDto
import com.llamacpp.mobile.data.remote.dto.ChatMessageDto
import com.llamacpp.mobile.data.remote.dto.ToolDefinitionDto
import com.llamacpp.mobile.data.remote.dto.ToolDto
import com.llamacpp.mobile.data.repo.buildChatCompletionRequest
import com.llamacpp.mobile.domain.model.ChatMessage
import com.llamacpp.mobile.domain.model.ChatRole
import com.llamacpp.mobile.domain.model.SamplerSettings
import com.llamacpp.mobile.domain.model.jsonSchemaError
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the request serialization contract with both llama-server and generic
 * OpenAI-compatible endpoints.
 */
class ChatRequestSerializationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        encodeDefaults = true
    }

    private val history = listOf(ChatMessage(role = ChatRole.User, content = "hi"))

    @Test
    fun streamIsAlwaysSerialized() {
        val request = ChatCompletionRequestDto(
            model = "test-model",
            messages = listOf(ChatMessageDto("user", JsonPrimitive("hi"))),
            stream = true,
        )
        val encoded = json.encodeToString(ChatCompletionRequestDto.serializer(), request)
        assertTrue("stream must be present: $encoded", encoded.contains("\"stream\":true"))
    }

    @Test
    fun nullOptionalFieldsAreOmitted() {
        val request = ChatCompletionRequestDto(
            messages = listOf(ChatMessageDto("user", JsonPrimitive("hi"))),
        )
        val encoded = json.encodeToString(ChatCompletionRequestDto.serializer(), request)
        assertFalse("model must be omitted when null: $encoded", encoded.contains("\"model\""))
    }

    @Test
    fun llamaServerRequestIncludesReasoningControlAndSamplers() {
        val req = buildChatCompletionRequest(
            model = "qwen3",
            systemPrompt = "",
            history = history,
            settings = SamplerSettings(temperature = 0.6f, topK = 40, minP = 0.05f, reasoning = true),
            json = json,
            isLlamaServer = true,
        )
        val encoded = json.encodeToString(ChatCompletionRequestDto.serializer(), req)
        assertTrue(encoded.contains("\"reasoning_control\":true"))
        assertTrue(encoded.contains("\"top_k\":40"))
        assertTrue(encoded.contains("\"min_p\":0.05"))
        assertTrue(encoded.contains("\"cache_prompt\":true"))
        assertFalse("negative seed must be omitted: $encoded", encoded.contains("\"seed\""))
    }

    @Test
    fun disablingReasoningEmitsEffortNoneAndTemplateKwargOnLlamaServer() {
        val req = buildChatCompletionRequest(
            model = "qwen3",
            systemPrompt = "",
            history = history,
            settings = SamplerSettings(reasoning = false),
            json = json,
            isLlamaServer = true,
        )
        val encoded = json.encodeToString(ChatCompletionRequestDto.serializer(), req)
        assertTrue(encoded.contains("\"reasoning_effort\":\"none\""))
        assertTrue(encoded.contains("\"enable_thinking\":false"))
        assertFalse(encoded.contains("\"reasoning_control\""))
    }

    @Test
    fun genericOpenAiRequestOmitsLlamaExtensions() {
        val req = buildChatCompletionRequest(
            model = "gpt-4o",
            systemPrompt = "",
            history = history,
            settings = SamplerSettings(temperature = 0.7f, topK = 40, minP = 0.05f, seed = -1, reasoning = true),
            json = json,
            isLlamaServer = false,
        )
        val encoded = json.encodeToString(ChatCompletionRequestDto.serializer(), req)
        assertTrue(encoded.contains("\"stream\":true"))
        assertTrue(encoded.contains("\"include_usage\":true"))
        assertFalse("top_k must be omitted on generic OpenAI: $encoded", encoded.contains("\"top_k\""))
        assertFalse("min_p must be omitted on generic OpenAI: $encoded", encoded.contains("\"min_p\""))
        assertFalse("cache_prompt must be omitted on generic OpenAI: $encoded", encoded.contains("\"cache_prompt\""))
        assertFalse("reasoning_control must be omitted on generic OpenAI: $encoded", encoded.contains("\"reasoning_control\""))
        assertFalse("chat_template_kwargs must be omitted on generic OpenAI: $encoded", encoded.contains("\"chat_template_kwargs\""))
    }

    @Test
    fun uncustomizedGenericServerOmitsAllSamplerOverrides() {
        val req = buildChatCompletionRequest(
            model = "gpt-4o",
            systemPrompt = "",
            history = history,
            settings = SamplerSettings(),
            json = json,
            isLlamaServer = false,
            sendSamplerOverrides = false,
        )
        val encoded = json.encodeToString(ChatCompletionRequestDto.serializer(), req)
        assertFalse("temperature must be omitted: $encoded", encoded.contains("\"temperature\""))
        assertFalse("top_p must be omitted: $encoded", encoded.contains("\"top_p\""))
        assertFalse("max_tokens must be omitted: $encoded", encoded.contains("\"max_tokens\""))
    }

    @Test
    fun jsonSchemaBecomesResponseFormat() {
        val schema = """{"type":"object","properties":{"answer":{"type":"string"}},"required":["answer"]}"""
        assertNull(jsonSchemaError(schema, json))
        val req = buildChatCompletionRequest(
            model = "m",
            systemPrompt = "",
            history = history,
            settings = SamplerSettings(jsonSchema = schema),
            json = json,
            isLlamaServer = false,
        )
        assertNotNull(req.responseFormat)
        assertEquals("json_schema", req.responseFormat?.type)
        assertEquals("object", req.responseFormat?.jsonSchema?.schema?.get("type")?.let { (it as JsonPrimitive).content })
    }

    @Test
    fun disablingReasoningOnGenericOpenAiDoesNotSendEffortNone() {
        val req = buildChatCompletionRequest(
            model = "gpt-4o",
            systemPrompt = "",
            history = history,
            settings = SamplerSettings(reasoning = false),
            json = json,
            isLlamaServer = false,
        )
        val encoded = json.encodeToString(ChatCompletionRequestDto.serializer(), req)
        assertFalse("generic OpenAI must not receive reasoning_effort=none: $encoded", encoded.contains("\"reasoning_effort\""))
        assertFalse(encoded.contains("\"enable_thinking\""))
    }

    @Test
    fun invalidJsonSchemaIsRejectedByValidatorAndIgnoredInRequest() {
        assertNotNull(jsonSchemaError("{not json", json))
        assertNotNull(jsonSchemaError("[1, 2, 3]", json))
        val req = buildChatCompletionRequest(
            model = "m",
            systemPrompt = "",
            history = history,
            settings = SamplerSettings(jsonSchema = "{not json"),
            json = json,
        )
        assertNull(req.responseFormat)
    }

    @Test
    fun appendingATurnKeepsTheExistingPromptPrefixByteIdentical() {
        val tools = listOf(
            ToolDto(
                function = ToolDefinitionDto(
                    name = "get_current_time",
                    description = "Get the current time",
                    parameters = buildJsonObject {},
                ),
            ),
        )
        val priorTurn = previousTurnWithReasoning()
        val before = buildChatCompletionRequest(
            model = "qwen3",
            systemPrompt = "Be brief.",
            history = priorTurn,
            settings = SamplerSettings(),
            json = json,
            tools = tools,
        )
        val after = buildChatCompletionRequest(
            model = "qwen3",
            systemPrompt = "Be brief.",
            history = priorTurn + ChatMessage(role = ChatRole.User, content = "next"),
            settings = SamplerSettings(),
            json = json,
            tools = tools,
        )
        assertEquals(before.messages, after.messages.take(before.messages.size))
        assertFalse(
            "system prompt must not embed a volatile timestamp: $before",
            before.messages.first().content!!.jsonPrimitive.content.contains("Current date and time"),
        )
        assertEquals("old thought", before.messages[2].reasoningContent)
        assertEquals("answer thought", before.messages[4].reasoningContent)
    }
}
