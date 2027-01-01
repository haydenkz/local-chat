package com.llamacpp.mobile

import com.llamacpp.mobile.domain.model.ChatMessage
import com.llamacpp.mobile.domain.model.ChatRole
import com.llamacpp.mobile.domain.model.ToolCall

/** A completed earlier turn with reasoned tool use, reused by prompt-stability tests. */
internal fun previousTurnWithReasoning(): List<ChatMessage> = listOf(
    ChatMessage(role = ChatRole.User, content = "earlier"),
    ChatMessage(
        role = ChatRole.Assistant,
        content = "",
        reasoning = "old thought",
        toolCalls = listOf(ToolCall(id = "old-1", name = "get_current_time", arguments = "")),
    ),
    ChatMessage(role = ChatRole.Tool, content = "10:00", toolCallId = "old-1", toolName = "get_current_time"),
    ChatMessage(role = ChatRole.Assistant, content = "It was 10:00.", reasoning = "answer thought"),
)
