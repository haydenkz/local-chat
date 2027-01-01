package com.llamacpp.mobile.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.llamacpp.mobile.domain.model.ChatMessage
import com.llamacpp.mobile.domain.model.ToolCall
import com.llamacpp.mobile.ui.components.AppIcons
import com.llamacpp.mobile.ui.theme.LocalLlamaColors
import kotlinx.coroutines.delay

internal sealed interface WorkStep {
    data class Thought(val text: String) : WorkStep
    data class Tool(val call: ToolCall) : WorkStep
}

internal val WORK_HEADER_HEIGHT = 32.dp
private const val LIVE_SLOT_LINES = 3
private const val STEP_FADE_MS = 220

private fun workSizeSpec() = tween<IntSize>(durationMillis = 240, easing = FastOutSlowInEasing)

internal fun tidyThought(text: String): String = text.trim().replace(BLANK_LINE_RUN, "\n\n")

private val BLANK_LINE_RUN = Regex("""\n[ \t]*(\n[ \t]*)+""")

@Composable
internal fun TurnTimeline(
    segments: List<TurnSegment>,
    toolResults: Map<String, ChatMessage>,
    working: Boolean,
    turnActive: Boolean,
    persistedThinkingMs: Long,
    liveThinkingMs: Long,
    liveThinkingSince: Long?,
    toolCount: Int,
    canSkipThinking: Boolean,
    skippingThinking: Boolean,
    onSkipThinking: () -> Unit,
    answerContent: @Composable (TurnSegment.Answer) -> Unit,
) {
    val steps = remember(segments) { segments.workSteps() }
    val lastWorkIndex = remember(segments) { segments.indexOfLast { it is TurnSegment.Work } }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val canExpand = steps.isNotEmpty()
    val latest = steps.lastOrNull()
    val runningTool = (latest as? WorkStep.Tool)?.call?.takeIf { turnActive && toolResults[it.id] == null }
    val colors = LocalLlamaColors.current

    val finishedSeconds = (if (turnActive) liveThinkingMs else persistedThinkingMs) / 1000L
    val label = when {
        !working -> workSummary(finishedSeconds, toolCount)
        runningTool != null -> toolLabel(runningTool.name, running = true)
        else -> "Thinking"
    }

    Column(
        Modifier
            .fillMaxWidth()
            .then(if (canExpand) Modifier.padding(bottom = 6.dp) else Modifier),
    ) {
        if (canExpand) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = WORK_HEADER_HEIGHT)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                if (working) {
                    LivePulseDot()
                } else {
                    Icon(
                        imageVector = AppIcons.Spark,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AnimatedContent(
                    targetState = label to working,
                    transitionSpec = {
                        fadeIn(tween(STEP_FADE_MS)) togetherWith fadeOut(tween(STEP_FADE_MS)) using SizeTransform(clip = false)
                    },
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.weight(1f),
                    label = "workLabel",
                ) { (text, isWorking) ->
                    if (isWorking) {
                        ShimmerText(text = text)
                    } else {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (working && canSkipThinking) {
                    Surface(
                        onClick = onSkipThinking,
                        enabled = !skippingThinking,
                        shape = RoundedCornerShape(999.dp),
                        color = colors.elevatedSurface,
                        border = BorderStroke(1.dp, colors.borderStrong),
                    ) {
                        Text(
                            text = if (skippingThinking) "Skipping…" else "Skip",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
                        )
                    }
                }
                if (working) {
                    LiveThinkingTimer(baseMs = liveThinkingMs, since = liveThinkingSince)
                }
                val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "workChevron")
                Icon(
                    imageVector = AppIcons.ChevronDown,
                    contentDescription = if (expanded) "Hide work" else "Show work",
                    modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = rotation },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        segments.forEachIndexed { index, segment ->
            when (segment) {
                is TurnSegment.Answer -> answerContent(segment)
                is TurnSegment.Work -> {
                    AnimatedVisibility(
                        visible = expanded && canExpand,
                        enter = expandVertically(workSizeSpec(), expandFrom = Alignment.Top) + fadeIn(tween(STEP_FADE_MS)),
                        exit = shrinkVertically(workSizeSpec(), shrinkTowards = Alignment.Top) + fadeOut(tween(STEP_FADE_MS)),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp)) {
                            segment.steps.forEach { step ->
                                when (step) {
                                    is WorkStep.Thought -> ThoughtBlock(step.text)
                                    is WorkStep.Tool -> ToolChip(
                                        call = step.call,
                                        result = toolResults[step.call.id],
                                        turnActive = turnActive,
                                    )
                                }
                            }
                        }
                    }
                    if (index == lastWorkIndex) {
                        LiveStepSlot(
                            visible = working && !expanded,
                            steps = steps,
                            toolResults = toolResults,
                            turnActive = turnActive,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveStepSlot(
    visible: Boolean,
    steps: List<WorkStep>,
    toolResults: Map<String, ChatMessage>,
    turnActive: Boolean,
) {
    val slotVisible = remember { MutableTransitionState(false) }
    slotVisible.targetState = visible
    AnimatedVisibility(
        visibleState = slotVisible,
        enter = expandVertically(workSizeSpec(), expandFrom = Alignment.Top) + fadeIn(tween(STEP_FADE_MS)),
        exit = shrinkVertically(workSizeSpec(), shrinkTowards = Alignment.Top) + fadeOut(tween(STEP_FADE_MS)),
    ) {
        val lineHeight = MaterialTheme.typography.bodySmall.lineHeight
            .takeIf { it.isSpecified } ?: MaterialTheme.typography.bodySmall.fontSize * 1.4f
        val slotHeight = with(LocalDensity.current) { (lineHeight * LIVE_SLOT_LINES).toDp() }
        AnimatedContent(
            targetState = steps.lastIndex,
            transitionSpec = {
                fadeIn(tween(STEP_FADE_MS)) togetherWith fadeOut(tween(STEP_FADE_MS)) using SizeTransform(clip = true)
            },
            modifier = Modifier.fillMaxWidth().height(slotHeight).padding(bottom = 2.dp),
            label = "workStep",
        ) { index ->
            when (val step = steps.getOrNull(index)) {
                is WorkStep.Thought -> LiveThought(step.text)
                is WorkStep.Tool -> LiveTool(step.call, running = turnActive && toolResults[step.call.id] == null)
                null -> Spacer(Modifier.fillMaxSize())
            }
        }
    }
}

/** Isolated 1Hz timer leaf so ticking never recomposes the surrounding work log or markdown. */
@Composable
private fun LiveThinkingTimer(baseMs: Long, since: Long?) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(since) {
        if (since == null) return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val seconds = (baseMs + (since?.let { (now - it).coerceAtLeast(0L) } ?: 0L)) / 1000L
    Text(
        text = "${seconds}s",
        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun LivePulseDot() {
    val transition = rememberInfiniteTransition(label = "liveDot")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "liveDotAlpha",
    )
    Box(
        Modifier
            .size(7.dp)
            .graphicsLayer { this.alpha = alpha }
            .background(LocalLlamaColors.current.statusOnline, CircleShape),
    )
}

@Composable
internal fun PendingDots(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "pendingDots")
    val color = LocalLlamaColors.current.statusOnline
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 0.25f,
                animationSpec = infiniteRepeatable(
                    animation = keyframes {
                        durationMillis = 1200
                        0.25f at index * 150
                        1f at index * 150 + 300
                        0.25f at index * 150 + 600
                    },
                ),
                label = "pendingDot$index",
            )
            Box(
                Modifier
                    .size(6.dp)
                    .graphicsLayer { this.alpha = alpha }
                    .background(color, CircleShape),
            )
        }
    }
}

@Composable
private fun LiveThought(text: String) {
    val scroll = rememberScrollState()
    LaunchedEffect(scroll) { snapshotFlow { scroll.maxValue }.collect { scroll.scrollTo(it) } }
    val showTopFade by remember(scroll) { derivedStateOf { scroll.value > 0 } }
    val fade = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().verticalScroll(scroll, enabled = false)) {
            ThoughtBlock(text, bottomPadding = 0.dp)
        }
        if (showTopFade) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .background(Brush.verticalGradient(listOf(fade, fade.copy(alpha = 0f)))),
            )
        }
    }
}

