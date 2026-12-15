package com.llamacpp.mobile.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.llamacpp.mobile.domain.model.LlamaModel
import com.llamacpp.mobile.ui.components.AppIcons
import com.llamacpp.mobile.ui.components.InfoChip
import com.llamacpp.mobile.ui.theme.LocalLlamaColors
import com.llamacpp.mobile.ui.util.formatBytes
import com.llamacpp.mobile.ui.util.formatParams
import com.llamacpp.mobile.ui.util.formatTokens

@Composable
fun ModelPickerList(
    models: List<LlamaModel>,
    selectedId: String?,
    loading: Boolean,
    error: String? = null,
    onSelect: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    pendingIds: Set<String> = emptySet(),
    hiddenIds: Set<String> = emptySet(),
) {
    val filterState = rememberTextFieldState()
    val filter = filterState.text.toString()
    val visible = remember(models, hiddenIds) { models.filterNot { it.id in hiddenIds } }
    val shown = remember(visible, filter) {
        if (filter.isBlank()) visible
        else visible.filter {
            it.displayName.contains(filter.trim(), ignoreCase = true) ||
                it.id.contains(filter.trim(), ignoreCase = true)
        }
    }
    val colors = LocalLlamaColors.current

    Column(modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Models",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (loading) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.statusOnline)
            }
            IconButton(onClick = onRefresh) {
                Icon(AppIcons.Refresh, "Refresh models", Modifier.size(18.dp))
            }
        }

        if (visible.size > 5) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(AppIcons.Search, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(Modifier.weight(1f)) {
                        if (filter.isEmpty()) {
                            Text("Filter ${visible.size} models…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        BasicTextField(
                            state = filterState,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(colors.statusOnline),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (filter.isNotEmpty()) {
                        Icon(
                            AppIcons.Close,
                            contentDescription = "Clear filter",
                            modifier = Modifier.size(15.dp).clickable { filterState.clearText() },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        when {
            loading && visible.isEmpty() -> {
                Row(
                    Modifier.fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "Loading models…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            shown.isEmpty() -> {
                val failed = error != null
                Text(
                    text = when {
                        failed -> "Could not load models: $error"
                        filter.isNotBlank() -> "No models match \"$filter\"."
                        models.isEmpty() -> "No models available."
                        else -> "All models are hidden. Manage them in Servers → edit this server."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            }

            else -> {
                LazyColumn(Modifier.heightIn(max = 460.dp).padding(horizontal = 12.dp)) {
                    items(shown, key = { it.id }) { model ->
                        ModelRow(
                            model = model,
                            selected = model.id == selectedId,
                            pending = model.id in pendingIds,
                            onSelect = { onSelect(model.id) },
                        )
                    }
                }
            }
        }

        if (hiddenIds.isNotEmpty() && visible.isNotEmpty()) {
            Text(
                text = "${hiddenIds.size} hidden · manage in Servers",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelRow(
    model: LlamaModel,
    selected: Boolean,
    pending: Boolean,
    onSelect: () -> Unit,
) {
    val colors = LocalLlamaColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.surfaceContainer else androidx.compose.ui.graphics.Color.Transparent,
        border = if (selected) BorderStroke(1.dp, colors.borderStrong) else null,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onSelect),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusDot(loaded = model.isLoaded || model.status == null, loading = model.isLoading || pending)

            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = model.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (selected) {
                        Icon(
                            AppIcons.Check,
                            contentDescription = "Selected",
                            tint = colors.statusOnline,
                            modifier = Modifier.padding(start = 6.dp).size(16.dp),
                        )
                    }
                }
                Spacer(Modifier.size(5.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    InfoChip(
                        text = when {
                            pending -> "loading…"
                            model.isLoaded -> "loaded"
                            model.isLoading -> "loading"
                            model.status == null -> "ready"
                            else -> model.status
                        },
                        accent = model.isLoaded,
                    )
                    model.meta?.ftype?.let { InfoChip(it) }
                    model.meta?.sizeBytes?.let { InfoChip(formatBytes(it)) }
                    model.meta?.nParams?.let { InfoChip("${formatParams(it)} params") }
                    model.meta?.nCtx?.let { InfoChip("ctx ${formatTokens(it)}") }
                    if (model.modalitiesKnown && model.supportsVision) InfoChip("vision")
                }
            }

            if (pending || model.isLoading) {
                CircularProgressIndicator(
                    Modifier.padding(start = 12.dp).size(18.dp),
                    strokeWidth = 2.dp,
                    color = colors.statusOnline,
                )
            }
        }
    }
}

@Composable
private fun StatusDot(loaded: Boolean, loading: Boolean) {
    val color = when {
        loading -> MaterialTheme.colorScheme.primary
        loaded -> LocalLlamaColors.current.statusOnline
        else -> MaterialTheme.colorScheme.outline
    }
    Spacer(Modifier.size(8.dp).background(color = color, shape = CircleShape))
}
