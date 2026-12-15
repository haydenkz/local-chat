package com.llamacpp.mobile.data.tools

import com.llamacpp.mobile.data.remote.dto.ToolDefinitionDto
import com.llamacpp.mobile.data.remote.dto.ToolDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

private val argJson = Json { ignoreUnknownKeys = true; isLenient = true }
private val ESCAPE_SEQ = Regex("""\\(["\\/bfnrt]|u[0-9a-fA-F]{4})""")

/** Reads a string argument from a tool-call arguments JSON, trying several keys. */
internal fun toolStringArg(arguments: String, vararg keys: String): String? {
    val obj = runCatching { argJson.parseToJsonElement(arguments).jsonObject }.getOrNull()
    if (obj != null) {
        for (key in keys) {
            val value = obj[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
            if (!value.isNullOrBlank()) return value
        }
    }
    // Fallback for slightly malformed JSON a model may emit.
    for (key in keys) {
        val match = Regex("\"${Regex.escape(key)}\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(arguments) ?: continue
        val value = unescapeJsonString(match.groupValues[1])
        if (value.isNotBlank()) return value
    }
    return null
}

/** Reads a possibly unterminated string argument while the model is still streaming arguments. */
internal fun toolPartialStringArg(arguments: String, vararg keys: String): String? {
    toolStringArg(arguments, *keys)?.let { return it }
    for (key in keys) {
        val match = Regex("\"${Regex.escape(key)}\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)").find(arguments) ?: continue
        val value = unescapeJsonString(match.groupValues[1])
        if (value.isNotBlank()) return value
    }
    return null
}

/** Single-pass JSON string unescape so sequences like `\\n` stay `\n` instead of turning into a newline. */
internal fun unescapeJsonString(raw: String): String = ESCAPE_SEQ.replace(raw) { match ->
    val token = match.groupValues[1]
    when (token[0]) {
        '"' -> "\""
        '\\' -> "\\"
        '/' -> "/"
        'b' -> "\b"
        'f' -> "\u000C"
        'n' -> "\n"
        'r' -> "\r"
        't' -> "\t"
        'u' -> token.substring(1).toIntOrNull(16)?.toChar()?.toString() ?: match.value
        else -> match.value
    }
}

/** Builds an OpenAI function tool whose parameters are all required strings. */
internal fun functionTool(name: String, description: String, params: Map<String, String>): ToolDto =
    ToolDto(
        type = "function",
        function = ToolDefinitionDto(
            name = name,
            description = description,
            parameters = buildJsonObject {
                put("type", "object")
                putJsonObject("properties") {
                    params.forEach { (key, desc) ->
                        putJsonObject(key) {
                            put("type", "string")
                            put("description", desc)
                        }
                    }
                }
                put("required", JsonArray(params.keys.map { JsonPrimitive(it) }))
            },
        ),
    )
