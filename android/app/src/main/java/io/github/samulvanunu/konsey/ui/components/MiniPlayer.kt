package io.github.samulvanunu.konsey.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import io.github.samulvanunu.konsey.player.PlayerConnection
import io.github.samulvanunu.konsey.player.PlayerUiState
import io.github.samulvanunu.konsey.ui.theme.K

/** Sekmeler arasında gezerken alt çubuğun üstünde duran küçük oynatıcı */
@Composable
fun MiniPlayer(player: Player, state: PlayerUiState, onOpen: () -> Unit) {
    val c = K.c
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(c.surface2)
            .clickable(role = Role.Button, onClick = onOpen),
    ) {
        Row(
            Modifier.padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Thumb(state.artwork, 48.dp, 48.dp, fallbackIcon = if (state.isAudio) KIcons.Music else KIcons.Video)
            Column(Modifier.weight(1f)) {
                Text(state.title.ifBlank { "Oynatılıyor" }, style = KType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(state.artist, if (state.queue.size > 1) "${state.index + 1}/${state.queue.size}" else "")
                        .filter { it.isNotBlank() }.joinToString(" · "),
                    style = KType.mono, maxLines = 1,
                )
            }
            MiniButton(if (state.isPlaying) KIcons.PauseFilled else KIcons.Play, if (state.isPlaying) "Duraklat" else "Oynat") {
                if (player.isPlaying) player.pause() else player.play()
            }
            if (state.hasNext) MiniButton(KIcons.SkipNext, "Sonraki") { player.seekToNextMediaItem() }
            MiniButton(KIcons.Close, "Kapat") { PlayerConnection.stop() }
        }
        // İnce ilerleme çizgisi
        val frac = if (state.duration > 0) (state.position.toFloat() / state.duration).coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxWidth().height(2.dp).background(c.border)) {
            Box(Modifier.fillMaxWidth(frac).height(2.dp).background(c.accentText))
        }
    }
}

@Composable
private fun MiniButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = K.c.bright, modifier = Modifier.size(22.dp)) }
}

/** Pencere içinde pencere modunda yalnızca video yüzeyi */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
fun PipVideo(player: Player?) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            update = { it.player = player },
        )
        if (player == null) Text("KONSEY", style = KType.mono.copy(fontSize = 10.sp), modifier = Modifier.align(Alignment.Center))
    }
}
