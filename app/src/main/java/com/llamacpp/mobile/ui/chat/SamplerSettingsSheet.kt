package com.llamacpp.mobile.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.llamacpp.mobile.domain.model.SamplerSettings
import com.llamacpp.mobile.domain.model.jsonSchemaError
import com.llamacpp.mobile.ui.components.AppIcons
import com.llamacpp.mobile.ui.components.LabeledSwitch
import com.llamacpp.mobile.ui.components.SamplerSlider
import com.llamacpp.mobile.ui.theme.LocalLlamaColors
import kotlinx.serialization.json.Json

private val EFFORT_LEVELS = listOf(
    "" to "Default",
    "low" to "Low",
    "medium" to "Medium",
    "high" to "High",
)

private val SYSTEM_PRESETS = listOf(
    "Default" to "",
    "Concise" to "Be direct, accurate, and concise. Skip filler and preamble.",
    "Coder" to "You are a senior software engineer. Give clean, idiomatic code and terse explanations. Highlight edge cases and trade-offs.",
    "Researcher" to "Verify claims carefully using tools when needed. Cite sources and distinguish facts from uncertainty.",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SamplerSettingsSheet(
    settings: SamplerSettings,
    customized: Boolean,
    modelDefaultsLoaded: Boolean,
    json: Json,
    onChange: (SamplerSettings) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var seedText by rememberSaveable { mutableStateOf(settings.seed.toString()) }
    var stopText by rememberSaveable { mutableStateOf(settings.stop.joinToString("\n")) }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(settings.seed) {
        val parsed = seedText.trim().toIntOrNull() ?: if (seedText.isBlank()) -1 else null
        if (parsed != settings.seed) seedText = settings.seed.toString()
    }
    LaunchedEffect(settings.stop) {
        val current = stopText.split("\n").filter { it.isNotEmpty() }
        if (current != settings.stop) stopText = settings.stop.joinToString("\n")
    }

    val schemaError = remember(settings.jsonSchema) { jsonSchemaError(settings.jsonSchema, json) }
    val colors = LocalLlamaColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.elevatedSurface,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Sampling & prompt", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = when {
                                customized -> "Customized for this model"
                                modelDefaultsLoaded -> "Loaded live from model (/props)"
                                else -> "Using server defaults (adjust to override)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (customized) {
                        TextButton(onClick = onReset) { Text("Reset") }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            item {
                Text("System prompt", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                ) {
                    SYSTEM_PRESETS.forEach { (label, preset) ->
                        FilterChip(
                            selected = settings.systemPrompt.trim() == preset,
                            onClick = { onChange(settings.copy(systemPrompt = preset)) },
                            label = { Text(label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = settings.systemPrompt,
                    onValueChange = { onChange(settings.copy(systemPrompt = it)) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    minLines = 2,
                    maxLines = 5,
                    placeholder = { Text("Optional instructions for the model…") },
                )
                Spacer(Modifier.height(4.dp))
            }

            item {
                LabeledSwitch(
                    title = "Reasoning / thinking",
                    description = "Allow reasoning models to think before answering.",
                    checked = settings.reasoning,
                    onCheckedChange = { onChange(settings.copy(reasoning = it)) },
                )
            }
            if (settings.reasoning) {
                item {
                    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        Text(
                            text = "Reasoning effort",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EFFORT_LEVELS.forEach { (wire, label) ->
                                FilterChip(
                                    selected = settings.reasoningEffort == wire,
                                    onClick = { onChange(settings.copy(reasoningEffort = wire)) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
            }

            item {
                HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 8.dp))
                SamplerSlider(
                    title = "Temperature",
                    value = settings.temperature,
                    valueRange = 0f..2f,
                    onChange = { onChange(settings.copy(temperature = it)) },
                )
            }

            item {
                MaxTokensSlider(
                    value = settings.maxTokens,
                    onChange = { onChange(settings.copy(maxTokens = it)) },
                )
            }

            item {
                Spacer(Modifier.height(4.dp))
                val rot by animateFloatAsState(if (showAdvanced) 180f else 0f, label = "advChev")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showAdvanced = !showAdvanced }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Advanced samplers & schema",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = AppIcons.ChevronDown,
                        contentDescription = if (showAdvanced) "Collapse" else "Expand",
                        modifier = Modifier.size(17.dp).graphicsLayer { rotationZ = rot },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                AnimatedVisibility(visible = showAdvanced) {
                    Column(Modifier.fillMaxWidth()) {
                        SamplerSlider(
                            title = "Top P",
                            value = settings.topP,
                            valueRange = 0f..1f,
                            onChange = { onChange(settings.copy(topP = it)) },
                        )
                        SamplerSlider(
                            title = "Top K",
                            value = settings.topK.toFloat(),
                            valueRange = 0f..200f,
                            steps = 199,
                            onChange = { onChange(settings.copy(topK = it.toInt())) },
                        )
                        SamplerSlider(
                            title = "Min P",
                            value = settings.minP,
                            valueRange = 0f..1f,
                            onChange = { onChange(settings.copy(minP = it)) },
                        )
                        SamplerSlider(
                            title = "Repeat penalty",
                            value = settings.repeatPenalty,
                            valueRange = 1f..2f,
                            onChange = { onChange(settings.copy(repeatPenalty = it)) },
                        )
                        SamplerSlider(
                            title = "Presence penalty",
                            value = settings.presencePenalty,
                            valueRange = -2f..2f,
                            onChange = { onChange(settings.copy(presencePenalty = it)) },
                        )
                        SamplerSlider(
                            title = "Frequency penalty",
                            value = settings.frequencyPenalty,
                            valueRange = -2f..2f,
                            onChange = { onChange(settings.copy(frequencyPenalty = it)) },
                        )
                        OutlinedTextField(
                            value = seedText,
                            onValueChange = { raw ->
                                seedText = raw
                                val parsed = raw.trim().toIntOrNull() ?: if (raw.isBlank()) -1 else return@OutlinedTextField
                                if (parsed != settings.seed) onChange(settings.copy(seed = parsed))
                            },
                            label = { Text("Seed (-1 = random)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = stopText,
                            onValueChange = { raw ->
                                stopText = raw
                                val sequences = raw.split("\n").filter { it.isNotEmpty() }
                                if (sequences != settings.stop) onChange(settings.copy(stop = sequences))
                            },
                            label = { Text("Stop sequences (one per line)") },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            minLines = 1,
                            maxLines = 4,
                        )
                        LabeledSwitch(
                            title = "Cache prompt",
                            description = "Reuse the KV cache between turns (llama.cpp).",
                            checked = settings.cachePrompt,
                            onCheckedChange = { onChange(settings.copy(cachePrompt = it)) },
                        )
                        OutlinedTextField(
                            value = settings.jsonSchema,
                            onValueChange = { onChange(settings.copy(jsonSchema = it)) },
                            label = { Text("JSON schema (optional response format)") },
                            isError = schemaError != null,
                            supportingText = when {
                                schemaError != null -> ({ Text(schemaError) })
                                settings.jsonSchema.isNotBlank() -> ({ Text("Enforced via response_format") })
                                else -> null
                            },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            minLines = 2,
                            maxLines = 8,
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(40.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaxTokensSlider(
    value: Int,
    onChange: (Int) -> Unit,
) {
    val clamped = value.toFloat().coerceIn(0f, 32768f)
    val sliderState = rememberSliderState(clamped, 0, 0f..32768f)
    LaunchedEffect(clamped) {
        if (sliderState.value != clamped) sliderState.value = clamped
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Max tokens",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (value <= 0) "Auto" else value.toString(),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            state = sliderState,
            onValueChange = { raw ->
                sliderState.value = raw
                // Snap cleanly to 0 (Auto) or multiples of 256 so the slider is easy to set precisely.
                val snapped = if (raw < 128f) 0 else (kotlin.math.round(raw / 256f).toInt() * 256).coerceAtLeast(256)
                onChange(snapped)
            },
        )
    }
}
