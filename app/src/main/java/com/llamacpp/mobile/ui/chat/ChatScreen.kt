package com.llamacpp.mobile.ui.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.llamacpp.mobile.data.tools.FileTool
import com.llamacpp.mobile.data.tools.PythonTool
import com.llamacpp.mobile.data.tools.WebSearchTool
import com.llamacpp.mobile.data.tools.WikipediaTool
import com.llamacpp.mobile.di.AppContainer
import com.llamacpp.mobile.domain.model.ChatMessage
import com.llamacpp.mobile.domain.model.ChatRole
import com.llamacpp.mobile.ui.appVmFactory
import com.llamacpp.mobile.ui.components.AppIcons
import com.llamacpp.mobile.ui.components.BrandEmblem
import com.llamacpp.mobile.ui.components.LocalNetworkPermissionEffect
import com.llamacpp.mobile.ui.theme.LocalLlamaColors
import com.llamacpp.mobile.ui.util.formatCompactTokens
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    container: AppContainer,
    onNavigate: (String) -> Unit,
) {
    val vm: ChatViewModel = viewModel(
        factory = appVmFactory(container) {
            ChatViewModel(
                it.api,
                it.chatRepository,
                it.serverRepository,
                it.settingsRepository,
                it.toolRegistry,
                it.appScope,
                it::setGenerationActive,
            )
        },
    )
    val context = LocalContext.current
    val rootView = LocalView.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val state by vm.state.collectAsStateWithLifecycle()
    val sharedPayload by container.sharedPayload.collectAsStateWithLifecycle()
    val hapticsFlow = remember(container) {
        container.settingsRepository.hapticsWhileGenerating.catch { emit(true) }
    }
    val hapticsEnabled by hapticsFlow.collectAsStateWithLifecycle(initialValue = true)
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var showModelPicker by remember { mutableStateOf(false) }
    var showSamplerSettings by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ChatMessage?>(null) }
    var pickerAutoOpened by rememberSaveable { mutableStateOf(false) }
    val draftState = rememberTextFieldState()
    var pendingSharedImage by remember { mutableStateOf<Uri?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    fun dismissKeyboard() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        rootView.clearFocus()
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
            ?.hideSoftInputFromWindow(rootView.windowToken, 0)
    }

    val drawerOpeningOrOpen by remember(drawerState) {
        derivedStateOf {
            drawerState.isOpen ||
                drawerState.targetValue == DrawerValue.Open ||
                (drawerState.currentValue == DrawerValue.Closed && drawerState.isAnimationRunning)
        }
    }

    // Dismiss keyboard at the WindowManager level the instant the drawer starts opening
    // (whether via swipe gesture or menu button) AND when it closes.
    LaunchedEffect(drawerOpeningOrOpen) {
        if (drawerOpeningOrOpen) dismissKeyboard()
    }
    LaunchedEffect(drawerState.currentValue) {
        dismissKeyboard()
    }

    // Also dismiss keyboard whenever a bottom sheet or dialog opens.
    LaunchedEffect(showModelPicker, showSamplerSettings) {
        if (showModelPicker || showSamplerSettings) dismissKeyboard()
    }

    LaunchedEffect(sharedPayload) {
        val payload = sharedPayload ?: return@LaunchedEffect
        payload.text?.let { sharedText ->
            val current = draftState.text.toString()
            val merged = if (current.isBlank()) sharedText else "$current\n$sharedText"
            draftState.setTextAndPlaceCursorAtEnd(merged)
        }
        payload.imageUri?.let { pendingSharedImage = it }
        container.consumeSharedPayload()
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    LaunchedEffect(state.error) {
        val message = state.error ?: return@LaunchedEffect
        val missingModel = state.activeModelId.isNullOrBlank()
        val canRetry = state.messages.any { it.role == ChatRole.User }
        val actionLabel = when {
            missingModel -> "Pick model"
            canRetry -> "Retry"
            else -> null
        }
        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = actionLabel,
            withDismissAction = true,
        )
        if (result == SnackbarResult.ActionPerformed) {
            if (missingModel) showModelPicker = true else vm.retry()
        }
        vm.dismissError()
    }

    LocalNetworkPermissionEffect(state.server?.baseUrl) {
        vm.refreshHealth()
        vm.refreshModels()
    }

    LifecycleResumeEffect(Unit) {
        vm.refreshHealth()
        onPauseOrDispose { }
    }

    LaunchedEffect(state.loadingModels, state.models.size, state.conversationsLoaded, state.conversations.size) {
        if (!pickerAutoOpened &&
            state.conversationsLoaded &&
            !state.loadingModels &&
            state.models.isNotEmpty() &&
            state.conversations.isEmpty() &&
            state.selectedModelId == null
        ) {
            showModelPicker = true
            pickerAutoOpened = true
        }
    }

    LaunchedEffect(showModelPicker) {
        if (showModelPicker) vm.refreshModels()
    }

    // Isolated haptic collector so streaming chunks never recompose ChatScreen.
    StreamingHapticsEffect(
        liveStreamFlow = vm.liveStream,
        selectedId = state.selectedId,
        enabled = hapticsEnabled && state.isStreaming,
    )

    val topScrolled by remember(listState) {
        derivedStateOf { listState.canScrollBackward }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ChatDrawer(
                isOpen = drawerState.isOpen,
                servers = state.servers,
                server = state.server,
                serverOnline = state.serverOnline,
                conversations = state.conversations,
                selectedId = state.selectedId,
                workingConversationId = state.streamingConversationId,
                onSearchQueryChange = vm::setSearchQuery,
                onSwitchServer = vm::switchServer,
                onNewChat = {
                    vm.newConversation()
                    scope.launch { drawerState.close() }
                },
                onSelectConversation = {
                    vm.selectConversation(it)
                    scope.launch { drawerState.close() }
                },
                onRenameConversation = vm::renameConversation,
                onExportConversation = { conv ->
                    scope.launch {
                        val md = vm.exportMarkdown(conv.id)
                        if (!md.isNullOrBlank()) sharePlainText(context, conv.title, md)
                    }
                },
                onDeleteConversation = vm::deleteConversation,
                onNavigate = {
                    dismissKeyboard()
                    scope.launch { drawerState.close() }
                    onNavigate(it)
                },
            )
        },
    ) {
        // Zero default window insets so topBar (statusBarsPadding) and bottomBar
        // (navigationBarsPadding + imePadding) own edge-to-edge smoothly with no double gaps.
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                KinoChatTopBar(
                    state = state,
                    showDivider = topScrolled && state.messages.isNotEmpty(),
                    onOpenDrawer = {
                        dismissKeyboard()
                        scope.launch { drawerState.open() }
                    },
                    onPickModel = {
                        dismissKeyboard()
                        showModelPicker = true
                    },
                    onOpenSampling = {
                        dismissKeyboard()
                        showSamplerSettings = true
                    },
                    onNewChat = vm::newConversation,
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                val generatingHere = state.isStreaming && state.selectedId == state.streamingConversationId
                ChatInputBar(
                    inputState = draftState,
                    inputFocusable = !drawerOpeningOrOpen && !showModelPicker && !showSamplerSettings,
                    generatingHere = generatingHere,
                    generatingElsewhere = state.isStreaming && !generatingHere,
                    modelSelected = !state.activeModelId.isNullOrBlank(),
                    supportsVision = state.selectedModel?.supportsVision != false,
                    sharedImageUri = pendingSharedImage,
                    onSharedImageConsumed = { pendingSharedImage = null },
                    onSubmit = { text, images, files ->
                        vm.send(text, images, files)
                    },
                    onStop = vm::stop,
                )
            },
        ) { padding ->
            MessageList(
                state = state,
                listState = listState,
                liveStreamFlow = vm.liveStream,
                onDismissKeyboard = ::dismissKeyboard,
                onEdit = { editing = it },
                onRegenerate = vm::regenerate,
                onRetry = vm::retry,
                onSkipThinking = vm::skipThinking,
                onSelectModel = {
                    dismissKeyboard()
                    showModelPicker = true
                },
                onSuggestion = { suggestion ->
                    if (suggestion.prefill) {
                        draftState.setTextAndPlaceCursorAtEnd(suggestion.prompt)
                    } else {
                        dismissKeyboard()
                        vm.send(suggestion.prompt)
                    }
                },
                modifier = Modifier.fillMaxSize().padding(padding),
            )
        }
    }

    if (showModelPicker) {
        ModalModelPicker(
            state = state,
            onDismiss = { showModelPicker = false },
            onSelect = { vm.selectModel(it); showModelPicker = false },
            onRefresh = vm::refreshModels,
        )
    }

    if (showSamplerSettings) {
        SamplerSettingsSheet(
            settings = state.settings,
            customized = state.settingsCustomized,
            modelDefaultsLoaded = state.modelDefaultsLoaded,
            json = container.json,
            onChange = vm::updateSettings,
            onReset = vm::resetSettings,
            onDismiss = { showSamplerSettings = false },
        )
    }

    editing?.let { message ->
        EditMessageDialog(
            original = message,
            onDismiss = { editing = null },
            onConfirm = { text ->
                vm.editMessage(message, text)
                editing = null
            },
        )
    }
}

