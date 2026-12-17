package io.github.samulvanunu.konsey

import android.app.Application
import io.github.samulvanunu.konsey.core.KLog
import io.github.samulvanunu.konsey.core.LiveWatch
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.download.WatchWorker
import io.github.samulvanunu.konsey.core.YtDlp
import io.github.samulvanunu.konsey.download.DownloadService
import kotlin.concurrent.thread

class KonseyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Storage.init(this)
        KLog.init(this)
        LiveWatch.init(this)
        DownloadService.ensureChannels(this)
        // yt-dlp + Python + ffmpeg + QuickJS paketleri ilk açılışta birkaç saniye sürebilir
        WatchWorker.schedule(this)
        thread(name = "konsey-engine-init") {
            YtDlp.init(this)
            // TikTok/Instagram gibi siteler sık değişir: motoru günde en fazla bir kez sessizce güncelle
            YtDlp.autoUpdateIfDue(this)
        }
    }
}
