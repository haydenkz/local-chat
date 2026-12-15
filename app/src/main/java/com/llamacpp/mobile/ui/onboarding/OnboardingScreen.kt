package com.llamacpp.mobile.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.llamacpp.mobile.di.AppContainer
import com.llamacpp.mobile.ui.appVmFactory
import com.llamacpp.mobile.ui.chat.ModelPickerList
import com.llamacpp.mobile.ui.components.AppIcons
import com.llamacpp.mobile.ui.components.BrandEmblem
import com.llamacpp.mobile.ui.components.SecretTextField
import com.llamacpp.mobile.ui.components.rememberLocalNetworkGate
import com.llamacpp.mobile.ui.theme.LocalLlamaColors

private data class EndpointPreset(val label: String, val name: String, val url: String)

private val ENDPOINT_PRESETS = listOf(
    EndpointPreset("llama.cpp", "llama-server", "http://192.168.1.100:8080"),
    EndpointPreset("Ollama", "Ollama", "http://192.168.1.100:11434/v1"),
    EndpointPreset("LM Studio", "LM Studio", "http://192.168.1.100:1234/v1"),
    EndpointPreset("OpenRouter", "OpenRouter", "https://openrouter.ai/api/v1"),
    EndpointPreset("OpenAI", "OpenAI", "https://api.openai.com/v1"),
)

@Composable
fun OnboardingScreen(container: AppContainer) {
    val vm: OnboardingViewModel = viewModel(
        factory = appVmFactory(container) {
            OnboardingViewModel(it.serverRepository, it.settingsRepository, it.api)
        },
    )
    val localNetworkGate = rememberLocalNetworkGate()

    BackHandler(enabled = vm.step != OnboardingStep.Welcome) {
        vm.back()
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .padding(24.dp),
        ) {
            StepDots(vm.step.ordinal, OnboardingStep.entries.size)

            AnimatedContent(
                targetState = vm.step,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val slide = tween<androidx.compose.ui.unit.IntOffset>(240, easing = FastOutSlowInEasing)
                    val fade = tween<Float>(200)
                    if (forward) {
                        (slideInHorizontally(slide) { it / 5 } + fadeIn(fade)) togetherWith
                            (slideOutHorizontally(slide) { -it / 6 } + fadeOut(fade))
                    } else {
                        (slideInHorizontally(slide) { -it / 5 } + fadeIn(fade)) togetherWith
                            (slideOutHorizontally(slide) { it / 6 } + fadeOut(fade))
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 20.dp),
                label = "onboardingStep",
            ) { step ->
                when (step) {
                    OnboardingStep.Welcome -> WelcomeStep()
                    OnboardingStep.Server -> ServerStep(vm, localNetworkGate)
                    OnboardingStep.Model -> ModelStep(vm)
                }
            }

            when (vm.step) {
                OnboardingStep.Welcome -> {
                    Button(onClick = vm::goToServer, modifier = Modifier.fillMaxWidth()) {
                        Text("Get started")
                    }
                }

                OnboardingStep.Server -> Row(Modifier.fillMaxWidth()) {
                    TextButton(onClick = vm::back) { Text("Back") }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = { localNetworkGate(vm.serverUrl, vm::goToModels) },
                        enabled = vm.serverUrl.isNotBlank(),
                    ) { Text("Continue") }
                }

                OnboardingStep.Model -> Row(Modifier.fillMaxWidth()) {
                    TextButton(onClick = vm::back) { Text("Back") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = vm::finish) { Text("Skip") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = vm::finish) { Text("Start chatting") }
                }
            }
        }
    }
}

@Composable
private fun StepDots(current: Int, count: Int) {
    val colors = LocalLlamaColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { index ->
            Spacer(
                Modifier
                    .height(6.dp)
                    .width(if (index == current) 22.dp else 6.dp)
                    .clip(CircleShape)
                    .background(
                        if (index <= current) colors.statusOnline else MaterialTheme.colorScheme.outlineVariant,
                    ),
            )
        }
    }
}

@Composable
private fun WelcomeStep() {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BrandEmblem(size = 76.dp)
        Spacer(Modifier.height(24.dp))
        Text(
            text = "Welcome to LocalChat",
            style = MaterialTheme.typography.headlineLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "A fast, focused Android client for any OpenAI-compatible AI endpoint — " +
                "with streaming reasoning, web tools, and on-device Python.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ServerStep(
    vm: OnboardingViewModel,
    localNetworkGate: (baseUrl: String, action: () -> Unit) -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("Connect an endpoint", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Works with llama.cpp, Ollama, LM Studio, vLLM, OpenRouter, OpenAI, or any OpenAI-compatible server.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        ) {
            ENDPOINT_PRESETS.forEach { preset ->
                FilterChip(
                    selected = vm.serverUrl.trim().equals(preset.url, ignoreCase = true),
                    onClick = {
                        vm.onName(preset.name)
                        vm.onUrl(preset.url)
                    },
                    label = { Text(preset.label) },
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = vm.serverUrl,
            onValueChange = vm::onUrl,
            label = { Text("Server URL") },
            placeholder = { Text("http://<your-server>:8080") },
            isError = vm.urlError != null,
            supportingText = vm.urlError?.let { err -> { Text(err) } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = vm.serverName,
            onValueChange = vm::onName,
            label = { Text("Name (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        SecretTextField(
            value = vm.apiKey,
            onValueChange = vm::onApiKey,
            label = "API key (optional)",
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = { localNetworkGate(vm.serverUrl, vm::testConnection) },
                enabled = !vm.testing && vm.serverUrl.isNotBlank(),
            ) { Text("Test connection") }
            Spacer(Modifier.width(12.dp))
            if (vm.testing) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            }
            vm.testOk?.let { ok ->
                val tint = if (ok) LocalLlamaColors.current.statusOnline else MaterialTheme.colorScheme.error
                Icon(
                    imageVector = if (ok) AppIcons.CheckCircle else AppIcons.AlertCircle,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = vm.testStatus.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = tint,
                )
            }
        }
    }
}

@Composable
private fun ModelStep(vm: OnboardingViewModel) {
    Column(Modifier.fillMaxSize()) {
        Text("Pick a model", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Selecting a model prepares it now so your first chat is instant. You can change it anytime.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        vm.error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(8.dp))
        ModelPickerList(
            models = vm.models,
            selectedId = vm.selectedModel,
            loading = vm.loadingModels || vm.loadingModel,
            onSelect = vm::selectModel,
            onRefresh = vm::loadModels,
            pendingIds = vm.selectedModel?.takeIf { vm.loadingModel }?.let { setOf(it) }.orEmpty(),
        )
    }
}
