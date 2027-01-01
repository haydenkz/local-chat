package com.llamacpp.mobile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.llamacpp.mobile.domain.model.ChatMessage
import com.llamacpp.mobile.domain.model.ChatRole
import com.llamacpp.mobile.domain.model.ToolCall
import com.llamacpp.mobile.ui.chat.AssistantTurn
import com.llamacpp.mobile.ui.chat.AssistantTurnView
import com.llamacpp.mobile.ui.chat.LiveStreamState
import com.llamacpp.mobile.ui.theme.LlamaChatTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AssistantTurnViewTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersIntermediateAnswerChronologicallyWithWorkAndFinalAnswer() {
        val call = ToolCall(id = "call-1", name = "get_weather", arguments = """{"city":"Toronto"}""")
        val turn = AssistantTurn(
            id = 1L,
            messages = listOf(
                ChatMessage(
                    id = 1L,
                    role = ChatRole.Assistant,
                    reasoning = "First thought",
                    content = "Intermediate answer",
                    toolCalls = listOf(call),
                ),
                ChatMessage(
                    id = 2L,
                    role = ChatRole.Assistant,
                    reasoning = "Second thought",
                    content = "Final answer",
                ),
            ),
        )

        renderTurn(turn = { turn })

        waitForText("Used 1 tool")
        composeRule.onNodeWithText("Used 1 tool").performClick()
        waitForText("First thought")
        waitForText("Second thought")

        composeRule.onNodeWithText("First thought", substring = true).assertExists()
        composeRule.onNodeWithText("Second thought", substring = true).assertExists()
        composeRule.onNodeWithText("Intermediate answer", substring = true).assertExists()
        composeRule.onNodeWithText("Final answer", substring = true).assertExists()

        // The intermediate answer is rendered once, as an answer block, not duplicated in the work log.
        assertEquals(
            1,
            composeRule.onAllNodesWithText("Intermediate answer", substring = true)
                .fetchSemanticsNodes().size,
        )

        val firstThoughtTop = topOf("First thought")
        val intermediateTop = topOf("Intermediate answer")
        val toolTop = topOf("Checked the weather")
        val secondThoughtTop = topOf("Second thought")
        val finalTop = topOf("Final answer")
        assertTrue("First thought before intermediate answer", firstThoughtTop < intermediateTop)
        assertTrue("Intermediate answer before tool", intermediateTop < toolTop)
        assertTrue("Tool before second thought", toolTop < secondThoughtTop)
        assertTrue("Second thought before final answer", secondThoughtTop < finalTop)
    }

    @Test
    fun intermediateAnswerRemainsVisibleWhenRoundSettlesFromLiveStream() {
        val call = ToolCall(id = "call-1", name = "get_weather", arguments = """{"city":"Toronto"}""")
        val live = MutableStateFlow(
            LiveStreamState(
                content = "Let me check that.",
                reasoning = "Need weather data.",
                toolCalls = listOf(call),
            ),
        )
        var turn by mutableStateOf(AssistantTurn(id = 1L, messages = emptyList()))
        renderTurn(turn = { turn }, live = live, isStreaming = true)

        waitForText("Let me check that.")
        composeRule.onNodeWithText("Let me check that.", substring = true).assertExists()

        // Settle: live state clears and the persisted assistant message appears with the same content.
        live.value = LiveStreamState()
        turn = AssistantTurn(
            id = 1L,
            messages = listOf(
                ChatMessage(
                    id = 1L,
                    role = ChatRole.Assistant,
                    reasoning = "Need weather data.",
                    content = "Let me check that.",
                    toolCalls = listOf(call),
                ),
            ),
        )
        composeRule.runOnIdle { }
        waitForText("Let me check that.")
        composeRule.onNodeWithText("Let me check that.", substring = true).assertExists()
        assertEquals(
            1,
            composeRule.onAllNodesWithText("Let me check that.", substring = true)
                .fetchSemanticsNodes().size,
        )
    }

    @Test
    fun toolCallSignalKeepsAnswerVisibleAndWorkLogActive() {
        val call = ToolCall(id = "call-1", name = "get_weather", arguments = """{"city":"Toronto"}""")
        val live = MutableStateFlow(
            LiveStreamState(
                content = "Let me check that.",
                reasoning = "Need weather data.",
                toolCalls = listOf(call),
                thinkingSince = 1_000L,
            ),
        )
        renderTurn(
            turn = { AssistantTurn(id = 1L, messages = emptyList()) },
            live = live,
            isStreaming = true,
        )

        waitForText("Let me check that.")
        waitForText("Checking the weather")
        composeRule.onNodeWithText("Let me check that.", substring = true).assertExists()
        composeRule.onNodeWithText("Checking the weather", substring = true).assertExists()
    }

    @Test
    fun answerStaysVisibleWhenToolCallSignalArrivesMidStream() {
        val call = ToolCall(id = "call-1", name = "get_weather", arguments = """{"city":"Toronto"}""")
        val live = MutableStateFlow(
            LiveStreamState(
                content = "Let me check that.",
                reasoning = "Need weather data.",
            ),
        )
        renderTurn(
            turn = { AssistantTurn(id = 1L, messages = emptyList()) },
            live = live,
            isStreaming = true,
        )

        waitForText("Let me check that.")
        assertEquals(
            1,
            composeRule.onAllNodesWithText("Let me check that.", substring = true)
                .fetchSemanticsNodes().size,
        )

        live.value = live.value.copy(toolCalls = listOf(call), thinkingSince = 1_000L)
        waitForText("Checking the weather")
        assertEquals(
            1,
            composeRule.onAllNodesWithText("Let me check that.", substring = true)
                .fetchSemanticsNodes().size,
        )
        composeRule.onNodeWithText("Let me check that.", substring = true).assertExists()
    }

    @Test
    fun toolCallOnlyRoundRendersNoAnswerMarkup() {
        val call = ToolCall(id = "call-1", name = "calculate", arguments = """{"expression":"2+2"}""")
        val turn = AssistantTurn(
            id = 1L,
            messages = listOf(
                ChatMessage(
                    id = 1L,
                    role = ChatRole.Assistant,
                    content = """<tool_call>{"name":"calculate","arguments":{"expression":"2+2"}}</tool_call>""",
                    toolCalls = listOf(call),
                ),
                ChatMessage(
                    id = 2L,
                    role = ChatRole.Assistant,
                    content = "Final answer",
                ),
            ),
        )
        renderTurn(turn = { turn })
        waitForText("Final answer")
        composeRule.onNodeWithText("Final answer", substring = true).assertExists()
        assertEquals(
            0,
            composeRule.onAllNodesWithText("tool_call", substring = true)
                .fetchSemanticsNodes().size,
        )
    }

    @Test
    fun actionsAttachOnlyToFinalAnswer() {
        val copied = mutableListOf<ChatMessage>()
        val intermediate = ChatMessage(
            id = 1L,
            role = ChatRole.Assistant,
            content = "Intermediate answer",
            toolCalls = listOf(ToolCall(id = "call-1", name = "get_weather", arguments = """{"city":"Toronto"}""")),
        )
        val final = ChatMessage(id = 2L, role = ChatRole.Assistant, content = "Final answer")
        renderTurn(
            turn = { AssistantTurn(id = 1L, messages = listOf(intermediate, final)) },
            canRegenerate = true,
            onCopy = { copied += it },
        )
        waitForText("Final answer")
        composeRule.onNodeWithText("Final answer", substring = true).assertExists()
        composeRule.onNodeWithContentDescription("Copy").performClick()
        composeRule.runOnIdle { }
        assertEquals(listOf(final), copied)
    }

    private fun renderTurn(
        turn: () -> AssistantTurn,
        live: StateFlow<LiveStreamState> = MutableStateFlow(LiveStreamState()),
        isStreaming: Boolean = false,
        toolResults: Map<String, ChatMessage> = emptyMap(),
        canRegenerate: Boolean = false,
        onCopy: (ChatMessage) -> Unit = {},
    ) {
        composeRule.setContent {
            LlamaChatTheme {
                AssistantTurnView(
                    turn = turn(),
                    toolResults = toolResults,
                    isStreaming = isStreaming,
                    liveStreamFlow = live,
                    onSkipThinking = {},
                    canRegenerate = canRegenerate,
                    onCopy = onCopy,
                    onShare = {},
                    onRegenerate = {},
                    onRetry = {},
                )
            }
        }
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(text, substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    private fun topOf(text: String): Float =
        composeRule.onNodeWithText(text, substring = true, useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot
            .top
}