@Composable
private fun StreamingHapticsEffect(
    liveStreamFlow: StateFlow<LiveStreamState>,
    selectedId: String?,
    enabled: Boolean,
) {
    if (!enabled) return
    val view = LocalView.current
    val lastHaptic = remember { mutableLongStateOf(0L) }
    LaunchedEffect(liveStreamFlow, selectedId) {
        var lastLen = 0
        liveStreamFlow.collect { live ->
            if (live.conversationId == selectedId && live.content.length > lastLen) {
                lastLen = live.content.length
                val now = SystemClock.elapsedRealtime()
                if (now - lastHaptic.longValue >= HAPTIC_MIN_INTERVAL_MS) {
                    lastHaptic.longValue = now
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            } else if (live.content.isEmpty()) {
                lastLen = 0
            }
        }
    }
}

@Composable
private fun KinoChatTopBar(
    state: ChatUiState,
    showDivider: Boolean,
    onOpenDrawer: () -> Unit,
    onPickModel: () -> Unit,
    onOpenSampling: () -> Unit,
    onNewChat: () -> Unit,
) {
    val colors = LocalLlamaColors.current
    val dividerAlpha by animateFloatAsState(if (showDivider) 1f else 0f, tween(180), label = "topBarDiv")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onOpenDrawer, modifier = Modifier.size(42.dp)) {
                Icon(AppIcons.Menu, "Menu", Modifier.size(21.dp))
            }

            // Left-aligned model pill gets full remaining width for long model names.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Surface(
                    onClick = onPickModel,
                    shape = RoundedCornerShape(999.dp),
                    color = colors.elevatedSurface,
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        if (state.pendingModelIds.isNotEmpty()) {
                            CircularProgressIndicator(
                                Modifier.size(10.dp),
                                strokeWidth = 1.6.dp,
                                color = colors.statusOnline,
                            )
                        } else {
                            Spacer(
                                Modifier
                                    .size(7.dp)
                                    .background(
                                        color = when (state.serverOnline) {
                                            true -> colors.statusOnline
                                            false -> MaterialTheme.colorScheme.error
                                            null -> MaterialTheme.colorScheme.outline
                                        },
                                        shape = CircleShape,
                                    ),
                            )
                        }
                        Text(
                            text = state.selectedModel?.displayName
                                ?: state.activeModelId?.substringAfterLast('/')
                                ?: "Select model",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            imageVector = AppIcons.ChevronDown,
                            contentDescription = "Select model",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            IconButton(onClick = onOpenSampling, modifier = Modifier.size(40.dp)) {
                Icon(AppIcons.Sliders, "Sampling settings", Modifier.size(19.dp))
            }
            IconButton(onClick = onNewChat, modifier = Modifier.size(40.dp)) {
                Icon(AppIcons.Plus, "New chat", Modifier.size(21.dp))
            }
        }

        val secondary = state.statusMessage ?: buildSubtitle(state)
        if (secondary.isNotBlank()) {
            Text(
                text = secondary,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = if (state.serverOnline == false) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 52.dp, end = 16.dp, bottom = 6.dp),
            )
        }

        HorizontalDivider(
            color = colors.border,
            modifier = Modifier.graphicsLayer { alpha = dividerAlpha },
        )
    }
}

