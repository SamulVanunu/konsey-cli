package io.github.samulvanunu.konsey.ui.screens

import io.github.samulvanunu.konsey.core.Storage
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import io.github.samulvanunu.konsey.MainActivity
import io.github.samulvanunu.konsey.core.Format
import io.github.samulvanunu.konsey.core.Share
import io.github.samulvanunu.konsey.player.SleepTimer
import io.github.samulvanunu.konsey.player.PlayerQueue
import io.github.samulvanunu.konsey.player.PipState
import io.github.samulvanunu.konsey.player.PlayerUiState
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.MonoLabel
import io.github.samulvanunu.konsey.ui.components.OutlineButton
import io.github.samulvanunu.konsey.ui.components.Thumb
import io.github.samulvanunu.konsey.ui.theme.K
import io.github.samulvanunu.konsey.ui.theme.KonseyFonts
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private fun speedLabel(s: Float): String =
    if (s == s.toInt().toFloat()) "${s.toInt()}x" else "${s}x"

private fun stamp(ms: Long): String = Format.secondsToStamp((ms.coerceAtLeast(0) / 1000).toDouble())

/** Çalan öğenin adresi (mediaId = içerik adresi) */
private fun currentUri(player: Player): Uri? =
    player.currentMediaItem?.mediaId?.takeIf { it.isNotBlank() }?.let(Uri::parse)

private fun shareCurrent(context: Context, player: Player, isAudio: Boolean, vm: MainViewModel) {
    val uri = currentUri(player) ?: return
    val item = player.currentMediaItem
    val title = item?.mediaMetadata?.title?.toString() ?: "KONSEY"
    if (!Share.share(context, uri, PlayerQueue.fileName(item), title)) vm.toast("Bu dosya paylaşılamadı.")
}

private fun openWith(context: Context, player: Player, isAudio: Boolean, vm: MainViewModel) {
    val uri = currentUri(player) ?: return
    val item = player.currentMediaItem
    player.pause()
    if (!Share.openWith(context, uri, PlayerQueue.fileName(item), item?.mediaMetadata?.title?.toString() ?: "Birlikte aç")) {
        vm.toast("Bu dosyayı açabilecek uygulama bulunamadı.")
    }
}

@Composable
fun PlayerScreen(vm: MainViewModel, player: Player?, state: PlayerUiState, onBack: () -> Unit) {
    val c = K.c
    if (player == null || !state.hasMedia) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            PlayerTopBar("OYNATICI", onBack = onBack)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (player == null) CircularProgressIndicator(color = c.accentText)
                else Text(
                    "Çalan bir şey yok.\nKitaplık'tan bir video ya da şarkı seçin.",
                    style = KType.mono.copy(lineHeight = 18.sp),
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }
    if (state.isAudio) AudioPlayer(vm, player, state, onBack) else VideoPlayer(vm, player, state, onBack)
}

// =====================================================================
// VİDEO
// =====================================================================

