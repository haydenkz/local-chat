package com.llamacpp.mobile.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.llamacpp.mobile.di.AppContainer
import com.llamacpp.mobile.domain.model.ThemeMode
import com.llamacpp.mobile.ui.navigation.AppNavHost
import com.llamacpp.mobile.ui.onboarding.OnboardingScreen
import com.llamacpp.mobile.ui.theme.LlamaChatTheme
import kotlinx.coroutines.flow.catch

@Composable
fun LlamaRoot(container: AppContainer) {
    val themeModeFlow = remember(container) {
        container.settingsRepository.themeMode.catch { emit(ThemeMode.System) }
    }
    val themeMode by themeModeFlow.collectAsStateWithLifecycle(initialValue = ThemeMode.System)

    val darkTheme = when (themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }

    LlamaChatTheme(darkTheme = darkTheme) {
        val onboardingFlow = remember(container) {
            container.settingsRepository.onboardingCompleted.catch { emit(false) }
        }
        val onboardingCompleted by onboardingFlow.collectAsStateWithLifecycle(initialValue = null)

        Crossfade(
            targetState = onboardingCompleted,
            animationSpec = tween(220),
            label = "rootDestination",
        ) { done ->
            when (done) {
                null -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                false -> OnboardingScreen(container)
                true -> AppNavHost(container)
            }
        }
    }
}
