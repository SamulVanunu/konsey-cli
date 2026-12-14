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
import io.github.samulvanunu.konsey.ui.screens.DownloadsScreen
import io.github.samulvanunu.konsey.ui.screens.ExtrasScreen
import io.github.samulvanunu.konsey.ui.screens.FormatScreen
import io.github.samulvanunu.konsey.ui.screens.HistoryScreen
import io.github.samulvanunu.konsey.ui.screens.HomeScreen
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
fun KonseyNav(vm: MainViewModel, openDownloads: MutableStateFlow<Boolean>) {
    val settings by Storage.settings.collectAsStateWithLifecycle()
    KonseyTheme(settings.theme) {
        val nav = rememberNavController()
        val snack = remember { SnackbarHostState() }
        val backStack by nav.currentBackStackEntryAsState()
        val route = backStack?.destination?.route
        val jobs by DownloadQueue.jobs.collectAsStateWithLifecycle()
        val active = jobs.count { it.status == JobStatus.QUEUED || it.status == JobStatus.RUNNING || it.status == JobStatus.PROCESSING }
        val openDl by openDownloads.collectAsStateWithLifecycle()

        LaunchedEffect(Unit) {
            vm.nav.collect { e ->
                when (e) {
                    NavEvent.ToFormat -> nav.navigate(Routes.FORMAT) { launchSingleTop = true }
                    NavEvent.ToPlaylist -> nav.navigate(Routes.PLAYLIST) { launchSingleTop = true }
                    NavEvent.ToDownloads -> nav.goTab(Tab.DOWNLOADS)
                    NavEvent.ToPlayer -> nav.navigate(Routes.PLAYER) { launchSingleTop = true }
                }
            }
        }
        LaunchedEffect(Unit) { vm.message.collect { snack.showSnackbar(it) } }
        LaunchedEffect(openDl) {
            if (openDl) {
                nav.goTab(Tab.DOWNLOADS)
                openDownloads.value = false
            }
        }

        val palette = K.c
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
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Box(Modifier.weight(1f).imePadding()) {
                    NavHost(nav, startDestination = Tab.HOME.route) {
                        composable(Tab.HOME.route) { HomeScreen(vm, onLogin = { nav.navigate(Routes.login(it)) }) }
                        composable(Tab.DOWNLOADS.route) { DownloadsScreen(vm) }
                        composable(Tab.HISTORY.route) { HistoryScreen(vm) }
                        composable(Tab.SETTINGS.route) { SettingsScreen(vm, onLogin = { nav.navigate(Routes.login(it)) }) }
                        composable(Routes.FORMAT) {
                            FormatScreen(
                                vm,
                                onBack = { nav.popBackStack() },
                                onNext = { nav.navigate(Routes.EXTRAS) },
                            )
                        }
                        composable(Routes.EXTRAS) { ExtrasScreen(vm, onBack = { nav.popBackStack() }) }
                        composable(Routes.PLAYLIST) { PlaylistScreen(vm, onBack = { nav.popBackStack() }) }
                        composable(Routes.PLAYER) { PlayerScreen(vm, onBack = { nav.popBackStack() }) }
                        composable(Routes.LOGIN) { entry ->
                            LoginScreen(vm, entry.arguments?.getString("site").orEmpty(), onBack = { nav.popBackStack() })
                        }
                    }
                }
                val tab = Tab.entries.firstOrNull { it.route == route }
                if (tab != null) {
                    BottomBar(current = tab, onSelect = { nav.goTab(it) }, badge = active)
                }
            }
            SnackbarHost(
                snack,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 96.dp, start = 16.dp, end = 16.dp),
            ) { data ->
                Snackbar(containerColor = K.c.surface2, contentColor = K.c.bright) {
                    Text(data.visuals.message, style = KType.body)
                }
            }
        }
    }
}
