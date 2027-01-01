package com.llamacpp.mobile.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.llamacpp.mobile.ui.theme.CodeTextStyle
import com.llamacpp.mobile.ui.theme.LocalLlamaColors
import com.mikepenz.markdown.compose.components.MarkdownComponent
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.compose.elements.MarkdownHighlightedCodeBlock
import com.mikepenz.markdown.compose.elements.MarkdownHighlightedCodeFence
import com.mikepenz.markdown.compose.elements.MarkdownTable
import com.mikepenz.markdown.compose.elements.MarkdownTableHeader
import com.mikepenz.markdown.compose.elements.MarkdownTableRow
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.rememberMarkdownState
import kotlinx.coroutines.delay
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.findChildOfType
import org.intellij.markdown.ast.getTextInNode

@Composable
private fun llamaMarkdownTypography() = markdownTypography(
    h1 = MaterialTheme.typography.headlineSmall,
    h2 = MaterialTheme.typography.titleLarge,
    h3 = MaterialTheme.typography.titleMedium,
    h4 = MaterialTheme.typography.titleSmall,
    h5 = MaterialTheme.typography.bodyLarge,
    h6 = MaterialTheme.typography.bodyMedium,
    paragraph = MaterialTheme.typography.bodyLarge,
    quote = MaterialTheme.typography.bodyMedium,
    code = CodeTextStyle,
    inlineCode = CodeTextStyle,
)

@Composable
private fun llamaMarkdownColors() = markdownColor(
    codeBackground = LocalLlamaColors.current.codeBackground,
    inlineCodeBackground = LocalLlamaColors.current.codeBackground,
    dividerColor = LocalLlamaColors.current.border,
)

private fun codeFenceComponent(highlight: Boolean): MarkdownComponent = { model ->
    val language = remember(model.node, model.content) {
        model.node.findChildOfType(MarkdownTokenTypes.FENCE_LANG)
            ?.getTextInNode(model.content)
            ?.toString()
            ?.trim()
            .orEmpty()
    }
    val rawCode = remember(model.node, model.content) {
        extractFencedCode(model.node, model.content)
    }
    val context = LocalContext.current
    var copied by remember(rawCode) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_500L)
            copied = false
        }
    }

    val colors = LocalLlamaColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.codeBackground,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = language.ifBlank { "code" }.lowercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                                ?.setPrimaryClip(ClipData.newPlainText("code", rawCode))
                            copied = true
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    AnimatedContent(targetState = copied, label = "codeCopy") { isCopied ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (isCopied) AppIcons.Check else AppIcons.Copy,
                                contentDescription = if (isCopied) "Copied" else "Copy code",
                                modifier = Modifier.size(13.dp),
                                tint = if (isCopied) colors.statusOnline else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (isCopied) "Copied" else "Copy",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCopied) colors.statusOnline else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = colors.border)
            // MarkdownHighlightedCodeFence already scrolls horizontally; only the
            // plain streaming Text branch needs an outer scroll container.
            val scrollModifier = if (highlight) {
                Modifier
            } else {
                Modifier.horizontalScroll(rememberScrollState())
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(scrollModifier)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (highlight) {
                    MarkdownHighlightedCodeFence(
                        content = model.content,
                        node = model.node,
                        style = model.typography.code,
                        showHeader = false,
                    )
                } else {
                    Text(
                        text = rawCode.trimEnd('\n'),
                        style = model.typography.code,
                        color = colors.codeForeground,
                    )
                }
            }
        }
    }
}

private fun extractFencedCode(node: ASTNode, content: String): String {
    val start = node.children.firstOrNull { it.type == MarkdownTokenTypes.CODE_FENCE_CONTENT }?.startOffset
        ?: return ""
    val end = node.children.lastOrNull { it.type == MarkdownTokenTypes.CODE_FENCE_CONTENT }?.endOffset
        ?: return ""
    if (start > end || end > content.length) return ""
    return content.substring(start, end)
}

private val markdownTableComponent: MarkdownComponent = { model ->
    MarkdownTable(
        content = model.content,
        node = model.node,
        style = model.typography.table,
        headerBlock = { content, header, tableWidth, style ->
            MarkdownTableHeader(
                content = content,
                header = header,
                tableWidth = tableWidth,
                style = style,
                verticalAlignment = Alignment.Top,
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Clip,
            )
        },
        rowBlock = { content, row, tableWidth, style ->
            MarkdownTableRow(
                content = content,
                header = row,
                tableWidth = tableWidth,
                style = style,
                verticalAlignment = Alignment.Top,
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Clip,
            )
        },
    )
}

private val fullComponents = markdownComponents(
    table = markdownTableComponent,
    codeFence = codeFenceComponent(highlight = true),
    codeBlock = { model ->
        val colors = LocalLlamaColors.current
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.codeBackground,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
        ) {
            // MarkdownHighlightedCodeBlock applies its own horizontal scrolling.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
            ) {
                MarkdownHighlightedCodeBlock(
                    content = model.content,
                    node = model.node,
                    style = model.typography.code,
                )
            }
        }
    },
)

