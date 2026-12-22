package io.github.samulvanunu.konsey.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.samulvanunu.konsey.core.JobStatus
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.download.DownloadQueue
import io.github.samulvanunu.konsey.ui.components.BottomBar
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.Tab
import io.github.samulvanunu.konsey.ui.screens.BulkScreen
import io.github.samulvanunu.konsey.ui.screens.CrashReportDialog
import io.github.samulvanunu.konsey.ui.screens.LiveScreen
import io.github.samulvanunu.konsey.ui.screens.LogsScreen
import io.github.samulvanunu.konsey.ui.screens.DownloadsScreen
import io.github.samulvanunu.konsey.ui.screens.ExtrasScreen
import io.github.samulvanunu.konsey.ui.screens.FormatScreen
import io.github.samulvanunu.konsey.ui.screens.HistoryScreen
import io.github.samulvanunu.konsey.ui.screens.HomeScreen
import io.github.samulvanunu.konsey.ui.screens.LibraryScreen
import io.github.samulvanunu.konsey.ui.components.MiniPlayer
import io.github.samulvanunu.konsey.ui.components.PipVideo
import io.github.samulvanunu.konsey.player.PipState
import io.github.samulvanunu.konsey.player.PlayerConnection
import io.github.samulvanunu.konsey.player.rememberPlayerUiState
import io.github.samulvanunu.konsey.ui.screens.LoginScreen
import io.github.samulvanunu.konsey.ui.screens.PlayerScreen
import io.github.samulvanunu.konsey.ui.screens.PlaylistScreen
import io.github.samulvanunu.konsey.ui.screens.SettingsScreen
import io.github.samulvanunu.konsey.ui.theme.K
import io.github.samulvanunu.konsey.ui.theme.KonseyTheme
import kotlinx.coroutines.flow.MutableStateFlow

object Routes {
    const val FORMAT = "format"
    const val EXTRAS = "extras"
    const val PLAYLIST = "playlist"
    const val LOGIN = "login/{site}"
    const val PLAYER = "player"
    const val BULK = "bulk"
    const val LIVE = "live"
    const val LOGS = "logs"
    fun login(site: String) = "login/$site"
}

