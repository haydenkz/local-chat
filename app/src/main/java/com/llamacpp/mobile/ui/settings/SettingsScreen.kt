package com.llamacpp.mobile.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.llamacpp.mobile.BuildConfig
import com.llamacpp.mobile.di.AppContainer
import com.llamacpp.mobile.domain.model.ThemeMode
import com.llamacpp.mobile.ui.appVmFactory
import com.llamacpp.mobile.ui.components.AppIcons
import com.llamacpp.mobile.ui.components.LabeledSwitch
import com.llamacpp.mobile.ui.components.LabeledValue
import com.llamacpp.mobile.ui.components.SectionCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onManageServers: () -> Unit,
    onOpenTools: () -> Unit,
) {
    val vm: SettingsViewModel = viewModel(
        factory = appVmFactory(container) { SettingsViewModel(it.settingsRepository, it.serverRepository) },
    )
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val active by vm.active.collectAsStateWithLifecycle()
    val hapticsEnabled by vm.hapticsEnabled.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.Back, "Back", Modifier.size(20.dp))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionCard(title = "Appearance") {
                Text("Theme", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { vm.setTheme(mode) },
                            label = { Text(mode.name) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(title = "Feedback") {
                LabeledSwitch(
                    title = "Haptics while generating",
                    description = "Subtle tick as tokens stream in.",
                    checked = hapticsEnabled,
                    onCheckedChange = vm::setHaptics,
                )
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(title = "Tools") {
                Text(
                    text = "Web search (DuckDuckGo or SearXNG), webpage reader, weather, Wikipedia, calculator, date & time, on-device Python, and file creation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onOpenTools, modifier = Modifier.fillMaxWidth()) {
                    Text("Manage tools")
                }
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(title = "Active server") {
                LabeledValue("Name", active?.name ?: "—")
                LabeledValue("Base URL", active?.normalizedBaseUrl?.ifBlank { "—" } ?: "—")
                LabeledValue("API key", if (active?.apiKey.isNullOrBlank()) "none" else "encrypted")
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onManageServers, modifier = Modifier.fillMaxWidth()) {
                    Text("Manage servers")
                }
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(title = "About") {
                LabeledValue("App", "LocalChat")
                LabeledValue("Version", BuildConfig.VERSION_NAME)
                LabeledValue("API", "OpenAI-compatible")
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = vm::rerunOnboarding, modifier = Modifier.fillMaxWidth()) {
                    Text("Run setup again")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