private val streamingComponents = markdownComponents(
    table = markdownTableComponent,
    codeFence = codeFenceComponent(highlight = false),
)

/** Renders finished markdown off the main thread with full syntax highlighting and LaTeX math. */
@Composable
fun MarkdownText(
    content: String,
    modifier: Modifier = Modifier,
) {
    val segments = remember(content) { splitDisplayMathSegments(content) }
    if (segments.size == 1 && segments[0] is MathSegment.Markdown) {
        val processed = remember(content) { replaceInlineMath(content) }
        val state = rememberMarkdownState(content = processed, retainState = true)
        Markdown(
            state,
            colors = llamaMarkdownColors(),
            typography = llamaMarkdownTypography(),
            components = fullComponents,
            modifier = modifier.fillMaxWidth(),
        )
    } else {
        Column(modifier = modifier.fillMaxWidth()) {
            segments.forEachIndexed { idx, segment ->
                key(idx) {
                    when (segment) {
                        is MathSegment.DisplayMath -> DisplayMathBlock(latex = segment.latex)
                        is MathSegment.Markdown -> {
                            val processed = remember(segment.text) { replaceInlineMath(segment.text) }
                            val state = rememberMarkdownState(content = processed, retainState = true)
                            Markdown(
                                state,
                                colors = llamaMarkdownColors(),
                                typography = llamaMarkdownTypography(),
                                components = fullComponents,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Splits a streaming markdown buffer into immutable completed top-level blocks
 * (separated by blank lines outside fenced code blocks and display math blocks)
 * plus the small active trailing block.
 */
internal fun splitStreamingMarkdown(content: String): Pair<List<String>, String> {
    if (content.isEmpty()) return emptyList<String>() to ""
    val settled = ArrayList<String>()
    val current = StringBuilder()
    var fenceMarker: String? = null
    var inDisplayMath = false

    val lines = content.split('\n')
    for (i in lines.indices) {
        val line = lines[i]
        val trimmed = line.trimStart()
        val isLast = i == lines.lastIndex

        if (fenceMarker == null) {
            when {
                trimmed.startsWith("```") -> fenceMarker = "```"
                trimmed.startsWith("~~~") -> fenceMarker = "~~~"
            }
        } else if (trimmed.startsWith(fenceMarker)) {
            fenceMarker = null
        }

        if (fenceMarker == null) {
            val dollarMatches = countUnescapedDollars(trimmed)
            if (dollarMatches % 2 == 1) {
                inDisplayMath = !inDisplayMath
            } else if (trimmed.startsWith("\\[") && !trimmed.contains("\\]")) {
                inDisplayMath = true
            } else if (trimmed.contains("\\]")) {
                inDisplayMath = false
            }
        }

        if (fenceMarker == null && !inDisplayMath && trimmed.isEmpty() && !isLast) {
            val block = current.toString().trimEnd()
            if (block.isNotBlank()) {
                settled.add(block)
                current.setLength(0)
            }
        } else {
            if (current.isNotEmpty()) current.append('\n')
            current.append(line)
        }
    }
    return settled to current.toString().trimStart('\n')
}

private fun countUnescapedDollars(line: String): Int {
    var count = 0
    var i = 0
    while (i + 1 < line.length) {
        if (line[i] == '$' && line[i + 1] == '$' && (i == 0 || line[i - 1] != '\\')) {
            count++
            i += 2
        } else {
            i++
        }
    }
    return count
}

/**
 * Incremental streaming markdown renderer: completed blocks are keyed and
 * skipped by Compose (with full syntax highlighting & LaTeX once closed), while
 * ONLY the tiny active trailing block re-parses off the main thread.
 */
@Composable
fun StreamingMarkdownText(
    content: String,
    modifier: Modifier = Modifier,
) {
    val (settled, tail) = remember(content) { splitStreamingMarkdown(content) }
    Column(modifier = modifier.fillMaxWidth()) {
        settled.forEachIndexed { index, block ->
            key(index) {
                MarkdownText(content = block, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
            }
        }
        if (tail.isNotBlank()) {
            val tailSegments = remember(tail) { splitDisplayMathSegments(tail) }
            tailSegments.forEachIndexed { idx, seg ->
                key("tail-$idx") {
                    when (seg) {
                        is MathSegment.DisplayMath -> DisplayMathBlock(latex = seg.latex)
                        is MathSegment.Markdown -> {
                            val processed = remember(seg.text) { replaceInlineMath(seg.text) }
                            val tailState = rememberMarkdownState(content = processed, retainState = true)
                            Markdown(
                                tailState,
                                colors = llamaMarkdownColors(),
                                typography = llamaMarkdownTypography(),
                                components = streamingComponents,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}
