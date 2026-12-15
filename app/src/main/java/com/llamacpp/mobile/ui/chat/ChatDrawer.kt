package com.llamacpp.mobile.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.llamacpp.mobile.domain.model.Conversation
import com.llamacpp.mobile.domain.model.ServerConfig
import com.llamacpp.mobile.ui.components.AppIcons
import com.llamacpp.mobile.ui.components.BrandEmblem
import com.llamacpp.mobile.ui.navigation.Routes
import com.llamacpp.mobile.ui.theme.LocalLlamaColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatDrawer(
    isOpen: Boolean,
    servers: List<ServerConfig>,
    server: ServerConfig?,
    serverOnline: Boolean?,
    conversations: List<Conversation>,
    selectedId: String?,
    workingConversationId: String?,
    onSearchQueryChange: (String) -> Unit,
    onSwitchServer: (String) -> Unit,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onRenameConversation: (String, String) -> Unit,
    onExportConversation: (Conversation) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onNavigate: (String) -> Unit,
) {
    var serverMenuOpen by remember { mutableStateOf(false) }
    var pendingRename by remember { mutableStateOf<Conversation?>(null) }
    var pendingDelete by remember { mutableStateOf<Conversation?>(null) }

    val searchState = rememberTextFieldState()
    val searchFocusRequester = remember { FocusRequester() }
    var searchActive by remember { mutableStateOf(false) }
    val latestOnSearch by rememberUpdatedState(onSearchQueryChange)
    LaunchedEffect(searchState) {
        snapshotFlow { searchState.text.toString() }.collect { latestOnSearch(it) }
    }
    LaunchedEffect(isOpen) {
        if (!isOpen) {
            searchActive = false
            serverMenuOpen = false
            if (searchState.text.isNotEmpty()) {
                searchState.clearText()
                latestOnSearch("")
            }
        }
    }
    LaunchedEffect(searchActive) {
        if (searchActive) searchFocusRequester.requestFocus()
    }
    val query = searchState.text.toString()

    val sections = remember(conversations, query) {
        if (query.isNotBlank()) {
            if (conversations.isEmpty()) emptyList() else listOf("Matches" to conversations)
        } else {
            groupByRecency(conversations)
        }
    }
    val colors = LocalLlamaColors.current

    ModalDrawerSheet(
        drawerContainerColor = colors.sidebar,
        drawerContentColor = colors.sidebarForeground,
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BrandEmblem(size = 30.dp)
                Text(
                    text = "LocalChat",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = onNewChat,
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(AppIcons.Plus, null, Modifier.size(14.dp))
                        Text("New", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // 1-tap expandable Server Switcher
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.elevatedSurface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { serverMenuOpen = !serverMenuOpen }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Spacer(
                            Modifier
                                .size(8.dp)
                                .background(
                                    color = when (serverOnline) {
                                        true -> colors.statusOnline
                                        false -> MaterialTheme.colorScheme.error
                                        null -> MaterialTheme.colorScheme.outline
                                    },
                                    shape = CircleShape,
                                ),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = server?.name ?: "No server",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = server?.normalizedBaseUrl?.ifBlank { "Tap to configure" } ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val rot by animateFloatAsState(if (serverMenuOpen) 180f else 0f, label = "srvChev")
                        Icon(
                            AppIcons.ChevronDown,
                            contentDescription = "Switch server",
                            modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = rot },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    AnimatedVisibility(visible = serverMenuOpen) {
                        Column(Modifier.fillMaxWidth()) {
                            HorizontalDivider(color = colors.border)
                            servers.forEach { item ->
                                val isActive = item.id == server?.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            serverMenuOpen = false
                                            onSwitchServer(item.id)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isActive) AppIcons.Check else AppIcons.Server,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = if (isActive) colors.statusOnline else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            HorizontalDivider(color = colors.border)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        serverMenuOpen = false
                                        onNavigate(Routes.SERVERS)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(AppIcons.Plus, null, Modifier.size(14.dp), tint = colors.statusOnline)
                                Text(
                                    text = "Manage servers",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.statusOnline,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Full-text search pill: only mounts a focusable BasicTextField once tapped,
            // so opening the drawer can never accidentally auto-focus search and pop the IME.
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.elevatedSurface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !searchActive) { searchActive = true },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        AppIcons.Search,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(Modifier.weight(1f)) {
                        if (searchActive) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "Search chats & messages",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            BasicTextField(
                                state = searchState,
                                lineLimits = TextFieldLineLimits.SingleLine,
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(colors.statusOnline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(searchFocusRequester),
                            )
                        } else {
                            Text(
                                text = query.ifEmpty { "Search chats & messages" },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (query.isEmpty()) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (query.isNotEmpty()) {
                        Icon(
                            AppIcons.Close,
                            contentDescription = "Clear search",
                            modifier = Modifier
                                .size(15.dp)
                                .clickable {
                                    searchState.clearText()
                                    searchActive = false
                                },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = colors.border)

        LazyColumn(Modifier.weight(1f).padding(vertical = 4.dp)) {
            if (sections.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = if (query.isBlank()) "No conversations yet" else "No matching messages",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    )
                }
            }
            sections.forEach { (header, group) ->
                item(key = "header-$header") {
                    Text(
                        text = header.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
                    )
                }
                items(group, key = { it.id }) { conversation ->
                    ConversationRow(
                        conversation = conversation,
                        selected = conversation.id == selectedId,
                        working = conversation.id == workingConversationId,
                        onClick = { onSelectConversation(conversation.id) },
                        onRename = { pendingRename = conversation },
                        onExport = { onExportConversation(conversation) },
                        onDelete = { pendingDelete = conversation },
                    )
                }
            }
        }

        HorizontalDivider(color = colors.border)

        // Clean native list rows (no clunky boxed buttons)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            DrawerNavRow("Tools", AppIcons.Wrench) { onNavigate(Routes.TOOLS) }
            DrawerNavRow("Server info", AppIcons.Activity) { onNavigate(Routes.SERVER_INFO) }
            DrawerNavRow("Settings", AppIcons.Settings) { onNavigate(Routes.SETTINGS) }
        }
    }

    pendingRename?.let { conversation ->
        RenameConversationDialog(
            initialTitle = conversation.title,
            onDismiss = { pendingRename = null },
            onConfirm = { newTitle ->
                onRenameConversation(conversation.id, newTitle)
                pendingRename = null
            },
        )
    }

    pendingDelete?.let { conversation ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete conversation?") },
            text = { Text("\"${conversation.title}\" and its messages will be permanently deleted.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteConversation(conversation.id)
                        pendingDelete = null
                    },
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun DrawerNavRow(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun RenameConversationDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename conversation") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(title.trim()) },
                enabled = title.isNotBlank(),
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: Conversation,
    selected: Boolean,
    working: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val colors = LocalLlamaColors.current
    Box {
        Surface(
            color = if (selected) colors.elevatedSurface else Color.Transparent,
            contentColor = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(12.dp),
            border = if (selected) BorderStroke(1.dp, colors.border) else null,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp)
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(onClick = onClick, onLongClick = { menu = true }),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (selected) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .height(16.dp)
                            .clip(CircleShape)
                            .background(colors.statusOnline),
                    )
                }
                Text(
                    text = conversation.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (working) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 1.8.dp,
                        color = colors.statusOnline,
                    )
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("Rename") },
                leadingIcon = { Icon(AppIcons.Edit, null, Modifier.size(17.dp)) },
                onClick = { menu = false; onRename() },
            )
            DropdownMenuItem(
                text = { Text("Export Markdown") },
                leadingIcon = { Icon(AppIcons.Share, null, Modifier.size(17.dp)) },
                onClick = { menu = false; onExport() },
            )
            DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(AppIcons.Trash, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.error) },
                onClick = { menu = false; onDelete() },
            )
        }
    }
}

private fun groupByRecency(conversations: List<Conversation>): List<Pair<String, List<Conversation>>> {
    if (conversations.isEmpty()) return emptyList()
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val yesterday = today.minusDays(1)
    val weekAgo = today.minusDays(7)

    val buckets = linkedMapOf<String, MutableList<Conversation>>()
    conversations.forEach { conv ->
        val date = Instant.ofEpochMilli(conv.updatedAt).atZone(zone).toLocalDate()
        val label = when {
            !date.isBefore(today) -> "Today"
            !date.isBefore(yesterday) -> "Yesterday"
            !date.isBefore(weekAgo) -> "Previous 7 days"
            else -> "Older"
        }
        buckets.getOrPut(label) { ArrayList() }.add(conv)
    }
    return buckets.entries.map { it.key to it.value }
}
