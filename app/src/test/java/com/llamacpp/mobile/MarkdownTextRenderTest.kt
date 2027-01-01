package com.llamacpp.mobile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.llamacpp.mobile.ui.components.MarkdownText
import com.llamacpp.mobile.ui.components.StreamingMarkdownText
import com.llamacpp.mobile.ui.theme.LlamaChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MarkdownTextRenderTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersFinishedFencedYamlCodeBlockWithoutCrashing() {
        val content = "SearXNG is a metasearch engine.\n\n$yamlFence"

        composeRule.setContent {
            LlamaChatTheme {
                MarkdownText(content = content)
            }
        }
        waitForText("searxng/searxng:latest")

        composeRule.onNodeWithText("services:", substring = true).assertExists()
        composeRule.onNodeWithText("searxng/searxng:latest", substring = true).assertExists()
        assertHasHorizontalScroll()
    }

    @Test
    fun rendersClosedFenceInStreamingMarkdownWithoutCrashing() {
        val content = "$yamlFence\n\nDone."

        composeRule.setContent {
            LlamaChatTheme {
                StreamingMarkdownText(content = content)
            }
        }
        waitForText("Done.")

        composeRule.onNodeWithText("searxng/searxng:latest", substring = true).assertExists()
        composeRule.onNodeWithText("Done.", substring = true).assertExists()
    }

    @Test
    fun rendersIndentedCodeBlockWithoutCrashing() {
        val content = """
            Example configuration:

                val answer = 42
                println(answer)
        """.trimIndent()

        composeRule.setContent {
            LlamaChatTheme {
                MarkdownText(content = content)
            }
        }
        waitForText("val answer = 42")

        composeRule.onNodeWithText("val answer = 42", substring = true).assertExists()
        assertHasHorizontalScroll()
    }

    @Test
    fun streamingCodeFenceTailRemainsHorizontallyScrollableForLongLines() {
        val longLine = "very_long_streaming_line=" + "x".repeat(200)
        val content = "```yaml\n$longLine"

        composeRule.setContent {
            LlamaChatTheme {
                StreamingMarkdownText(content = content)
            }
        }
        waitForText("very_long_streaming_line")
        assertHasHorizontalScroll()
    }

    // Native graphics mode performs real text layout; legacy mode never wraps.
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun finishedMarkdownTableCellsWrapInsteadOfTruncatingOnNarrowScreen() {
        assertMarkdownTableCellsWrap { content -> MarkdownText(content = content) }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun streamingMarkdownTableCellsWrapInsteadOfTruncatingOnNarrowScreen() {
        assertMarkdownTableCellsWrap { content -> StreamingMarkdownText(content = content) }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun finishedMarkdownTableCellsAlignContentToTop() {
        assertMarkdownTableCellsAlignToTop { content -> MarkdownText(content = content) }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun streamingMarkdownTableCellsAlignContentToTop() {
        assertMarkdownTableCellsAlignToTop { content -> StreamingMarkdownText(content = content) }
    }

    private fun assertMarkdownTableCellsAlignToTop(render: @Composable (String) -> Unit) {
        composeRule.setContent {
            LlamaChatTheme {
                Box(Modifier.width(narrowTableWidth)) {
                    render(markdownTableContent)
                }
            }
        }
        waitForText(longTableCellMarker)
        composeRule.waitForIdle()

        assertTrue(
            "Expected long header to wrap taller than short header",
            textHeight(longTableHeader) > textHeight("Key") * wrapHeightRatio,
        )
        assertTrue(
            "Expected long cell to wrap taller than short cell",
            textHeight(longTableCellMarker) > textHeight("v1") * wrapHeightRatio,
        )
        assertTopAligned("Key", longTableHeader)
        assertTopAligned("v1", longTableCellMarker)
    }

    private fun assertTopAligned(shortText: String, tallText: String) {
        val shortTop = textBounds(shortText).top
        val tallTop = textBounds(tallText).top
        assertEquals(
            "Expected '$shortText' to align to the top of '$tallText' ($shortTop px vs $tallTop px)",
            tallTop,
            shortTop,
            1f,
        )
    }

    private fun assertMarkdownTableCellsWrap(render: @Composable (String) -> Unit) {
        val longHeader = longTableHeader
        val longCellMarkdown = longTableCellMarkdown
        val longCellMarker = longTableCellMarker
        val content = markdownTableContent

        composeRule.setContent {
            LlamaChatTheme {
                Box(Modifier.width(narrowTableWidth)) {
                    render(content)
                }
            }
        }
        waitForText(longCellMarker)
        composeRule.waitForIdle()

        val shortHeaderHeight = textHeight("Key")
        val longHeaderHeight = textHeight(longHeader)
        val shortCellHeight = textHeight("v1")
        val longCellHeight = textHeight(longCellMarker)
        val longHeaderLayout = textLayout(longHeader)
        val longCellLayout = textLayout(longCellMarker)

        assertTrue(
            "Expected long header ($longHeaderHeight px) to wrap taller than short header ($shortHeaderHeight px)",
            longHeaderHeight > shortHeaderHeight * wrapHeightRatio,
        )
        assertTrue(
            "Expected long cell ($longCellHeight px) to wrap taller than short cell ($shortCellHeight px)",
            longCellHeight > shortCellHeight * wrapHeightRatio,
        )
        assertTrue("Expected header to wrap to multiple lines", longHeaderLayout.lineCount > 1)
        assertTrue("Expected cell to wrap to multiple lines", longCellLayout.lineCount > 1)
        assertTrue(
            "Expected full header text to be laid out without truncation",
            longHeaderLayout.getLineEnd(longHeaderLayout.lineCount - 1) ==
                longHeaderLayout.layoutInput.text.length,
        )
        assertTrue(
            "Expected full cell text to be laid out without truncation",
            longCellLayout.getLineEnd(longCellLayout.lineCount - 1) ==
                longCellLayout.layoutInput.text.length,
        )
        assertTrue("Expected table cell text to allow wrapping", longCellLayout.layoutInput.softWrap)
        assertTrue(
            "Expected inline bold formatting to be preserved in table cells",
            longCellLayout.layoutInput.text.spanStyles.any { it.item.fontWeight == FontWeight.Bold },
        )
        assertTrue(
            "Expected inline code formatting to be preserved in table cells",
            longCellLayout.layoutInput.text.spanStyles.any {
                it.item.fontFamily == FontFamily.Monospace
            },
        )

        val cellBounds = textBounds(longCellMarker)
        val expectedCellWidthPx = with(composeRule.density) {
            (defaultTableCellWidth - defaultTableCellPadding * 2).toPx()
        }
        val expectedCellLeftPx = with(composeRule.density) {
            (defaultTableCellWidth + defaultTableCellPadding).toPx()
        }
        assertEquals(
            "Expected default table cell padding in the second column",
            expectedCellLeftPx,
            cellBounds.left,
            1f,
        )
        assertTrue(
            "Expected cell text to stay within the default column width minus padding",
            cellBounds.right <= expectedCellLeftPx + expectedCellWidthPx + 1f,
        )
        assertHasHorizontalScroll("Expected wide table to remain horizontally scrollable")
    }

    private fun textBounds(text: String) =
        composeRule.onNodeWithText(text, substring = true)
            .fetchSemanticsNode()
            .boundsInRoot

    private fun textHeight(text: String): Float = textBounds(text).height

    private fun textLayout(text: String): TextLayoutResult {
        val node = composeRule.onNodeWithText(text, substring = true).fetchSemanticsNode()
        val action = requireNotNull(node.config[SemanticsActions.GetTextLayoutResult].action) {
            "Missing text layout action for $text"
        }
        val layouts = mutableListOf<TextLayoutResult>()
        assertTrue("Unable to query text layout for $text", action(layouts))
        return layouts.first()
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(text, substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    private fun horizontalScrollNodes() = composeRule
        .onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange),
            useUnmergedTree = true,
        )
        .fetchSemanticsNodes()

    private fun assertHasHorizontalScroll(
        message: String = "Expected a horizontally scrollable code block",
    ) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            horizontalScrollNodes().isNotEmpty()
        }
        assertTrue(message, horizontalScrollNodes().isNotEmpty())
    }

    private companion object {
        val narrowTableWidth = 300.dp
        val defaultTableCellWidth = 160.dp
        val defaultTableCellPadding = 16.dp
        const val wrapHeightRatio = 1.5f

        const val longTableHeader = "A long header label that contains enough words to wrap " +
            "across multiple lines"
        const val longTableCellMarkdown = "This **data** `cell` has enough text to wrap across " +
            "several lines on a narrow phone screen."
        const val longTableCellMarker = "has enough text to wrap across several lines"
        val markdownTableContent = """
            | Key | $longTableHeader |
            | --- | --- |
            | v1 | $longTableCellMarkdown |
        """.trimIndent()

        val yamlFence = """
            ```yaml
            services:
              searxng:
                image: searxng/searxng:latest
                ports:
                  - "8080:8080"
            ```
        """.trimIndent()
    }
}