private fun NavHostController.goTab(tab: Tab) {
    navigate(tab.route) {
        popUpTo(Tab.HOME.route) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun KonseyNav(vm: MainViewModel, openRoute: MutableStateFlow<String?>) {
    val settings by Storage.settings.collectAsStateWithLifecycle()
    KonseyTheme(settings.theme, settings.appearance) {
        val nav = rememberNavController()
        val snack = remember { SnackbarHostState() }
        val backStack by nav.currentBackStackEntryAsState()
        val route = backStack?.destination?.route
        val jobs by DownloadQueue.jobs.collectAsStateWithLifecycle()
        val active = jobs.count { it.status == JobStatus.QUEUED || it.status == JobStatus.RUNNING || it.status == JobStatus.PROCESSING }
        val openR by openRoute.collectAsStateWithLifecycle()
        val inPip by PipState.inPip.collectAsStateWithLifecycle()
        val controller by PlayerConnection.controller.collectAsStateWithLifecycle()
        val playerState = rememberPlayerUiState(controller)

        LaunchedEffect(Unit) {
            vm.nav.collect { e ->
                when (e) {
                    NavEvent.ToFormat -> nav.navigate(Routes.FORMAT) { launchSingleTop = true }
                    NavEvent.ToPlaylist -> nav.navigate(Routes.PLAYLIST) { launchSingleTop = true }
                    NavEvent.ToDownloads -> {
                        // Biten akışın ekranlarını (format, toplu…) at: "Ana sayfa" onları geri getiriyordu
                        nav.popBackStack(Tab.HOME.route, inclusive = false)
                        nav.goTab(Tab.DOWNLOADS)
                    }
                    NavEvent.ToPlayer -> nav.navigate(Routes.PLAYER) { launchSingleTop = true }
                    NavEvent.ToBulk -> nav.navigate(Routes.BULK) { launchSingleTop = true }
                }
            }
        }
        LaunchedEffect(Unit) { vm.message.collect { snack.showSnackbar(it) } }
        CrashReportDialog()
        // Soğuk açılışta paylaşılan çoklu bağlantı (gezinme hazır olmadan gelmiş olabilir)
        LaunchedEffect(Unit) {
            if (vm.bulkText.value.isNotEmpty()) nav.navigate(Routes.BULK) { launchSingleTop = true }
        }
        LaunchedEffect(openR) {
            when (openR) {
                "downloads" -> nav.goTab(Tab.DOWNLOADS)
                "player" -> nav.navigate(Routes.PLAYER) { launchSingleTop = true }
                "library" -> nav.goTab(Tab.LIBRARY)
                "home" -> nav.goTab(Tab.HOME)
            }
            if (openR != null) openRoute.value = null
        }

        // Pencere içinde pencere: sadece video görünür
        if (inPip) {
            PipVideo(controller)
        } else {

        val palette = K.c
        val onPlayer = route == Routes.PLAYER
        Box(
            Modifier
                .fillMaxSize()
                .background(palette.bg)
                .drawBehind {
                    // Temanın renginde, ekranın üstünden yayılan yumuşak ışıltı
                    drawRect(
                        Brush.radialGradient(
                            colors = listOf(palette.glow, Color.Transparent),
                            center = Offset(size.width * 0.15f, 0f),
                            radius = size.width * 1.1f,
                        )
                    )
                }
        ) {
            Column(Modifier.fillMaxSize().then(if (onPlayer) Modifier else Modifier.statusBarsPadding())) {
                Box(Modifier.weight(1f).imePadding()) {
                    NavHost(nav, startDestination = Tab.HOME.route) {
                        composable(Tab.HOME.route) { HomeScreen(vm, onLogin = { nav.navigate(Routes.login(it)) }, onLive = { nav.navigate(Routes.LIVE) { launchSingleTop = true } }) }
                        composable(Tab.DOWNLOADS.route) { DownloadsScreen(vm) }
                        composable(Tab.LIBRARY.route) { LibraryScreen(vm, onLive = { nav.navigate(Routes.LIVE) { launchSingleTop = true } }) }
                        composable(Tab.HISTORY.route) { HistoryScreen(vm) }
                        composable(Tab.SETTINGS.route) { SettingsScreen(vm, onLogin = { nav.navigate(Routes.login(it)) }, onLogs = { nav.navigate(Routes.LOGS) { launchSingleTop = true } }) }
                        composable(Routes.FORMAT) {
                            FormatScreen(
                                vm,
                                onBack = { nav.popBackStack() },
                                onNext = { nav.navigate(Routes.EXTRAS) },
                            )
                        }
                        composable(Routes.EXTRAS) { ExtrasScreen(vm, onBack = { nav.popBackStack() }) }
                        composable(Routes.PLAYLIST) { PlaylistScreen(vm, onBack = { nav.popBackStack() }) }
                        composable(Routes.BULK) { BulkScreen(vm, onBack = { nav.popBackStack() }) }
                        composable(Routes.LIVE) { LiveScreen(vm, onBack = { nav.popBackStack() }) }
                        composable(Routes.LOGS) { LogsScreen(vm, onBack = { nav.popBackStack() }) }
                        composable(Routes.PLAYER) {
                            PlayerScreen(vm, controller, playerState, onBack = {
                                if (!nav.popBackStack()) nav.navigate(Tab.HOME.route)
                            })
                        }
                        composable(Routes.LOGIN) { entry ->
                            LoginScreen(vm, entry.arguments?.getString("site").orEmpty(), onBack = { nav.popBackStack() })
                        }
                    }
                }
                val tab = Tab.entries.firstOrNull { it.route == route }
                if (tab != null) {
                    if (playerState.hasMedia && controller != null) {
                        MiniPlayer(controller!!, playerState, onOpen = { nav.navigate(Routes.PLAYER) { launchSingleTop = true } })
                    }
                    BottomBar(current = tab, onSelect = { nav.goTab(it) }, badge = active)
                }
            }
            SnackbarHost(
                snack,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (playerState.hasMedia) 160.dp else 96.dp, start = 16.dp, end = 16.dp),
            ) { data ->
                Snackbar(containerColor = K.c.surface2, contentColor = K.c.bright) {
                    Text(data.visuals.message, style = KType.body)
                }
            }
        }
    }
    }
}