@Composable
private fun VideoPlayer(vm: MainViewModel, player: Player, state: PlayerUiState, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val view = LocalView.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    val immersive = fullscreen || landscape

    // Sistem çubukları: tam ekranda gizle
    LaunchedEffect(immersive) {
        val window = activity?.window ?: return@LaunchedEffect
        val ctrl = WindowCompat.getInsetsController(window, view)
        if (immersive) {
            ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctrl.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            ctrl.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    // Yön: yatay video tam ekranda yatay döner, dikey video dikey kalır
    LaunchedEffect(fullscreen, state.isVertical) {
        activity?.requestedOrientation = when {
            !fullscreen -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            state.isVertical -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }
    // PiP uygunluğu
    LaunchedEffect(state.isPlaying, state.videoWidth, state.videoHeight) {
        PipState.eligible = state.isPlaying
        PipState.setAspect(state.videoWidth, state.videoHeight)
    }
    DisposableEffect(Unit) {
        onDispose {
            PipState.eligible = false
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.let { w ->
                WindowCompat.getInsetsController(w, view).show(WindowInsetsCompat.Type.systemBars())
                val lp = w.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                w.attributes = lp
            }
        }
    }
    BackHandler {
        if (fullscreen) fullscreen = false else onBack()
    }

    val onPip: (() -> Unit)? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        { (activity as? MainActivity)?.enterPip() }
    } else null

    if (immersive) {
        VideoBox(
            player, state, activity,
            modifier = Modifier.fillMaxSize(),
            fullscreen = true,
            onToggleFullscreen = { fullscreen = !fullscreen },
            onBack = { if (fullscreen) fullscreen = false else onBack() },
            onPip = onPip,
        )
        return
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().background(Color.Black).statusBarsPadding())
        val videoModifier = if (state.isVertical) {
            Modifier.fillMaxWidth().weight(1f)
        } else {
            Modifier.fillMaxWidth().aspectRatio(state.aspect.coerceIn(1f, 2.4f))
        }
        VideoBox(
            player, state, activity,
            modifier = videoModifier,
            fullscreen = false,
            onToggleFullscreen = { fullscreen = true },
            onBack = onBack,
            onPip = onPip,
        )
        if (!state.isVertical) {
            Column(Modifier.weight(1f)) {
                Column(
                    Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        state.title,
                        style = KType.section.copy(fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(state.artist, style = KType.mono)
                }
                if (!state.isLive) Row(
                    Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlineButton("Paylaş", onClick = { shareCurrent(context, player, false, vm) }, modifier = Modifier.weight(1f), icon = KIcons.Share)
                    OutlineButton("Birlikte aç", onClick = { openWith(context, player, false, vm) }, modifier = Modifier.weight(1f), icon = KIcons.Next)
                }
                if (state.queue.size > 1) {
                    MonoLabel(
                        "SIRADAKİLER · ${state.index + 1}/${state.queue.size}",
                        modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 8.dp),
                    )
                    QueueList(player, state, Modifier.weight(1f))
                }
            }
        } else {
            Box(Modifier.fillMaxWidth().background(Color.Black).navigationBarsPadding())
        }
    }
}

/** Video yüzeyi + hareketler + KONSEY kontrolleri */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
private fun VideoBox(
    player: Player,
    state: PlayerUiState,
    activity: Activity?,
    modifier: Modifier,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onBack: () -> Unit,
    onPip: (() -> Unit)?,
) {
    val c = K.c
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var controlsVisible by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var feedbackIcon by remember { mutableStateOf<ImageVector?>(null) }
    var feedbackJob by remember { mutableStateOf<Job?>(null) }
    var speedMenu by remember { mutableStateOf(false) }
    var longPress by remember { mutableStateOf(false) }
    var suppressTap by remember { mutableStateOf(false) }
    var prevSpeed by remember { mutableFloatStateOf(1f) }
    var soundDialog by remember { mutableStateOf(false) }
    val sleep by SleepTimer.state.collectAsStateWithLifecycle()
    if (soundDialog) SoundDialog(showSleep = true, showSound = true, onDismiss = { soundDialog = false })
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    fun flash(text: String, icon: ImageVector? = null) {
        feedback = text
        feedbackIcon = icon
        feedbackJob?.cancel()
        feedbackJob = scope.launch {
            delay(700)
            feedback = null
        }
    }

    // Kontroller oynarken 3 sn sonra gizlenir
    LaunchedEffect(controlsVisible, interaction, state.isPlaying) {
        if (controlsVisible && state.isPlaying) {
            delay(3000)
            controlsVisible = false
        }
    }

    Box(modifier.background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    keepScreenOn = true
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { if (it.player !== player) it.player = player },
            onRelease = { it.player = null },
        )

        // ---------- Hareketler ----------
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(player) {
                    detectTapGestures(
                        onTap = {
                            if (suppressTap) {
                                suppressTap = false
                            } else {
                                controlsVisible = !controlsVisible
                                interaction++
                            }
                        },
                        onDoubleTap = { off ->
                            val third = size.width / 3f
                            when {
                                off.x < third -> {
                                    player.seekBack()
                                    flash("−10 sn", KIcons.Replay)
                                }
                                off.x > third * 2 -> {
                                    player.seekForward()
                                    flash("+10 sn", KIcons.Forward)
                                }
                                else -> if (player.isPlaying) player.pause() else player.play()
                            }
                        },
                        onPress = {
                            val job = scope.launch {
                                delay(550)
                                if (player.isPlaying) {
                                    longPress = true
                                    prevSpeed = player.playbackParameters.speed
                                    player.setPlaybackSpeed(2f)
                                    feedback = "2x ▶▶"
                                    feedbackIcon = null
                                }
                            }
                            tryAwaitRelease()
                            job.cancel()
                            if (longPress) {
                                player.setPlaybackSpeed(prevSpeed)
                                longPress = false
                                suppressTap = true
                                feedback = null
                            }
                        },
                    )
                }
                .pointerInput(player) {
                    var mode = 0 // 0: belirsiz, 1: sarma, 2: parlaklık, 3: ses
                    var startX = 0f
                    var accX = 0f
                    var accY = 0f
                    var startPos = 0L
                    var target = 0L
                    var startVal = 0f
                    val maxVol = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    detectDragGestures(
                        onDragStart = { off ->
                            mode = 0
                            startX = off.x
                            accX = 0f
                            accY = 0f
                        },
                        onDragEnd = {
                            if (mode == 1) player.seekTo(target)
                            feedbackJob?.cancel()
                            feedback = null
                        },
                        onDragCancel = { feedback = null },
                        onDrag = { change, drag ->
                            change.consume()
                            accX += drag.x
                            accY += drag.y
                            if (mode == 0) {
                                if (abs(accX) > abs(accY)) {
                                    mode = if (state.isLive) -1 else 1
                                    startPos = player.currentPosition
                                } else {
                                    mode = if (startX < size.width / 2f) 2 else 3
                                    startVal = if (mode == 2) {
                                        val b = activity?.window?.attributes?.screenBrightness ?: -1f
                                        if (b < 0f) 0.5f else b
                                    } else {
                                        audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol
                                    }
                                }
                            }
                            when (mode) {
                                1 -> {
                                    val dur = state.duration.coerceAtLeast(1L)
                                    // Ekran genişliği boyunca yaklaşık 90 sn
                                    target = (startPos + (accX / size.width) * 90_000f).toLong().coerceIn(0L, dur)
                                    val diff = (target - startPos) / 1000
                                    feedback = "${stamp(target)}  (${if (diff >= 0) "+" else "−"}${abs(diff)} sn)"
                                    feedbackIcon = null
                                }
                                2 -> {
                                    val v = (startVal - accY / size.height * 1.3f).coerceIn(0.02f, 1f)
                                    activity?.window?.let { w ->
                                        val lp = w.attributes
                                        lp.screenBrightness = v
                                        w.attributes = lp
                                    }
                                    feedback = "Parlaklık %${(v * 100).roundToInt()}"
                                    feedbackIcon = KIcons.Brightness
                                }
                                3 -> {
                                    val v = (startVal - accY / size.height * 1.3f).coerceIn(0f, 1f)
                                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v * maxVol).roundToInt(), 0)
                                    feedback = "Ses %${(v * 100).roundToInt()}"
                                    feedbackIcon = KIcons.Volume
                                }
                            }
                        },
                    )
                }
        )

        if (state.isBuffering) {
            CircularProgressIndicator(
                Modifier.align(Alignment.Center).size(48.dp),
                color = c.accentText,
                strokeWidth = 3.dp,
            )
        }

        // ---------- Kontroller ----------
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.65f),
                            0.3f to Color.Transparent,
                            0.65f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.75f),
                        )
                    )
            ) {
                // Üst satır
                Row(
                    Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(horizontal = if (fullscreen) 12.dp else 4.dp, vertical = if (fullscreen) 8.dp else 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OverlayButton(if (fullscreen) KIcons.Back else KIcons.ChevronDown, "Geri") { onBack() }
                    Text(
                        if (fullscreen) state.title else "",
                        style = KType.body.copy(color = Color.White),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                    )
                    Box {
                        Text(
                            speedLabel(state.speed),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) {
                                    speedMenu = true
                                    interaction++
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            style = KType.mono.copy(color = Color.White, fontSize = 12.sp),
                        )
                        SpeedMenu(speedMenu, state.speed, onDismiss = { speedMenu = false }) { s ->
                            player.setPlaybackSpeed(s)
                            speedMenu = false
                        }
                    }
                    if (state.hasSubtitles) {
                        OverlayButton(KIcons.Subtitles, "Altyazı", tint = if (state.subtitlesOn) c.accentText else Color.White) {
                            interaction++
                            toggleSubtitles(player, !state.subtitlesOn)
                        }
                    }
                    OverlayButton(KIcons.Moon, "Uyku ve ses", tint = if (sleep.active) c.accentText else Color.White) {
                        interaction++
                        soundDialog = true
                    }
                    if (onPip != null) OverlayButton(KIcons.Pip, "Küçük pencere") { onPip() }
                }

                // Orta
                Row(
                    Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    if (state.hasPrevious) OverlayButton(KIcons.SkipPrev, "Önceki", size = 48.dp) {
                        player.seekToPreviousMediaItem()
                        interaction++
                    }
                    OverlayButton(KIcons.Replay, "10 sn geri", size = 48.dp) {
                        player.seekBack()
                        interaction++
                    }
                    Box(
                        Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(c.accent.copy(alpha = 0.92f))
                            .clickable(role = Role.Button) {
                                if (player.isPlaying) player.pause() else player.play()
                                interaction++
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (state.isPlaying) KIcons.PauseFilled else KIcons.Play,
                            if (state.isPlaying) "Duraklat" else "Oynat",
                            tint = c.onAccent,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    OverlayButton(KIcons.Forward, "10 sn ileri", size = 48.dp) {
                        player.seekForward()
                        interaction++
                    }
                    if (state.hasNext) OverlayButton(KIcons.SkipNext, "Sonraki", size = 48.dp) {
                        player.seekToNextMediaItem()
                        interaction++
                    }
                }

                // Alt
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(
                            start = if (fullscreen) 16.dp else 8.dp,
                            end = if (fullscreen) 16.dp else 8.dp,
                            bottom = if (fullscreen) 12.dp else 0.dp,
                        ),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.isLive) {
                            Text(
                                "● CANLI",
                                style = KType.mono.copy(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFFD32F2F))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                            Text(
                                "Canlıya dön",
                                style = KType.mono.copy(color = Color.White, fontSize = 12.sp),
                                modifier = Modifier
                                    .padding(start = 10.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(role = Role.Button) {
                                        player.seekToDefaultPosition()
                                        interaction++
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                            Spacer(Modifier.weight(1f))
                        } else {
                            Text(
                                "${stamp(state.position)} / ${stamp(state.duration)}",
                                style = KType.mono.copy(color = Color.White, fontSize = 12.sp),
                                modifier = Modifier.weight(1f).padding(start = 8.dp),
                            )
                        }
                        OverlayButton(if (fullscreen) KIcons.FullscreenExit else KIcons.Fullscreen, "Tam ekran") {
                            onToggleFullscreen()
                            interaction++
                        }
                    }
                    if (!state.isLive) {
                        SeekBar(player, state, onInteract = { interaction++ }, inactive = Color.White.copy(alpha = 0.28f))
                    } else {
                        Spacer(Modifier.padding(bottom = 10.dp))
                    }
                }
            }
        }

        // ---------- Geri bildirim (sarma / ses / parlaklık / 2x) ----------
        val fb = feedback
        if (fb != null) {
            Row(
                Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val icon = feedbackIcon
                if (icon != null) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(fb, style = KType.mono.copy(color = Color.White, fontSize = 14.sp))
            }
        }
    }
}