@Composable
private fun LiveTool(call: ToolCall, running: Boolean) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.padding(top = 2.dp).size(14.dp), contentAlignment = Alignment.Center) {
            if (running) {
                CircularProgressIndicator(
                    Modifier.size(12.dp),
                    strokeWidth = 1.5.dp,
                    color = LocalLlamaColors.current.statusOnline,
                )
            } else {
                Icon(
                    imageVector = toolIcon(call.name),
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = toolSummary(call.arguments),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = LIVE_SLOT_LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ThoughtBlock(text: String, bottomPadding: Dp = 8.dp) {
    val rule = LocalLlamaColors.current.borderStrong
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontStyle = FontStyle.Italic,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = bottomPadding)
            .drawBehind {
                drawRect(color = rule, size = Size(1.5.dp.toPx(), size.height))
            }
            .padding(start = 12.dp),
    )
}

internal fun workSummary(seconds: Long, tools: Int): String {
    val toolText = when (tools) {
        0 -> null
        1 -> "1 tool"
        else -> "$tools tools"
    }
    val thought = when {
        seconds < 1L -> if (toolText != null) null else "Thought briefly"
        seconds < 60L -> "Thought for ${seconds}s"
        else -> "Thought for ${seconds / 60}m ${seconds % 60}s"
    }
    return when {
        thought != null && toolText != null -> "$thought · $toolText"
        toolText != null -> "Used $toolText"
        else -> thought.orEmpty()
    }
}

@Composable
private fun ShimmerText(text: String, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerProgress",
    )
    val base = MaterialTheme.colorScheme.onSurfaceVariant
    val highlight = MaterialTheme.colorScheme.onSurface
    val sweep = 600f
    val start = progress * (sweep * 2f) - sweep
    val brush = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(start, 0f),
        end = Offset(start + sweep, 0f),
    )
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(brush = brush),
        modifier = modifier,
    )
}
