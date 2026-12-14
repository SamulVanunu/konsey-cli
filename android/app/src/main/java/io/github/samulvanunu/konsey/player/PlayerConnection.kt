package io.github.samulvanunu.konsey.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import io.github.samulvanunu.konsey.core.Storage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Arayüz ile [PlaybackService] arasındaki bağlantı (MediaController).
 * Ekranlar [controller] akışını izler; oynatma komutları buradan gider.
 */
object PlayerConnection {

    private var future: ListenableFuture<MediaController>? = null
    private val pending = mutableListOf<(MediaController) -> Unit>()

    private val _controller = MutableStateFlow<MediaController?>(null)
    val controller: StateFlow<MediaController?> = _controller.asStateFlow()

    /** Kaldığın yerden devam için konum kaydı */
    private val resumeListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            lastItemId?.let { id -> Storage.saveResumePosition(id, lastPosition, lastDuration) }
            lastItemId = mediaItem?.mediaId
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) saveCurrent()
        }
    }

    private var lastItemId: String? = null
    private var lastPosition = 0L
    private var lastDuration = 0L

    /** Arayüz her saniye çağırır: geçiş anında doğru konum kaydedilsin diye */
    fun track(player: Player) {
        lastItemId = player.currentMediaItem?.mediaId
        lastPosition = player.currentPosition
        lastDuration = player.duration.coerceAtLeast(0)
    }

    fun saveCurrent() {
        val c = _controller.value ?: return
        val id = c.currentMediaItem?.mediaId ?: return
        Storage.saveResumePosition(id, c.currentPosition, c.duration.coerceAtLeast(0))
    }

    fun connect(context: Context) {
        if (future != null) return
        val app = context.applicationContext
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val f = MediaController.Builder(app, token).buildAsync()
        future = f
        f.addListener({
            val c = runCatching { f.get() }.getOrNull() ?: run {
                future = null
                return@addListener
            }
            c.addListener(resumeListener)
            lastItemId = c.currentMediaItem?.mediaId
            _controller.value = c
            val actions = pending.toList()
            pending.clear()
            actions.forEach { it(c) }
        }, ContextCompat.getMainExecutor(app))
    }

    /** Uygulama arka plana geçince: oynatma serviste sürer, sadece bağlantı bırakılır */
    fun release() {
        saveCurrent()
        _controller.value?.removeListener(resumeListener)
        future?.let { MediaController.releaseFuture(it) }
        future = null
        _controller.value = null
    }

    private fun withController(context: Context, action: (MediaController) -> Unit) {
        val c = _controller.value
        if (c != null) action(c) else {
            pending += action
            connect(context)
        }
    }

    /** Sırayı kurup [startIndex]'teki öğeden (kaldığı yerden) başlatır */
    fun play(context: Context, items: List<MediaItem>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (items.isEmpty()) return
        withController(context) { c ->
            saveCurrent()
            val index = startIndex.coerceIn(0, items.lastIndex)
            val live = PlayerQueue.isLive(items[index])
            val resume = if (live) androidx.media3.common.C.TIME_UNSET else Storage.resumePosition(items[index].mediaId)
            c.shuffleModeEnabled = shuffle
            c.setMediaItems(items, index, resume)
            c.prepare()
            c.play()
        }
    }

    /** Çalan sıranın sonuna ekler; hiçbir şey çalmıyorsa çalmaya başlar */
    fun enqueue(context: Context, item: MediaItem) {
        withController(context) { c ->
            if (c.mediaItemCount == 0) {
                c.setMediaItem(item)
                c.prepare()
                c.play()
            } else {
                c.addMediaItem(item)
            }
        }
    }

    fun stop() {
        saveCurrent()
        _controller.value?.run {
            stop()
            clearMediaItems()
        }
    }
}
