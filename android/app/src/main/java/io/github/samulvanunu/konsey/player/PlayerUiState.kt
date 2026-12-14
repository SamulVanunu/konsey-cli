package io.github.samulvanunu.konsey.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.delay

/** Oynatıcının Compose'un izleyebildiği anlık durumu */
@Stable
class PlayerUiState {
    var isPlaying by mutableStateOf(false)
    var isBuffering by mutableStateOf(false)
    var hasMedia by mutableStateOf(false)
    var position by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    var buffered by mutableLongStateOf(0L)
    var title by mutableStateOf("")
    var artist by mutableStateOf("")
    var artwork by mutableStateOf<String?>(null)
    var isAudio by mutableStateOf(false)
    var videoWidth by mutableIntStateOf(0)
    var videoHeight by mutableIntStateOf(0)
    var hasNext by mutableStateOf(false)
    var hasPrevious by mutableStateOf(false)
    var repeatMode by mutableIntStateOf(Player.REPEAT_MODE_OFF)
    var shuffle by mutableStateOf(false)
    var speed by mutableFloatStateOf(1f)
    var hasSubtitles by mutableStateOf(false)
    var subtitlesOn by mutableStateOf(true)
    var index by mutableIntStateOf(0)
    var queue by mutableStateOf<List<MediaItem>>(emptyList())
    var isLive by mutableStateOf(false)

    val isVertical: Boolean get() = videoWidth > 0 && videoHeight > videoWidth
    val aspect: Float get() = if (videoWidth > 0 && videoHeight > 0) videoWidth.toFloat() / videoHeight else 16f / 9f

    fun update(p: Player) {
        isPlaying = p.isPlaying
        isBuffering = p.playbackState == Player.STATE_BUFFERING
        hasMedia = p.currentMediaItem != null
        val item = p.currentMediaItem
        val md = p.mediaMetadata
        title = md.title?.toString() ?: item?.mediaMetadata?.title?.toString() ?: ""
        artist = md.artist?.toString() ?: ""
        artwork = (md.artworkUri ?: item?.mediaMetadata?.artworkUri)?.toString()
        isAudio = PlayerQueue.isAudio(item) || (p.videoSize.width == 0 && !hasVideoTrack(p) && p.playbackState == Player.STATE_READY)
        videoWidth = p.videoSize.width
        videoHeight = p.videoSize.height
        hasNext = p.hasNextMediaItem()
        hasPrevious = p.hasPreviousMediaItem()
        repeatMode = p.repeatMode
        shuffle = p.shuffleModeEnabled
        speed = p.playbackParameters.speed
        hasSubtitles = p.currentTracks.groups.any { it.type == C.TRACK_TYPE_TEXT }
        subtitlesOn = C.TRACK_TYPE_TEXT !in p.trackSelectionParameters.disabledTrackTypes
        index = p.currentMediaItemIndex
        isLive = p.isCurrentMediaItemLive || PlayerQueue.isLive(item)
        queue = (0 until p.mediaItemCount).map { p.getMediaItemAt(it) }
        position = p.currentPosition
        duration = p.duration.coerceAtLeast(0L)
        buffered = p.bufferedPosition
    }

    private fun hasVideoTrack(p: Player) = p.currentTracks.groups.any { it.type == C.TRACK_TYPE_VIDEO }
}

@Composable
fun rememberPlayerUiState(player: Player?): PlayerUiState {
    val state = remember { PlayerUiState() }
    DisposableEffect(player) {
        if (player == null) {
            state.hasMedia = false
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onEvents(p: Player, events: Player.Events) = state.update(p)
            }
            player.addListener(listener)
            state.update(player)
            onDispose { player.removeListener(listener) }
        }
    }
    // Konum çubuğu için düzenli güncelleme
    LaunchedEffect(player) {
        var tick = 0
        while (player != null) {
            state.position = player.currentPosition
            state.buffered = player.bufferedPosition
            state.duration = player.duration.coerceAtLeast(0L)
            if (++tick % 4 == 0) PlayerConnection.track(player)
            delay(250)
        }
    }
    return state
}
