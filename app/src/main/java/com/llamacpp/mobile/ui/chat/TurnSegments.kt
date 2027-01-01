package com.llamacpp.mobile.ui.chat

import com.llamacpp.mobile.data.tools.ToolCallText
import com.llamacpp.mobile.domain.model.ChatMessage
import com.llamacpp.mobile.domain.model.ChatRole
import com.llamacpp.mobile.domain.model.ToolCall

/** One chronological piece of an assistant turn: work-log steps or a visible answer. */
internal sealed interface TurnSegment {
    data class Work(val steps: List<WorkStep>) : TurnSegment
    data class Answer(val content: String, val live: Boolean = false) : TurnSegment
}

internal fun List<TurnSegment>.workSteps(): List<WorkStep> =
    flatMap { segment ->
        when (segment) {
            is TurnSegment.Work -> segment.steps
            is TurnSegment.Answer -> emptyList()
        }
    }

/**
 * Builds the turn as ordered answer and work segments. Each assistant message's
 * reasoning and tool calls stay in the work log, while its visible content is
 * rendered as an answer block in the same chronological position. The in-flight
 * live round is appended after the persisted messages.
 */
internal fun buildTurnSegments(
    messages: List<ChatMessage>,
    live: LiveStreamState,
    isStreaming: Boolean,
): List<TurnSegment> {
    val segments = ArrayList<TurnSegment>()

    fun addRound(reasoning: String, content: String, toolCalls: List<ToolCall>, live: Boolean) {
        val thought = tidyThought(reasoning).takeIf(String::isNotBlank)
        val answer = ToolCallText.strip(content).takeIf(String::isNotBlank)
        if (answer == null) {
            val steps = buildList {
                thought?.let { add(WorkStep.Thought(it)) }
                toolCalls.forEach { add(WorkStep.Tool(it)) }
            }
            if (steps.isNotEmpty()) segments.add(TurnSegment.Work(steps))
            return
        }
        // Within a round the model emits reasoning, then visible content, then
        // tool calls; keep the answer between its reasoning and tool steps.
        if (thought != null) segments.add(TurnSegment.Work(listOf(WorkStep.Thought(thought))))
        segments.add(TurnSegment.Answer(answer, live = live))
        if (toolCalls.isNotEmpty()) {
            segments.add(TurnSegment.Work(toolCalls.map { WorkStep.Tool(it) }))
        }
    }

    messages.filter { it.role == ChatRole.Assistant }.forEach { message ->
        addRound(message.reasoning, message.content, message.toolCalls, live = false)
    }
    if (isStreaming) {
        addRound(live.reasoning, live.content, live.toolCalls, live = true)
    }
    return segments
}