private fun toggleSubtitles(player: Player, on: Boolean) {
    player.trackSelectionParameters = player.trackSelectionParameters
        .buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !on)
        .build()
}

@Composable
private fun OverlayButton(
    icon: ImageVector,
    label: String,
    size: Dp = 44.dp,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint, modifier = Modifier.size(size * 0.5f)) }
}

@Composable
private fun SpeedMenu(expanded: Boolean, current: Float, onDismiss: () -> Unit, onPick: (Float) -> Unit) {
    val c = K.c
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, containerColor = c.surface) {
        speeds.forEach { s ->
            DropdownMenuItem(
                text = {
                    Text(
                        speedLabel(s) + if (s == 1f) " (normal)" else "",
                        style = KType.body.copy(color = if (s == current) c.accentText else c.bright),
                    )
                },
                onClick = { onPick(s) },
            )
        }
    }
}

/** Sürüklerken akıcı, bırakınca sarar */
@Composable
private fun SeekBar(player: Player, state: PlayerUiState, onInteract: () -> Unit = {}, inactive: Color = K.c.border) {
    val c = K.c
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val dur = state.duration.coerceAtLeast(1L)
    val value = if (dragging) dragValue else (state.position.toFloat() / dur).coerceIn(0f, 1f)
    Slider(
        value = value,
        onValueChange = {
            dragging = true
            dragValue = it
            onInteract()
        },
        onValueChangeFinished = {
            player.seekTo((dragValue * dur).toLong())
            dragging = false
        },
        colors = SliderDefaults.colors(
            thumbColor = c.accentText,
            activeTrackColor = c.accentText,
            inactiveTrackColor = inactive,
        ),
    )
}

