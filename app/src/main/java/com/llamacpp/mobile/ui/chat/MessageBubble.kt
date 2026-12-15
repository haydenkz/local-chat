package com.llamacpp.mobile.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.llamacpp.mobile.data.tools.FileTool
import com.llamacpp.mobile.domain.model.AttachedFile
import com.llamacpp.mobile.domain.model.ChatMessage
import com.llamacpp.mobile.domain.model.ChatRole
import com.llamacpp.mobile.domain.model.parseMessageAttachments
import com.llamacpp.mobile.ui.components.AppIcons
import com.llamacpp.mobile.ui.components.MarkdownText
import com.llamacpp.mobile.ui.components.StreamingMarkdownText
import com.llamacpp.mobile.ui.theme.LocalLlamaColors
import com.llamacpp.mobile.ui.util.formatBytes
import com.llamacpp.mobile.ui.util.formatDuration
import com.llamacpp.mobile.ui.util.formatSpeed
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

@Immutable
data class AssistantTurn(
    val id: Long,
    val messages: List<ChatMessage>,
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun UserBubble(
    message: ChatMessage,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    var previewFile by remember { mutableStateOf<AttachedFile?>(null) }
    val parsed = remember(message.content) { parseMessageAttachments(message.content) }
    val colors = LocalLlamaColors.current
    val shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)

    Row(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
        Spacer(Modifier.weight(1f))
        Box {
            Surface(
                shape = shape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .clip(shape)
                    .combinedClickable(onClick = {}, onLongClick = { menu = true }),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    message.images.forEach { uri ->
                        DataUriImage(
                            dataUri = uri,
                            allowFullscreen = true,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        )
                    }
                    if (parsed.files.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(bottom = if (parsed.text.isNotBlank()) 8.dp else 0.dp),
                        ) {
                            parsed.files.forEach { file ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = colors.elevatedSurface,
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { previewFile = file },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            AppIcons.FileText,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = colors.statusOnline,
                                        )
                                        Text(
                                            text = "${file.name} · ${formatBytes(file.sizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (parsed.text.isNotBlank()) {
                        Text(text = parsed.text, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Copy") },
                    leadingIcon = { Icon(AppIcons.Copy, null, Modifier.size(18.dp)) },
                    onClick = { menu = false; onCopy() },
                )
                if (message.role == ChatRole.User) {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = { Icon(AppIcons.Edit, null, Modifier.size(18.dp)) },
                        onClick = { menu = false; onEdit() },
                    )
                }
            }
        }
    }

    previewFile?.let { file ->
        FilePreviewDialog(
            filename = file.name,
            content = file.content,
            onDismiss = { previewFile = null },
        )
    }
}

/**
 * Collects [liveStreamFlow] ONLY for the single actively streaming turn so
 * incoming token chunks never trigger recomposition of the rest of the screen.
 */
@Composable
fun AssistantTurnView(
    turn: AssistantTurn,
    toolResults: Map<String, ChatMessage>,
    isStreaming: Boolean,
    liveStreamFlow: StateFlow<LiveStreamState>,
    freezeLiveUpdates: Boolean = false,
    onSkipThinking: () -> Unit,
    canRegenerate: Boolean,
    onCopy: (ChatMessage) -> Unit,
    onShare: (ChatMessage) -> Unit,
    onRegenerate: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rawLive = if (isStreaming) {
        liveStreamFlow.collectAsStateWithLifecycle().value
    } else {
        EMPTY_LIVE_STREAM
    }
    // Hold the rendered snapshot steady during an active finger drag/fling so
    // streaming token emissions never drop frames mid-scroll, then catch up immediately.
    var frozenLive by remember(turn.id) { mutableStateOf(rawLive) }
    val live = if (freezeLiveUpdates && isStreaming) frozenLive else rawLive
    androidx.compose.runtime.SideEffect {
        if (!freezeLiveUpdates || !isStreaming) {
            frozenLive = rawLive
        }
    }

    val finalAnswer = remember(turn.messages) {
        turn.messages.lastOrNull { it.role == ChatRole.Assistant && it.content.isNotBlank() && it.toolCalls.isEmpty() }
    }
    val fileCalls = remember(turn.messages) {
        turn.messages.flatMap { it.toolCalls }.filter { it.name == FileTool.NAME }
    }
    val error = remember(turn.messages) { turn.messages.firstNotNullOfOrNull { it.error } }

    val steps = remember(turn.messages, live.reasoning, live.toolCalls) {
        buildList {
            turn.messages.filter { it.role == ChatRole.Assistant }.forEach { message ->
                val thought = listOf(message.reasoning, message.content.takeIf { message !== finalAnswer }.orEmpty())
                    .map(::tidyThought)
                    .filter(String::isNotBlank)
                    .joinToString("\n\n")
                if (thought.isNotBlank()) add(WorkStep.Thought(thought))
                message.toolCalls.forEach { add(WorkStep.Tool(it)) }
            }
            tidyThought(live.reasoning).takeIf(String::isNotBlank)?.let { add(WorkStep.Thought(it)) }
            live.toolCalls.forEach { add(WorkStep.Tool(it)) }
        }
    }
    val toolCount = steps.count { it is WorkStep.Tool }
    val persistedThinkingMs = remember(turn.messages) { turn.messages.sumOf { it.thinkingMs ?: 0L } }
    val working = isStreaming && live.content.isBlank() && finalAnswer == null

    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.fillMaxWidth()) {
            if (steps.isEmpty() && working) {
                Box(Modifier.height(WORK_HEADER_HEIGHT), contentAlignment = Alignment.CenterStart) { PendingDots() }
            } else if (steps.isNotEmpty()) {
                WorkSection(
                    steps = steps,
                    toolResults = toolResults,
                    working = working,
                    turnActive = isStreaming,
                    persistedThinkingMs = persistedThinkingMs,
                    liveThinkingMs = live.thinkingMs,
                    liveThinkingSince = live.thinkingSince,
                    toolCount = toolCount,
                    canSkipThinking = live.canSkipThinking,
                    skippingThinking = live.skippingThinking,
                    onSkipThinking = onSkipThinking,
                )
            }
        }

        val liveAnswer = isStreaming && live.content.isNotEmpty()
        val answer = if (liveAnswer) live.content else finalAnswer?.content
        if (answer != null) {
            if (liveAnswer) {
                StreamingMarkdownText(content = answer, modifier = Modifier.fillMaxWidth())
            } else {
                SelectionContainer {
                    MarkdownText(content = answer, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        if (!isStreaming && fileCalls.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            fileCalls.forEach { call ->
                FileRow(call = call, result = toolResults[call.id])
            }
        }

        if (error != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                if (!isStreaming) {
                    TextButton(onClick = onRetry) { Text("Retry") }
                }
            }
        }

        if (!isStreaming && finalAnswer != null) {
            AnswerActions(
                message = finalAnswer,
                canRegenerate = canRegenerate,
                onCopy = { onCopy(finalAnswer) },
                onShare = { onShare(finalAnswer) },
                onRegenerate = onRegenerate,
            )
        }
    }
}

private val EMPTY_LIVE_STREAM = LiveStreamState()

@Composable
private fun AnswerActions(
    message: ChatMessage,
    canRegenerate: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onRegenerate: () -> Unit,
) {
    var copied by remember(message.id) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_500L)
            copied = false
        }
    }
    val stats = remember(message) {
        buildList {
            message.tokensPerSecond?.let { add(formatSpeed(it)) }
            message.tokenCount?.let { add("$it tok") }
            message.durationMs?.let { add(formatDuration(it)) }
            message.model?.let { add(it.substringAfterLast('/')) }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        if (stats.isNotEmpty()) {
            Text(
                text = stats.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (message.content.isNotBlank()) {
            IconButton(
                onClick = {
                    onCopy()
                    copied = true
                },
                modifier = Modifier.size(32.dp),
            ) {
                AnimatedContent(targetState = copied, label = "answerCopy") { isCopied ->
                    Icon(
                        imageVector = if (isCopied) AppIcons.Check else AppIcons.Copy,
                        contentDescription = if (isCopied) "Copied" else "Copy",
                        modifier = Modifier.size(15.dp),
                        tint = if (isCopied) {
                            LocalLlamaColors.current.statusOnline
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            IconButton(onClick = onShare, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = AppIcons.Share,
                    contentDescription = "Share",
                    modifier = Modifier.size(15.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (canRegenerate) {
            IconButton(onClick = onRegenerate, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = AppIcons.Refresh,
                    contentDescription = "Regenerate",
                    modifier = Modifier.size(15.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