private fun buildSubtitle(state: ChatUiState): String {
    if (state.serverOnline == false) return "Server offline"
    val telemetry = state.contextTelemetry ?: return ""
    val ctx = telemetry.maxTokens
    val base = if (ctx != null) {
        "${formatCompactTokens(telemetry.usedTokens)} / ${formatCompactTokens(ctx)} ctx"
    } else {
        "${formatCompactTokens(telemetry.usedTokens)} ctx"
    }
    val cache = telemetry.cacheHitPercent
    return if (cache != null && cache > 0) "$base · $cache% cached" else base
}

private fun sharePlainText(context: Context, subject: String, text: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Gentle 80ms floor avoids hammering Android's Vibrator IPC while streaming. */
private const val HAPTIC_MIN_INTERVAL_MS = 80L

private data class Suggestion(
    val title: String,
    val subtitle: String,
    val prompt: String,
    val icon: ImageVector,
    val tool: String? = null,
    val prefill: Boolean = false,
)

private val SUGGESTIONS = listOf(
    Suggestion(
        "Today's tech news", "searched & cited",
        "Search the web for today's most important technology news and give me a short briefing: " +
            "five bullet points, each with its source.",
        AppIcons.Globe,
        WebSearchTool.NAME,
    ),
    Suggestion(
        "Compare flagships", "live web lookup",
        "Search the web and compare the latest iPhone and Pixel flagships: price, camera, battery and " +
            "software support. Finish with which one you'd pick for most people and why.",
        AppIcons.Search,
        WebSearchTool.NAME,
    ),
    Suggestion(
        "Grow \$10,000", "on-device Python",
        "Use Python to show how \$10,000 grows at 7% a year for 30 years, compounded monthly, " +
            "with the balance every 5 years in a table.",
        AppIcons.Terminal,
        PythonTool.NAME,
    ),
    Suggestion(
        "Split a bill", "tax & tip math",
        "Use Python to split a \$187.40 restaurant bill between 4 people with 13% tax and an 18% tip " +
            "on the pre-tax amount. Show each step.",
        AppIcons.Terminal,
        PythonTool.NAME,
    ),
    Suggestion(
        "Packing checklist", "saveable .md file",
        "Create a markdown checklist file called packing-list.md for a 3-day weekend trip, grouped by " +
            "clothes, toiletries, tech and documents.",
        AppIcons.FileText,
        FileTool.NAME,
    ),
    Suggestion(
        "Weekly meal plan", "with shopping list",
        "Plan 5 simple weeknight dinners for two, then create a file called shopping-list.md with every " +
            "ingredient grouped by store section.",
        AppIcons.FileText,
        FileTool.NAME,
    ),
    Suggestion(
        "History rabbit hole", "from Wikipedia",
        "Pick a surprising historical event, look it up on Wikipedia, and tell me the story in under 200 words.",
        AppIcons.Book,
        WikipediaTool.NAME,
    ),
    Suggestion(
        "Explain LLMs", "in plain language",
        "Explain how a large language model like you generates an answer, in plain language, " +
            "in under 200 words, with one everyday analogy.",
        AppIcons.Spark,
    ),
    Suggestion(
        "Debug my code", "paste snippet next",
        "Here's some code with a bug. Find the bug, explain it in one sentence, and show the fix.\n\n",
        AppIcons.Terminal,
        prefill = true,
    ),
)

private fun pickSuggestions(disabledTools: Set<String>): List<Suggestion> {
    val available = SUGGESTIONS.filter { it.tool == null || it.tool !in disabledTools }.shuffled()
    val oneEach = available.distinctBy { it.tool }
    return (oneEach + (available - oneEach.toSet())).take(4)
}

internal sealed interface ChatItem {
    data class User(val message: ChatMessage) : ChatItem
    data class Assistant(val turn: AssistantTurn) : ChatItem
    data class DateMessage(val message: ChatMessage) : ChatItem
}

internal fun groupIntoTurns(messages: List<ChatMessage>): List<ChatItem> {
    val out = ArrayList<ChatItem>()
    var turnKey = -1L
    var buffer = ArrayList<ChatMessage>()

    fun flush() {
        if (buffer.isNotEmpty()) {
            out.add(ChatItem.Assistant(AssistantTurn(id = turnKey, messages = buffer.toList())))
            buffer = ArrayList()
        }
    }

    messages.forEach { message ->
        when (message.role) {
            ChatRole.System -> Unit
            ChatRole.Harness -> {
                flush()
                out.add(ChatItem.DateMessage(message))
            }
            ChatRole.User -> {
                flush()
                turnKey = message.id
                out.add(ChatItem.User(message))
            }
            else -> buffer.add(message)
        }
    }
    flush()
    return out
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageList(
    state: ChatUiState,
    listState: LazyListState,
    liveStreamFlow: StateFlow<LiveStreamState>,
    onDismissKeyboard: () -> Unit,
    onEdit: (ChatMessage) -> Unit,
    onRegenerate: () -> Unit,
    onRetry: () -> Unit,
    onSkipThinking: () -> Unit,
    onSelectModel: () -> Unit,
    onSuggestion: (Suggestion) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val streamingHere = state.isStreaming && state.selectedId == state.streamingConversationId
    val colors = LocalLlamaColors.current
    val imeVisible by rememberUpdatedState(WindowInsets.isImeVisible)

    val toolResults = remember(state.messages) {
        state.messages
            .filter { it.role == ChatRole.Tool && !it.toolCallId.isNullOrBlank() }
            .associateBy { it.toolCallId!! }
    }

    // Top-anchored (`reverseLayout = false`) so scrolling up inside a long streaming
    // reply NEVER shoves text upward under the user's finger as tokens append below.
    val displayItems: List<ChatItem> = remember(state.messages, streamingHere) {
        val grouped = groupIntoTurns(state.messages)
        if (streamingHere && grouped.lastOrNull() !is ChatItem.Assistant) {
            val lastUserId = state.messages.lastOrNull { it.role == ChatRole.User }?.id ?: -1L
            grouped + ChatItem.Assistant(AssistantTurn(id = lastUserId, messages = emptyList()))
        } else {
            grouped
        }
    }

    val copyMessage: (ChatMessage) -> Unit = { message ->
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
            ?.setPrimaryClip(ClipData.newPlainText("message", message.content))
    }

    val shareMessage: (ChatMessage) -> Unit = { message ->
        sharePlainText(context, state.conversation?.title ?: "LocalChat", message.content)
    }

    var pinnedToBottom by remember { mutableStateOf(true) }

    // Switch conversations or send a new user message → re-pin to the bottom.
    val newestUserId = remember(state.messages) { state.messages.lastOrNull { it.role == ChatRole.User }?.id }
    LaunchedEffect(state.selectedId) {
        pinnedToBottom = true
        val count = listState.layoutInfo.totalItemsCount
        if (count > 0) listState.scrollToItem(count - 1)
    }
    LaunchedEffect(newestUserId) {
        if (newestUserId != null) {
            pinnedToBottom = true
            val count = listState.layoutInfo.totalItemsCount
            if (count > 0) listState.animateScrollToItem(count - 1)
        }
    }

    // When a user drag/fling finishes at the bottom, automatically re-pin.
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling && !listState.canScrollForward) {
                pinnedToBottom = true
            }
        }
    }

    // Smooth 120fps auto-follow via `scrollBy(overflowPx)`: reacts seamlessly to
    // new tokens, async markdown height changes, work log resizes, AND IME opening —
    // and stops instantaneously the millisecond the user drags upward.
    LaunchedEffect(listState, pinnedToBottom) {
        if (!pinnedToBottom) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val last = info.visibleItemsInfo.lastOrNull()
            when {
                total == 0 || last == null -> 0
                last.index < total - 1 -> Int.MAX_VALUE
                else -> (last.offset + last.size) - info.viewportEndOffset
            }
        }.collect { overflowPx ->
            if (overflowPx > 0 && !listState.isScrollInProgress && pinnedToBottom) {
                if (overflowPx == Int.MAX_VALUE) {
                    val lastIdx = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                    listState.scrollToItem(lastIdx)
                } else {
                    listState.scrollBy(overflowPx.toFloat())
                }
            }
        }
    }

    // Immediate unpin on upward user scroll + dismiss IME at most ONCE when open.
    val scrollObserver = remember(onDismissKeyboard) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (available.y > 0f && pinnedToBottom) {
                        pinnedToBottom = false
                    }
                    if (imeVisible && kotlin.math.abs(available.y) > 8f) {
                        onDismissKeyboard()
                    }
                }
                return Offset.Zero
            }
        }
    }

    val isScrolling by remember(listState) {
        derivedStateOf { listState.isScrollInProgress }
    }
    val showJumpButton by remember(listState) {
        derivedStateOf { !pinnedToBottom && listState.canScrollForward }
    }

    val isEmpty = state.messages.isEmpty() && !streamingHere

    Crossfade(
        targetState = isEmpty,
        animationSpec = tween(180),
        modifier = modifier,
        label = "chatEmptyCrossfade",
    ) { empty ->
        if (empty) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    BrandEmblem(size = 54.dp)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = if (state.activeModelId == null) "Pick a model to start" else "What are we working on?",
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when {
                            state.models.isEmpty() && !state.loadingModels -> "No models reported by ${state.server?.name ?: "server"}."
                            state.activeModelId == null -> "Tap below to choose a model on ${state.server?.name ?: "your server"}."
                            else -> "${state.server?.name ?: "Connected"} · ${state.selectedModel?.displayName ?: state.activeModelId}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (state.activeModelId == null && state.models.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = onSelectModel) { Text("Select a model") }
                    }
                    Spacer(Modifier.height(26.dp))
                    val suggestions = remember(state.selectedId, state.disabledTools) {
                        pickSuggestions(state.disabledTools)
                    }
                    val canSendSuggestion = !state.activeModelId.isNullOrBlank() && !state.isStreaming
                    suggestions.chunked(2).forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).height(IntrinsicSize.Min),
                        ) {
                            row.forEach { suggestion ->
                                SuggestionCard(
                                    suggestion = suggestion,
                                    enabled = suggestion.prefill || canSendSuggestion,
                                    onClick = { onSuggestion(suggestion) },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollObserver),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 12.dp),
                ) {
                    itemsIndexed(
                        items = displayItems,
                        key = { _, item ->
                            when (item) {
                                is ChatItem.User -> "u${item.message.id}"
                                is ChatItem.Assistant -> "t${item.turn.id}"
                                is ChatItem.DateMessage -> "d${item.message.id}"
                            }
                        },
                    ) { index, item ->
                        when (item) {
                            is ChatItem.User -> UserBubble(
                                message = item.message,
                                onCopy = { copyMessage(item.message) },
                                onEdit = { onEdit(item.message) },
                            )

                            is ChatItem.DateMessage -> DateMessageRow(message = item.message)

                            is ChatItem.Assistant -> {
                                val isLatest = index == displayItems.lastIndex
                                AssistantTurnView(
                                    turn = item.turn,
                                    toolResults = toolResults,
                                    isStreaming = isLatest && streamingHere,
                                    liveStreamFlow = liveStreamFlow,
                                    freezeLiveUpdates = isLatest && streamingHere && isScrolling,
                                    onSkipThinking = onSkipThinking,
                                    canRegenerate = isLatest && !state.isStreaming,
                                    onCopy = copyMessage,
                                    onShare = shareMessage,
                                    onRegenerate = onRegenerate,
                                    onRetry = onRetry,
                                )
                            }
                        }
                    }

                    if (state.serverOnline == false) {
                        item(key = "offline-banner") {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text(
                                    text = "Cannot reach ${state.server?.normalizedBaseUrl}. Check the endpoint in Servers.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }

                    item(key = "bottom-anchor") { Spacer(Modifier.fillMaxWidth().height(1.dp)) }
                }

                AnimatedVisibility(
                    visible = showJumpButton,
                    enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.85f),
                    exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.85f),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                ) {
                    SmallFloatingActionButton(
                        onClick = {
                            pinnedToBottom = true
                            scope.launch {
                                val lastIdx = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                                listState.animateScrollToItem(lastIdx)
                            }
                        },
                        shape = CircleShape,
                        containerColor = colors.elevatedSurface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
                        modifier = Modifier.border(1.dp, colors.borderStrong, CircleShape),
                    ) {
                        Icon(AppIcons.ArrowDown, "Jump to latest", Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionCard(
    suggestion: Suggestion,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalLlamaColors.current
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = colors.elevatedSurface,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = suggestion.icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (enabled) colors.statusOnline else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column {
                Text(
                    text = suggestion.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = suggestion.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModalModelPicker(
    state: ChatUiState,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocalLlamaColors.current.elevatedSurface,
    ) {
        ModelPickerList(
            models = state.models,
            selectedId = state.activeModelId,
            loading = state.loadingModels,
            error = state.modelsError,
            onSelect = onSelect,
            onRefresh = onRefresh,
            pendingIds = state.pendingModelIds,
            hiddenIds = state.server?.hiddenModels?.toSet().orEmpty(),
        )
    }
}
