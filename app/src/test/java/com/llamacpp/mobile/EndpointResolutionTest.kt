package com.llamacpp.mobile

import com.llamacpp.mobile.data.remote.LlamaApi
import com.llamacpp.mobile.domain.model.ServerConfig
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

/** Ensures `/v1` is never duplicated for OpenAI/Ollama/LM Studio/OpenRouter base URLs. */
class EndpointResolutionTest {

    private val api = LlamaApi(OkHttpClient(), OkHttpClient(), Json { ignoreUnknownKeys = true })

    private fun server(url: String) = ServerConfig(id = "s", name = "Test", baseUrl = url)

    @Test
    fun appendsV1WhenAbsent() {
        val s = server("http://192.168.1.50:8080")
        assertEquals("http://192.168.1.50:8080/v1/models", api.v1Endpoint(s, "/models").toString())
        assertEquals("http://192.168.1.50:8080/v1/chat/completions", api.v1Endpoint(s, "/chat/completions").toString())
        assertEquals("http://192.168.1.50:8080/health", api.rootEndpoint(s, "/health").toString())
    }

    @Test
    fun avoidsDuplicateV1WhenUserIncludesIt() {
        val openAi = server("https://api.openai.com/v1/")
        assertEquals("https://api.openai.com/v1/models", api.v1Endpoint(openAi, "/models").toString())
        assertEquals("https://api.openai.com/v1/chat/completions", api.v1Endpoint(openAi, "/chat/completions").toString())

        val openRouter = server("https://openrouter.ai/api/v1")
        assertEquals("https://openrouter.ai/api/v1/chat/completions", api.v1Endpoint(openRouter, "/chat/completions").toString())
        assertEquals("https://openrouter.ai/api/health", api.rootEndpoint(openRouter, "/health").toString())
    }
}
