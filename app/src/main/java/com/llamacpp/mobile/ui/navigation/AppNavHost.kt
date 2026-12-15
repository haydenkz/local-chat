package com.llamacpp.mobile.ui.navigation

import androidx.activity.BackEventCompat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.llamacpp.mobile.di.AppContainer
import com.llamacpp.mobile.ui.chat.ChatScreen
import com.llamacpp.mobile.ui.serverinfo.ServerInfoScreen
import com.llamacpp.mobile.ui.servers.ServerEditScreen
import com.llamacpp.mobile.ui.servers.ServersScreen
import com.llamacpp.mobile.ui.settings.SettingsScreen
import com.llamacpp.mobile.ui.settings.ToolsScreen

private const val NAV_ANIM_MS = 260

@Composable
fun AppNavHost(container: AppContainer) {
    val navController = rememberNavController()
    val sharedPayload by container.sharedPayload.collectAsStateWithLifecycle()
    LaunchedEffect(sharedPayload) {
        if (sharedPayload != null && navController.currentDestination?.route != Routes.CHAT) {
            navController.popBackStack(Routes.CHAT, inclusive = false)
        }
    }
    fun popBack() {
        if (navController.previousBackStackEntry != null) {
            navController.popBackStack()
        }
    }

    val slideSpec = tween<IntOffset>(NAV_ANIM_MS, easing = FastOutSlowInEasing)
    val fadeSpec = tween<Float>(NAV_ANIM_MS, easing = FastOutSlowInEasing)
    val scrubSlide = tween<IntOffset>(NAV_ANIM_MS, easing = LinearEasing)
    val scrubFade = tween<Float>(NAV_ANIM_MS, easing = LinearEasing)

    NavHost(
        navController = navController,
        startDestination = Routes.CHAT,
        enterTransition = { slideInHorizontally(slideSpec) { it } },
        exitTransition = { slideOutHorizontally(slideSpec) { -it / 4 } + fadeOut(fadeSpec, targetAlpha = 0.88f) },
        popEnterTransition = { slideInHorizontally(slideSpec) { -it / 4 } + fadeIn(fadeSpec, initialAlpha = 0.88f) },
        popExitTransition = { slideOutHorizontally(slideSpec) { it } },
        predictivePopEnterTransition = { swipeEdge ->
            val from = if (swipeEdge == BackEventCompat.EDGE_RIGHT) 1 else -1
            slideInHorizontally(scrubSlide) { from * (it / 4) } + fadeIn(scrubFade, initialAlpha = 0.88f)
        },
        predictivePopExitTransition = { swipeEdge ->
            val to = if (swipeEdge == BackEventCompat.EDGE_RIGHT) -1 else 1
            slideOutHorizontally(scrubSlide) { to * it }
        },
    ) {
        composable(Routes.CHAT) {
            ChatScreen(container = container, onNavigate = { navController.navigate(it) })
        }
        composable(Routes.SERVER_INFO) {
            ServerInfoScreen(container = container, onBack = ::popBack)
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                container = container,
                onBack = ::popBack,
                onManageServers = { navController.navigate(Routes.SERVERS) },
                onOpenTools = { navController.navigate(Routes.TOOLS) },
            )
        }
        composable(Routes.TOOLS) {
            ToolsScreen(container = container, onBack = ::popBack)
        }
        composable(Routes.SERVERS) {
            ServersScreen(
                container = container,
                onBack = ::popBack,
                onEdit = { id -> navController.navigate(Routes.serverEdit(id)) },
            )
        }
        composable(
            route = "${Routes.SERVER_EDIT}?${Routes.ARG_SERVER_ID}={${Routes.ARG_SERVER_ID}}",
            arguments = listOf(
                navArgument(Routes.ARG_SERVER_ID) {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            val id = entry.arguments?.getString(Routes.ARG_SERVER_ID)?.ifBlank { null }
            ServerEditScreen(
                container = container,
                serverId = id,
                onBack = ::popBack,
            )
        }
    }
}
