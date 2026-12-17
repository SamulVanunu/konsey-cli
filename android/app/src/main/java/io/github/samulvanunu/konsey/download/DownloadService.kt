package io.github.samulvanunu.konsey.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import io.github.samulvanunu.konsey.MainActivity
import io.github.samulvanunu.konsey.core.KLog
import io.github.samulvanunu.konsey.core.Format
import io.github.samulvanunu.konsey.core.HistoryEntry
import io.github.samulvanunu.konsey.core.JobStatus
import io.github.samulvanunu.konsey.core.QualityChoice
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.core.WebGrab
import io.github.samulvanunu.konsey.core.DownloadJob
import io.github.samulvanunu.konsey.core.YtDlp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Kuyruktaki işleri sırayla indiren ön plan servisi.
 * Uygulama kapatılsa da indirme bildirimde ilerlemeye devam eder.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var worker: Job? = null
    private var lastNotify = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notif = progressNotification("Operasyon hazırlanıyor…", null, 0f, indeterminate = true)
        ServiceCompat.startForeground(
            this,
            NOTIF_PROGRESS,
            notif,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        if (worker?.isActive != true) {
            worker = scope.launch { processQueue() }
        }
        return START_NOT_STICKY
    }

    private suspend fun processQueue() {
        // Aynı anda en fazla N indirme; her işçi sıradan bir iş alır, bitince sonrakine geçer
        do {
            val n = Storage.settings.value.parallelJobs.coerceIn(1, 4)
            kotlinx.coroutines.coroutineScope {
                repeat(n) {
                    launch {
                        while (true) {
                            val job = DownloadQueue.claimNext() ?: break
                            runJob(job.id)
                        }
                    }
                }
            }
        } while (DownloadQueue.nextQueued() != null)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun runJob(id: String) {
        val job = DownloadQueue.get(id) ?: return
        val settings = Storage.settings.value
        val dir = Storage.jobDir(this, id)
        DownloadQueue.update(id) { it.copy(status = JobStatus.RUNNING, stage = "Konsey ağına bağlanıldı…") }
        notify(job.title, "Bağlanıyor…", 0f, true)

        // Sadece Wi-Fi: mobil veride (ya da bağlantı yokken) bekle
        if (job.wifiOnly) {
            val cm = getSystemService(android.net.ConnectivityManager::class.java)
            var waited = false
            while (cm.activeNetwork == null || cm.isActiveNetworkMetered) {
                if (DownloadQueue.get(id)?.status == JobStatus.CANCELED) return
                if (!waited) {
                    waited = true
                    DownloadQueue.update(id) { it.copy(stage = "Wi-Fi bekleniyor…") }
                    notify(job.title, "Wi-Fi bekleniyor… (sadece Wi-Fi açık)", 0f, true)
                }
                Thread.sleep(10_000)
            }
            if (waited) DownloadQueue.update(id) { it.copy(stage = "Konsey ağına bağlanıldı…") }
        }

        // Canlı kayıtta süre sınırı: dolunca "durdur ve kaydet"
        val limitJob = if (job.isLive && job.extras.liveLimitMin > 0) scope.launch {
            kotlinx.coroutines.delay(job.extras.liveLimitMin * 60_000L)
            DownloadQueue.stopLive(id)
        } else null

        try {
            val usedFast = settings.fastMode && YtDlp.aria2Ready && !job.isLive
            val request = YtDlp.buildRequest(this, job, settings, dir)
            KLog.i("İndirme", "Başladı: ${job.title} · ${job.url}${if (job.isLive) " · canlı" else ""}")
            KLog.jobStart(id, job.title, job.url, runCatching { request.buildCommand().joinToString(" ") }.getOrDefault("?"))
            try {
                try {
                    YtDlp.execute(request, id) { p -> onProgress(id, job.title, p) }
                } catch (t: Throwable) {
                    when {
                        // Canlı kayıt kullanıcı tarafından durdurulduysa elde edilen kısım kaydedilir
                        DownloadQueue.get(id)?.stopRequested == true -> Unit
                        // YouTube hızlı istemcisi indirmede reddedildiyse normal doğrulamayla bir kez daha
                        job.ytClient.isNotBlank() && DownloadQueue.get(id)?.status != JobStatus.CANCELED -> {
                            dir.deleteRecursively()
                            KLog.w("YouTube", "Hızlı istemciyle indirilemedi (${YtDlp.rawError(t)}), normal doğrulamayla yeniden")
                            KLog.jobLine(id, "[KONSEY] Hızlı YouTube istemcisi başarısız → normal doğrulamayla yeniden deneniyor")
                            DownloadQueue.update(id) { it.copy(stage = "YouTube doğrulaması yapılıyor…", percent = 0f, ytClient = "") }
                            val retry = YtDlp.buildRequest(this, job.copy(ytClient = ""), settings, dir)
                            YtDlp.execute(retry, id) { p -> onProgress(id, job.title, p) }
                        }
                        // Hızlı indirici (aria2c) bu sitede sorun çıkardıysa normal indiriciyle bir kez daha
                        usedFast && DownloadQueue.get(id)?.status != JobStatus.CANCELED && !YtDlp.needsLogin(YtDlp.rawError(t)) -> {
                            dir.deleteRecursively()
                            KLog.w("İndirme", "Hızlı indirici başarısız, normal indiriciyle yeniden: ${YtDlp.rawError(t)}")
                            KLog.jobLine(id, "[KONSEY] Hızlı indirme başarısız → normal indiriciyle yeniden deneniyor")
                            DownloadQueue.update(id) { it.copy(stage = "Normal indiriciyle yeniden deneniyor…", percent = 0f) }
                            val retry = YtDlp.buildRequest(this, job, settings, dir, fast = false)
                            YtDlp.execute(retry, id) { p -> onProgress(id, job.title, p) }
                        }
                        // TikTok: çerezsiz olmadıysa giriş çerezi + tarayıcı kimliğiyle bir kez daha dene
                        DownloadQueue.get(id)?.status != JobStatus.CANCELED && YtDlp.shouldRetryWithCookies(this, job.url, t) -> {
                            dir.deleteRecursively()
                            DownloadQueue.update(id) { it.copy(stage = "Hesap oturumuyla yeniden deneniyor…") }
                            KLog.w("İndirme", "Çerezsiz denendi, hesap oturumuyla yeniden deneniyor: ${job.url}")
                            KLog.jobLine(id, "[KONSEY] İlk deneme başarısız: ${YtDlp.rawError(t)} → hesap oturumuyla yeniden deneniyor")
                            val retry = YtDlp.buildRequest(this, job, settings, dir, withCookies = true)
                            YtDlp.execute(retry, id) { p -> onProgress(id, job.title, p) }
                        }
                        else -> throw t
                    }
                }
            } catch (t: Throwable) {
                // Site yt-dlp'yi engellediyse: sayfayı telefonun tarayıcı motoruyla açıp oradan indir
                val c = DownloadQueue.get(id)
                if (!WebGrab.eligible(job.url) || job.isLive || c?.status == JobStatus.CANCELED || c?.stopRequested == true) throw t
                if (!webFallback(id, job, dir, t)) throw t
            }
            limitJob?.cancel()
            if (DownloadQueue.get(id)?.stopRequested == true) {
                // Yarım kalan parçalar oynatılabilir (MPEG-TS); .part uzantısını kaldır
                dir.walkTopDown().filter { it.isFile && it.name.endsWith(".part") }.forEach { f ->
                    f.renameTo(java.io.File(f.parentFile, f.name.removeSuffix(".part")))
                }
            }

            if (DownloadQueue.get(id)?.status == JobStatus.CANCELED) {
                KLog.i("İndirme", "İptal edildi: ${job.title}")
                KLog.jobEnd(id, ok = false, note = "(iptal)")
                dir.deleteRecursively()
                return
            }
            DownloadQueue.update(id) { it.copy(status = JobStatus.PROCESSING, stage = "Dosyalar kaydediliyor…", percent = 100f) }
            val cur = DownloadQueue.get(id) ?: job
            val sub = if (cur.isLive || cur.channel.isNotBlank()) Storage.liveSubFolder(cur.channel) else ""
            val exported = Storage.exportJobFiles(this, dir, sub)
            if (exported.isEmpty()) error("İndirme tamamlandı ama dosya bulunamadı.")
            val files = exported.map { it.first }
            val uris = exported.map { it.second }

            DownloadQueue.update(id) { it.copy(status = JobStatus.DONE, files = files, uris = uris, stage = "", speed = "", eta = "") }
            record(id, ok = true, error = null, files = files, uris = uris)
            KLog.i("İndirme", "Tamamlandı: ${cur.title} → ${files.joinToString()}")
            KLog.jobEnd(id, ok = true, note = files.joinToString())
            doneNotification(job.title, "[OK] ${files.size} dosya kaydedildi", ok = true)
        } catch (t: Throwable) {
            limitJob?.cancel()
            dir.deleteRecursively()
            if (DownloadQueue.get(id)?.status == JobStatus.CANCELED) {
                KLog.jobEnd(id, ok = false, note = "(iptal)")
                return
            }
            val msg = YtDlp.cleanError(t)
            KLog.e("İndirme", "Hata: ${job.title} · ${job.url} · ${YtDlp.rawError(t)}")
            KLog.jobEnd(id, ok = false, error = t)
            DownloadQueue.update(id) { it.copy(status = JobStatus.FAILED, error = msg, stage = "") }
            record(id, ok = false, error = msg, files = emptyList())
            doneNotification(job.title, "[HATA] $msg", ok = false)
        }
    }

    /** Tarayıcı yedek yöntemi (YouTube hariç tüm siteler). true: dosya [dir] içine indi */
    private fun webFallback(id: String, job: DownloadJob, dir: java.io.File, cause: Throwable): Boolean {
        if (job.quality == QualityChoice.ThumbnailOnly) return false
        KLog.w("Yedek", "yt-dlp indiremedi (${YtDlp.rawError(cause)}), tarayıcı yöntemi deneniyor")
        KLog.jobLine(id, "[KONSEY] yt-dlp başarısız: ${YtDlp.rawError(cause)} → tarayıcı yöntemiyle deneniyor")
        DownloadQueue.update(id) { it.copy(status = JobStatus.RUNNING, stage = "Yedek yöntemle deneniyor…", percent = 0f, error = null) }
        notify(job.title, "Yedek yöntemle deneniyor…", 0f, true)
        val media = runCatching { kotlinx.coroutines.runBlocking { WebGrab.extract(this@DownloadService, job.url) } }.getOrNull()
            ?: return false
        val cur0 = DownloadQueue.get(id)
        if (cur0 == null || cur0.titlePending || cur0.title.startsWith("http") || cur0.title.contains(".com/")) {
            DownloadQueue.update(id) { it.copy(title = media.title, thumbnail = media.thumbnail.ifBlank { it.thumbnail }, titlePending = false) }
        }
        val title = DownloadQueue.get(id)?.title ?: media.title
        dir.deleteRecursively()
        dir.mkdirs()
        val name = Storage.safeFolder(media.title).take(80)
        val canceled = { DownloadQueue.get(id)?.status == JobStatus.CANCELED }
        val progress = { pct: Float, speed: String, eta: Long ->
            DownloadQueue.update(id) { j ->
                if (j.status == JobStatus.CANCELED) j else j.copy(
                    status = JobStatus.RUNNING, stage = "",
                    percent = if (pct >= 0) pct.coerceIn(0f, 100f) else j.percent,
                    speed = speed, eta = if (eta > 0) Format.secondsToStamp(eta.toDouble()) else "",
                )
            }
            val now = System.currentTimeMillis()
            if (now - lastNotify > 700) {
                lastNotify = now
                notify(title, String.format(Locale.US, "%.1f%%  %s", pct.coerceAtLeast(0f), speed), pct, pct < 0)
            }
        }
        fun fetchVideo(target: java.io.File): java.io.File =
            if (media.isHls) {
                YtDlp.downloadHls(media.urls.first(), media.userAgent, media.pageUrl, target, id) { p -> onProgress(id, title, p) }
                target.parentFile?.listFiles()?.firstOrNull { it.isFile && it.name.startsWith(target.nameWithoutExtension) } ?: target
            } else WebGrab.downloadFile(media, target, canceled, progress)
        return try {
            when (val q = job.quality) {
                is QualityChoice.Audio -> {
                    val tmp = java.io.File(dir, ".yedek").apply { mkdirs() }
                    val video = fetchVideo(java.io.File(tmp, "$name.mp4"))
                    DownloadQueue.update(id) { it.copy(status = JobStatus.PROCESSING, stage = "Ses ayrıştırılıyor…") }
                    YtDlp.convertLocalToAudio(video, q.format, dir, id)
                    tmp.deleteRecursively()
                }
                else -> fetchVideo(java.io.File(dir, "$name.mp4"))
            }
            KLog.i("Yedek", "${media.site}: yedek yöntemle indirildi · ${media.title.take(60)}")
            KLog.jobLine(id, "[KONSEY] Yedek yöntemle indirildi (${media.site})")
            true
        } catch (t: Throwable) {
            KLog.e("Yedek", "Yedek yöntem de başarısız: ${t.message}")
            KLog.jobLine(id, "[KONSEY] Yedek yöntem de başarısız: ${t.message}")
            false
        }
    }

    private fun onProgress(id: String, title: String, p: YtDlp.Progress) {
                p.meta?.let { m ->
                    val (t, thumb, site, ch) = m
                    DownloadQueue.update(id) { j ->
                        var n = j
                        if (j.isLive && ch.isNotBlank() && j.channel.isBlank()) n = n.copy(channel = ch)
                        if (j.titlePending && t.isNotBlank()) n = n.copy(
                            title = t,
                            thumbnail = thumb.takeIf { it.startsWith("http") } ?: j.thumbnail,
                            platform = Format.platformName(site, j.url),
                            titlePending = false,
                        )
                        n
                    }
                    return
                }
                val stage = p.stage
                DownloadQueue.update(id) { j ->
                    if (j.status == JobStatus.CANCELED) j
                    else if (j.isLive) j.copy(
                        status = JobStatus.RUNNING,
                        liveSize = p.liveSize.ifBlank { j.liveSize },
                        liveElapsed = p.liveElapsed.ifBlank { j.liveElapsed },
                        speed = p.speed.ifBlank { j.speed },
                        stage = if (j.stopRequested) "Kayıt durduruluyor…" else "",
                    )
                    else if (stage != null) j.copy(status = JobStatus.PROCESSING, stage = stage)
                    else if (p.percent >= 0f) j.copy(
                        status = JobStatus.RUNNING,
                        percent = p.percent.coerceIn(0f, 100f),
                        speed = p.speed,
                        eta = if (p.etaSeconds > 0) Format.secondsToStamp(p.etaSeconds.toDouble()) else "",
                        stage = "",
                    ) else j
                }
                val now = System.currentTimeMillis()
                if (now - lastNotify > 700) {
                    lastNotify = now
                    val live = DownloadQueue.get(id)?.isLive == true
                    val text = when {
                        live -> "● CANLI KAYIT  ${p.liveElapsed}  ${p.liveSize}".trim()
                        stage != null -> stage
                        else -> String.format(Locale.US, "%.1f%%  %s", p.percent.coerceAtLeast(0f), p.speed)
                    }
                    notify(title, text, p.percent, stage != null || live)
                }
    }

    private fun record(id: String, ok: Boolean, error: String?, files: List<String>, uris: List<String> = emptyList()) {
        recordEntry(id, ok, error, files, uris)
        io.github.samulvanunu.konsey.widget.KonseyWidget.refresh(this)
    }

    private fun recordEntry(id: String, ok: Boolean, error: String?, files: List<String>, uris: List<String>) {
        val j = DownloadQueue.get(id) ?: return
        Storage.appendHistory(
            HistoryEntry(
                id = System.currentTimeMillis(),
                url = j.url,
                title = j.title,
                platform = j.platform,
                detail = j.detail,
                kind = when {
                    j.extras.clip != null -> "clip"
                    j.quality is QualityChoice.Audio -> "audio"
                    j.quality == QualityChoice.ThumbnailOnly -> "thumbnail"
                    else -> "video"
                },
                ok = ok,
                error = error,
                timestamp = System.currentTimeMillis(),
                files = files,
                uris = uris,
                thumbnail = j.thumbnail,
                live = j.isLive || j.channel.isNotBlank(),
                channel = j.channel,
            )
        )
    }

    // ---------- Bildirimler ----------

    private fun contentIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_DOWNLOADS, true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun progressNotification(title: String, text: String?, percent: Float, indeterminate: Boolean): Notification {
        val queued = DownloadQueue.activeCount
        return NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setSubText(if (queued > 1) "$queued operasyon" else null)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(contentIntent())
            .setProgress(100, percent.toInt().coerceIn(0, 100), indeterminate)
            .build()
    }

    private fun notify(title: String, text: String, percent: Float, indeterminate: Boolean) {
        runCatching {
            val running = DownloadQueue.runningCount
            val (t, x) = if (running > 1) "$running indirme sürüyor" to "$title · $text" else title to text
            NotificationManagerCompat.from(this).notify(NOTIF_PROGRESS, progressNotification(t, x, percent, indeterminate))
        }
    }

    private fun doneNotification(title: String, text: String, ok: Boolean) {
        val n = NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(if (ok) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(contentIntent())
            .build()
        runCatching { NotificationManagerCompat.from(this).notify((System.currentTimeMillis() % 100000).toInt() + 100, n) }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_PROGRESS = "konsey_progress"
        const val CHANNEL_DONE = "konsey_done"
        const val CHANNEL_LIVE = "konsey_live"
        const val CHANNEL_UPDATE = "konsey_update"
        const val NOTIF_PROGRESS = 42

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_PROGRESS, "İndirme ilerlemesi", NotificationManager.IMPORTANCE_LOW)
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DONE, "Tamamlanan operasyonlar", NotificationManager.IMPORTANCE_DEFAULT)
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_LIVE, "Canlı yayınlar (başladı / sona erdi)", NotificationManager.IMPORTANCE_HIGH)
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_UPDATE, "Uygulama güncellemeleri", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }
}
