package io.github.samulvanunu.konsey.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import io.github.samulvanunu.konsey.MainActivity
import io.github.samulvanunu.konsey.core.Storage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Arka planda oynatma: uygulamadan çıkılsa ya da ekran kapansa da çalmaya devam eder.
 * Bildirim, kilit ekranı ve kulaklık tuşları Media3 MediaSession üzerinden otomatik çalışır.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var fx: AudioFx? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true) // kulaklık çıkınca durdur
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()

        // Ekolayzer / bas / ses yükseltme: oturum kimliğini biz verip efektleri ona bağlarız
        runCatching {
            val sid = Util.generateAudioSessionIdV21(this)
            player.setAudioSessionId(sid)
            fx = AudioFx(sid)
        }
        scope.launch { Storage.settings.collect { s -> fx?.apply(s) } }

        // Uyku zamanlayıcısı
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                if (SleepTimer.state.value.endOfItem && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    player.pause()
                    SleepTimer.cancel()
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED && SleepTimer.state.value.endOfItem) SleepTimer.cancel()
            }
        })
        scope.launch {
            SleepTimer.state.collectLatest { st ->
                if (st.endsAt <= 0L) return@collectLatest
                val wait = st.endsAt - System.currentTimeMillis()
                if (wait > 0) delay(wait)
                // Son 5 sn'de sesi yavaşça kıs
                val p = session?.player ?: return@collectLatest
                if (p.isPlaying) {
                    val v0 = p.volume
                    for (i in 10 downTo 1) {
                        p.volume = v0 * i / 10f
                        delay(400)
                    }
                    p.pause()
                    p.volume = v0
                }
                SleepTimer.cancel()
            }
        }

        val openApp = PendingIntent.getActivity(
            this, 1,
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(object : MediaSession.Callback {
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> =
                    Futures.immediateFuture(mediaItems.map { PlayerQueue.restore(it) }.toMutableList())
            })
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Uygulama son kullanılanlardan kaydırılınca: çalmıyorsa servisi kapat */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        fx?.release()
        fx = null
        SleepTimer.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
