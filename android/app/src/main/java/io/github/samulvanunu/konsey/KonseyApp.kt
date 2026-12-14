package io.github.samulvanunu.konsey

import android.app.Application
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.core.YtDlp
import io.github.samulvanunu.konsey.download.DownloadService
import kotlin.concurrent.thread

class KonseyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Storage.init(this)
        DownloadService.ensureChannels(this)
        // yt-dlp + Python + ffmpeg + QuickJS paketleri ilk açılışta birkaç saniye sürebilir
        thread(name = "konsey-engine-init") {
            YtDlp.init(this)
            // TikTok/Instagram gibi siteler sık değişir: motoru günde en fazla bir kez sessizce güncelle
            YtDlp.autoUpdateIfDue(this)
        }
    }
}
