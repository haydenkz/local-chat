package com.llamacpp.mobile

import com.llamacpp.mobile.ui.components.splitStreamingMarkdown
import com.llamacpp.mobile.ui.util.formatBytes
import com.llamacpp.mobile.ui.util.formatCompactTokens
import com.llamacpp.mobile.ui.util.formatDuration
import com.llamacpp.mobile.ui.util.formatFloat
import com.llamacpp.mobile.ui.util.formatParams
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {

    @Test
    fun durationFormatsSubMinuteAndMinutes() {
        assertEquals("—", formatDuration(null))
        assertEquals("1.5s", formatDuration(1500.0))
        assertEquals("1m", formatDuration(60_000.0))
        assertEquals("2m 5s", formatDuration(125_000.0))
    }

    @Test
    fun compactTokensScalesCleanly() {
        assertEquals("512", formatCompactTokens(512L))
        assertEquals("4.2K", formatCompactTokens(4_200L))
        assertEquals("64K", formatCompactTokens(64_000L))
        assertEquals("1.5M", formatCompactTokens(1_500_000L))
    }

    @Test
    fun floatFormatsCleanlyWithoutNegativeZero() {
        assertEquals("0", formatFloat(-0.0f))
        assertEquals("1", formatFloat(1.0f))
        assertEquals("0.95", formatFloat(0.95f))
    }

    @Test
    fun bytesAndParamsFormatProperly() {
        assertEquals("512 B", formatBytes(512L))
        assertEquals("1.50 GB", formatBytes((1.5 * 1024 * 1024 * 1024).toLong()))
        assertEquals("7.0B", formatParams(7_000_000_000L))
    }

    @Test
    fun splitStreamingMarkdownKeepsFencesIntactAndSplitsParagraphs() {
        val sample = "First para.\n\n```kotlin\nval a = 1\n\nval b = 2\n```\n\nThird para streaming"
        val (settled, tail) = splitStreamingMarkdown(sample)
        assertEquals(2, settled.size)
        assertEquals("First para.", settled[0])
        assertEquals("```kotlin\nval a = 1\n\nval b = 2\n```", settled[1])
        assertEquals("Third para streaming", tail)
    }

    @Test
    fun splitStreamingMarkdownKeepsUnclosedFenceInTail() {
        val sample = "Intro\n\n```python\nfor i in range(3):\n\n    print(i)"
        val (settled, tail) = splitStreamingMarkdown(sample)
        assertEquals(listOf("Intro"), settled)
        assertEquals("```python\nfor i in range(3):\n\n    print(i)", tail)
    }

    @Test
    fun splitStreamingMarkdownHandlesClosingDisplayMathAtLineEnd() {
        val sample = "Intro\n\n\$\$\nx = 1\$\$\n\nTrailing paragraph"
        val (settled, tail) = splitStreamingMarkdown(sample)
        assertEquals(listOf("Intro", "\$\$\nx = 1\$\$"), settled)
        assertEquals("Trailing paragraph", tail)
    }
}
