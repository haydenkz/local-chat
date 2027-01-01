package com.llamacpp.mobile

import com.llamacpp.mobile.data.repo.buildSystemPrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The system prompt sits at the start of every request's cacheable prefix, so
 * it must stay static across time. Date/time context belongs in append-only
 * conversation history instead.
 */
class SystemPromptTest {

    @Test
    fun includesStaticToolGuidanceWhenToolsEnabled() {
        val prompt = buildSystemPrompt("You are a helpful assistant.", toolsEnabled = true)
        assertEquals(
            "When a tool is needed, call it directly and keep going; do not narrate between tool calls. " +
                "Only write your final answer once you have everything you need.\n\n" +
                "You are a helpful assistant.",
            prompt,
        )
        assertFalse(prompt.contains("Current date and time"))
    }

    @Test
    fun leavesSystemPromptUnchangedWhenToolsDisabled() {
        assertEquals(
            "You are a helpful assistant.",
            buildSystemPrompt("You are a helpful assistant.", toolsEnabled = false),
        )
    }

    @Test
    fun handlesBlankSystemPrompt() {
        val prompt = buildSystemPrompt("", toolsEnabled = false)
        assertEquals("", prompt)
    }

    @Test
    fun handlesBlankSystemPromptWithToolsEnabled() {
        val prompt = buildSystemPrompt("", toolsEnabled = true)
        assertTrue(prompt.startsWith("When a tool is needed"))
        assertFalse(prompt.contains("Current date and time"))
    }
}
