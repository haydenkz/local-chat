package com.llamacpp.mobile

import com.llamacpp.mobile.ui.chat.liveRoundState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveRoundStateTest {

    @Test
    fun visibleAnswerStaysInContentWhenStructuredToolCallArrives() {
        val state = liveRoundState(
            rawContent = "Let me check the weather.",
            rawReasoning = "I should use the weather tool.",
            toolSignal = true,
        )

        assertEquals("Let me check the weather.", state.content)
        assertEquals("I should use the weather tool.", state.reasoning)
        assertFalse(state.answerMode)
    }

    @Test
    fun visibleAnswerStaysInContentAndToolMarkupIsStripped() {
        val state = liveRoundState(
            rawContent = "Let me check.\n<tool_call>{\"name\":\"get_weather\",\"arguments\":{}}</tool_call>",
            rawReasoning = "Need current weather.",
            toolSignal = true,
        )

        assertEquals("Let me check.", state.content)
        assertEquals("Need current weather.", state.reasoning)
        assertFalse(state.answerMode)
    }

    @Test
    fun reasoningStaysSeparateWhenAnswerIsBeingWritten() {
        val state = liveRoundState(
            rawContent = "**42** is the answer.",
            rawReasoning = "6 * 7 = 42.",
            toolSignal = false,
        )

        assertEquals("**42** is the answer.", state.content)
        assertEquals("6 * 7 = 42.", state.reasoning)
        assertTrue(state.answerMode)
    }

    @Test
    fun toolMarkupOnlyProducesNoVisibleAnswer() {
        val state = liveRoundState(
            rawContent = "<tool_call>{\"name\":\"calculate\",\"arguments\":{}}</tool_call>",
            rawReasoning = "Need a calculator.",
            toolSignal = true,
        )

        assertEquals("", state.content)
        assertEquals("Need a calculator.", state.reasoning)
        assertFalse(state.answerMode)
    }
}
