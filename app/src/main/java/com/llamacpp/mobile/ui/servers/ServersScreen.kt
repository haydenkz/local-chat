package com.llamacpp.mobile.ui.servers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.llamacpp.mobile.di.AppContainer
import com.llamacpp.mobile.domain.model.ServerConfig
import com.llamacpp.mobile.domain.model.ServerHealth
import com.llamacpp.mobile.ui.appVmFactory
import com.llamacpp.mobile.ui.components.AppIcons
import com.llamacpp.mobile.ui.components.InfoChip
import com.llamacpp.mobile.ui.components.rememberLocalNetworkGate
import com.llamacpp.mobile.ui.theme.LocalLlamaColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServersScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onEdit: (String?) -> Unit,
) {
    val vm: ServersViewModel = viewModel(
        factory = appVmFactory(container) { ServersViewModel(it.serverRepository, it.api) },
    )
    val servers by vm.servers.collectAsStateWithLifecycle()
    val active by vm.active.collectAsStateWithLifecycle()
    val health by vm.health.collectAsStateWithLifecycle()
    val testing by vm.testing.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<ServerConfig?>(null) }
    val localNetworkGate = rememberLocalNetworkGate()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Servers") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.Back, "Back", Modifier.size(20.dp))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onEdit(null) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(AppIcons.Plus, "Add server", Modifier.size(22.dp))
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(servers, key = { it.id }) { server ->
                ServerCard(
                    server = server,
                    isActive = server.id == active?.id,
                    health = health[server.id],
                    testing = server.id in testing,
                    onSetActive = { vm.setActive(server.id) },
                    onTest = { localNetworkGate(server.baseUrl) { vm.test(server) } },
                    onEdit = { onEdit(server.id) },
                    onDelete = { pendingDelete = server },
                )
            }
        }
    }

    pendingDelete?.let { server ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete server?") },
            text = { Text("\"${server.name}\" will be removed from this app. Its chats stay in the local database.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.delete(server.id)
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
private fun ServerCard(
    server: ServerConfig,
    isActive: Boolean,
    health: ServerHealth?,
    testing: Boolean,
    onSetActive: () -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalLlamaColors.current
    Card(
        onClick = onSetActive,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.elevatedSurface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isActive) colors.statusOnline.copy(alpha = 0.5f) else colors.border,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = server.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isActive) {
                    Icon(
                        AppIcons.CheckCircle,
                        contentDescription = "Active",
                        tint = colors.statusOnline,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.size(4.dp))
            Text(
                text = server.normalizedBaseUrl.ifBlank { "(no URL configured)" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (health != null && !health.ok && !health.message.isNullOrBlank()) {
                Spacer(Modifier.size(4.dp))
                Text(
                    text = health.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.size(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isActive) InfoChip("active", accent = true)
                when (health?.ok) {
                    true -> InfoChip("online", accent = true)
                    false -> InfoChip("offline")
                    null -> InfoChip("not tested")
                }
                if (!server.apiKey.isNullOrBlank()) InfoChip("encrypted key")
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onTest, enabled = !testing && server.baseUrl.isNotBlank(), modifier = Modifier.size(34.dp)) {
                    if (testing) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(AppIcons.Activity, "Test connection", Modifier.size(17.dp))
                    }
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                    Icon(AppIcons.Edit, "Edit", Modifier.size(17.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(AppIcons.Trash, "Delete", Modifier.size(17.dp))
                }
            }
        }
    }
}