@Composable
private fun QueueList(player: Player, state: PlayerUiState, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(state.queue) { i, item ->
            QueueRow(item, current = i == state.index) {
                player.seekTo(i, 0L)
                player.play()
            }
        }
    }
}

@Composable
private fun QueueRow(item: MediaItem, current: Boolean, onClick: () -> Unit) {
    val c = K.c
    val md = item.mediaMetadata
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (current) c.accentSoft else c.surface)
            .then(if (current) Modifier.border(1.dp, c.accent, RoundedCornerShape(12.dp)) else Modifier)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Thumb(md.artworkUri?.toString(), 56.dp, 36.dp, fallbackIcon = KIcons.Music)
        Column(Modifier.weight(1f)) {
            Text(md.title?.toString() ?: "—", style = KType.body.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(md.artist?.toString() ?: "", style = KType.mono.copy(fontSize = 10.sp), maxLines = 1)
        }
        if (current) Icon(KIcons.Play, null, tint = c.accentText, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun PlayerTopBar(
    title: String,
    onBack: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = K.c
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { Icon(KIcons.ChevronDown, "Kapat", tint = c.text, modifier = Modifier.size(24.dp)) }
        // Başlık ortada kalsın diye iki yan eşit genişlikte
        val sideCount = if (leading != null || trailing != null) 2 else 1
        Row(Modifier.width(44.dp * (sideCount - 1)), verticalAlignment = Alignment.CenterVertically) { leading?.invoke() }
        Text(
            title,
            style = KType.label.copy(color = c.text),
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        Row(Modifier.width(44.dp * sideCount), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) { trailing?.invoke() }
    }
}

// =====================================================================
// SES
// =====================================================================

@Composable
private fun AudioPlayer(vm: MainViewModel, player: Player, state: PlayerUiState, onBack: () -> Unit) {
    val c = K.c
    val context = LocalContext.current
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var speedMenu by remember { mutableStateOf(false) }
    var soundDialog by remember { mutableIntStateOf(0) }
    val sleep by SleepTimer.state.collectAsStateWithLifecycle()
    val settings by Storage.settings.collectAsStateWithLifecycle()
    val soundOn = settings.eqPreset != "normal" || settings.bassStrength > 0 || settings.loudnessMb > 0
    if (soundDialog != 0) SoundDialog(showSleep = soundDialog == 1, showSound = soundDialog == 2, onDismiss = { soundDialog = 0 })
    BackHandler { if (showQueue) showQueue = false else onBack() }

    Box(Modifier.fillMaxSize()) {
        // Kapaktan bulanık arka plan (Android 12+ bulanıklaştırır, eskilerde soluk görünür)
        if (!state.artwork.isNullOrBlank()) {
            AsyncImage(
                model = state.artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.45f,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(48.dp),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(c.bg.copy(alpha = 0.55f), c.bg.copy(alpha = 0.92f), c.bg)))
        )

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            PlayerTopBar("ŞİMDİ ÇALIYOR", onBack = onBack, leading = {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { soundDialog = 1 },
                    contentAlignment = Alignment.Center,
                ) { Icon(KIcons.Moon, "Uyku zamanlayıcısı", tint = if (sleep.active) c.accentText else c.text, modifier = Modifier.size(21.dp)) }
            }) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { soundDialog = 2 },
                    contentAlignment = Alignment.Center,
                ) { Icon(KIcons.Sliders, "Ses ayarları", tint = if (soundOn) c.accentText else c.text, modifier = Modifier.size(21.dp)) }
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { showQueue = !showQueue },
                    contentAlignment = Alignment.Center,
                ) { Icon(KIcons.Queue, "Sıra", tint = if (showQueue) c.accentText else c.text, modifier = Modifier.size(22.dp)) }
            }

            if (showQueue) {
                MonoLabel(
                    "SIRA · ${state.index + 1}/${state.queue.size}",
                    modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 8.dp),
                )
                QueueList(player, state, Modifier.weight(1f))
            } else {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(c.surface2),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(KIcons.Music, null, tint = c.accentText, modifier = Modifier.size(80.dp))
                        if (!state.artwork.isNullOrBlank()) {
                            AsyncImage(
                                model = state.artwork,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }

            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    state.title,
                    style = TextStyle(
                        fontFamily = KonseyFonts.display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        color = c.bright,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(state.artist, style = KType.mono)
            }

            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                SeekBar(player, state)
                Row(Modifier.padding(horizontal = 8.dp)) {
                    Text(stamp(state.position), style = KType.mono, modifier = Modifier.weight(1f))
                    Text(stamp(state.duration), style = KType.mono)
                }
            }

            // Ana kontroller
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AudioButton(KIcons.Shuffle, "Karışık", tint = if (state.shuffle) c.accentText else c.muted) {
                    player.shuffleModeEnabled = !player.shuffleModeEnabled
                }
                AudioButton(KIcons.SkipPrev, "Önceki", size = 52.dp, tint = c.bright) {
                    if (player.currentPosition > 3000 || !player.hasPreviousMediaItem()) player.seekTo(0L)
                    else player.seekToPreviousMediaItem()
                }
                Box(
                    Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(c.accent)
                        .clickable(role = Role.Button) { if (player.isPlaying) player.pause() else player.play() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.isBuffering) {
                        CircularProgressIndicator(Modifier.size(30.dp), color = c.onAccent, strokeWidth = 3.dp)
                    } else {
                        Icon(
                            if (state.isPlaying) KIcons.PauseFilled else KIcons.Play,
                            if (state.isPlaying) "Duraklat" else "Oynat",
                            tint = c.onAccent,
                            modifier = Modifier.size(38.dp),
                        )
                    }
                }
                AudioButton(KIcons.SkipNext, "Sonraki", size = 52.dp, tint = if (state.hasNext) c.bright else c.faint) {
                    if (player.hasNextMediaItem()) player.seekToNextMediaItem()
                }
                AudioButton(
                    if (state.repeatMode == Player.REPEAT_MODE_ONE) KIcons.RepeatOne else KIcons.Repeat,
                    "Tekrar",
                    tint = if (state.repeatMode == Player.REPEAT_MODE_OFF) c.muted else c.accentText,
                ) {
                    player.repeatMode = when (player.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }
            }

            // Alt satır: hız, ±10 sn, paylaş
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box {
                    Text(
                        speedLabel(state.speed),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, c.border, RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) { speedMenu = true }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        style = KType.mono.copy(color = c.bright, fontSize = 12.sp),
                    )
                    SpeedMenu(speedMenu, state.speed, onDismiss = { speedMenu = false }) { s ->
                        player.setPlaybackSpeed(s)
                        speedMenu = false
                    }
                }
                AudioButton(KIcons.Replay, "10 sn geri", tint = c.text) { player.seekBack() }
                AudioButton(KIcons.Forward, "10 sn ileri", tint = c.text) { player.seekForward() }
                AudioButton(KIcons.Share, "Paylaş", tint = c.text) { shareCurrent(context, player, true, vm) }
            }
        }
    }
}

@Composable
private fun AudioButton(icon: ImageVector, label: String, size: Dp = 44.dp, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint, modifier = Modifier.size(size * 0.5f)) }
}
