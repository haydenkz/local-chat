package com.llamacpp.mobile.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.llamacpp.mobile.di.AppContainer
import com.llamacpp.mobile.ui.appVmFactory
import com.llamacpp.mobile.ui.components.AppIcons
import com.llamacpp.mobile.ui.components.LabeledSwitch
import com.llamacpp.mobile.ui.components.SectionCard
import com.llamacpp.mobile.ui.components.rememberLocalNetworkGate
import com.llamacpp.mobile.ui.theme.LocalLlamaColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val vm: ToolsViewModel = viewModel(
        factory = appVmFactory(container) {
            ToolsViewModel(it.toolRegistry, it.pythonTool, it.webSearchTool, it.settingsRepository, it.appScope)
        },
    )
    val disabled by vm.disabled.collectAsStateWithLifecycle()
    val pythonTest by vm.pythonTest.collectAsStateWithLifecycle()
    val searxngUrl by vm.searxngUrl.collectAsStateWithLifecycle()
    val searxngError by vm.searxngError.collectAsStateWithLifecycle()
    val searxngTest by vm.searxngTest.collectAsStateWithLifecycle()
    val localNetworkGate = rememberLocalNetworkGate()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Tools") },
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            SectionCard(title = "On-device Python") {
                Text(
                    text = "Runs CPython 3.14 directly on this device inside an isolated :python process " +
                        "with a 5-second timeout and no network access — zero server setup required.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                ToolCheckRow(
                    buttonLabel = "Test runtime",
                    enabled = !pythonTest.testing,
                    state = pythonTest,
                    onTest = vm::testPython,
                )
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(title = "Web search backend") {
                Text(
                    text = "Uses DuckDuckGo by default (with automatic Lite fallback). " +
                        "Optionally point at your own SearXNG instance with JSON format enabled for faster, CAPTCHA-free results.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = searxngUrl,
                    onValueChange = vm::setSearxngUrl,
                    label = { Text("SearXNG URL (optional)") },
                    placeholder = { Text("http://<your-server>:8888") },
                    isError = searxngError != null,
                    supportingText = searxngError?.let { err -> { Text(err) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                if (searxngUrl.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    ToolCheckRow(
                        buttonLabel = "Test SearXNG",
                        enabled = !searxngTest.testing && searxngError == null,
                        state = searxngTest,
                        onTest = { localNetworkGate(searxngUrl, vm::testSearxng) },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(title = "Available tools") {
                Text(
                    text = "Tools run concurrently when a model requests multiple calls. " +
                        "Toggle individual tools on or off below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                vm.tools.forEach { tool ->
                    LabeledSwitch(
                        title = tool.displayName,
                        description = tool.description,
                        checked = tool.name !in disabled,
                        onCheckedChange = { vm.setEnabled(tool.name, it) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ToolCheckRow(
    buttonLabel: String,
    enabled: Boolean,
    state: ToolCheckState,
    onTest: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = onTest, enabled = enabled) { Text(buttonLabel) }
        Spacer(Modifier.width(12.dp))
        if (state.testing) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        }
        state.ok?.let { ok ->
            val tint = if (ok) LocalLlamaColors.current.statusOnline else MaterialTheme.colorScheme.error
            Icon(
                imageVector = if (ok) AppIcons.CheckCircle else AppIcons.AlertCircle,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = state.message.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = tint,
            )
        }
    }
}
