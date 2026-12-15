package com.llamacpp.mobile.data.tools

import com.llamacpp.mobile.data.remote.dto.ToolDto
import com.llamacpp.mobile.domain.model.ToolCall
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The set of tools available to the model. */
class ToolRegistry(private val tools: List<ChatTool>) {

    fun all(): List<ChatTool> = tools

    fun byName(name: String): ChatTool? = tools.firstOrNull { it.name == name }

    fun definitions(enabled: Set<String>): List<ToolDto> =
        tools.filter { it.name in enabled }.map { it.definition() }

    suspend fun execute(call: ToolCall): String {
        val tool = byName(call.name)
            ?: return "Unknown tool \"${call.name}\". Available tools: ${tools.joinToString { it.name }}."
        val output = try {
            withContext(Dispatchers.IO) { tool.execute(call.arguments) }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            "Tool \"${tool.displayName}\" failed: ${t.message}"
        }
        return capToolOutput(output)
    }

    companion object {
        const val MAX_OUTPUT_CHARS = 12_000

        internal fun capToolOutput(raw: String, limit: Int = MAX_OUTPUT_CHARS): String {
            if (raw.length <= limit) return raw
            return raw.take(limit).trimEnd() + "\n\n[Output truncated to fit context window.]"
        }
    }
}
