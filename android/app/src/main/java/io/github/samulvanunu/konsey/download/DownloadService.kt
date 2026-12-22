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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import io.github.samulvanunu.konsey.MainActivity
import io.github.samulvanunu.konsey.core.KLog
import io.github.samulvanunu.konsey.core.FileExporter
import io.github.samulvanunu.konsey.core.Format
import io.github.samulvanunu.konsey.core.HistoryEntry
import io.github.samulvanunu.konsey.core.JobStatus
import io.github.samulvanunu.konsey.core.LiveMeter
import io.github.samulvanunu.konsey.core.QualityChoice
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.core.WebGrab
import io.github.samulvanunu.konsey.core.DownloadJob
import io.github.samulvanunu.konsey.core.YtDlp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Kuyruktaki işleri indiren ön plan servisi (aynı anda Ayarlar'daki sayı kadar).
 * Uygulama kapatılsa da indirme bildirimde ilerlemeye devam eder.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())
    private var lastStartId = 0

    /** Yeni indirme eklenince boş yer varsa hemen başlar, öncekinin bitmesini beklemez */
    private val pool = WorkerPool(
        scope = scope,
        limit = { Storage.settings.value.parallelJobs.coerceIn(1, 4) },
        claim = { DownloadQueue.claimNext()?.id },
        run = ::runJob,
        onIdle = { main.post { stopIfIdle() } },
    )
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
        lastStartId = startId
        pool.kick()
        stopIfIdle()
        return START_NOT_STICKY
    }

    /**
     * İş kalmadıysa servisi kapatır. Yalnızca ana iş parçacığında çağrılır; [lastStartId] sayesinde
     * tam o sırada gelen yeni bir indirme isteği varsa sistem servisi kapatmaz.
     */
    private fun stopIfIdle() {
        if (pool.active > 0) return
        if (DownloadQueue.nextQueued() != null) {
            pool.kick()
            return
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(lastStartId)
    }

    private fun runJob(id: String) {
        val job = DownloadQueue.get(id) ?: return
        val settings = Storage.settings.value
        val dir = Storage.jobDir(this, id)
        DownloadQueue.update(id) { it.copy(status = JobStatus.RUNNING, stage = "Konsey ağına bağlanıldı…") }
        notify(job.title, "Bağlanıyor…", 0f, true)

        // Önceki denemede inmiş ama kopyalanamamış dosyalar duruyorsa yeniden indirme, yalnızca kopyala
        if (job.pendingExport && FileExporter.exportable(dir).isNotEmpty()) {
            try {
                exportAndFinish(id, job, dir)
            } catch (t: Throwable) {
                exportFailed(id, job, t)
            }
            return
        }
        if (job.pendingExport) DownloadQueue.update(id) { it.copy(pendingExport = false, failedItems = 0, files = emptyList(), uris = emptyList()) }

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

        val playlist = job.playlistItems?.let { PlaylistTracker(it) }
        val onLine: (YtDlp.Progress) -> Unit = { p ->
            p.saved?.let { playlist?.onSaved(it) }
            onProgress(id, job.title, p)
        }
        // Yeniden denemeden önce temizlik; playlist'te biten videolar korunur ve yalnızca eksikler istenir
        fun clearForRetry() {
            if (playlist?.hasSaved == true) playlist.keepOnlySaved(dir) else dir.deleteRecursively()
        }
        fun retryJob(): DownloadJob =
            if (playlist?.hasSaved == true) job.copy(playlistItems = playlist.remainingItems) else job

        // Canlı kayıtta süre ve boyut: ffmpeg çıktısı buraya gelmediği için dosyadan okunur
        val meterJob = if (job.isLive) scope.launch {
            val meter = LiveMeter()
            while (true) {
                kotlinx.coroutines.delay(2_000)
                val (elapsed, size) = meter.update(dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }) ?: continue
                DownloadQueue.update(id) {
                    if (it.status != JobStatus.RUNNING) it
                    else it.copy(liveElapsed = elapsed, liveSize = size, stage = if (it.stopRequested) it.stage else "")
                }
                if (DownloadQueue.get(id)?.status == JobStatus.RUNNING) notify(job.title, "● CANLI KAYIT  $elapsed  $size", 0f, true)
            }
        } else null

        try {
            val usedFast = settings.fastMode && YtDlp.aria2Ready && !job.isLive
            val request = YtDlp.buildRequest(this, job, settings, dir)
            KLog.i("İndirme", "Başladı: ${job.title} · ${job.url}${if (job.isLive) " · canlı" else ""}")
            KLog.jobStart(id, job.title, job.url, runCatching { request.buildCommand().joinToString(" ") }.getOrDefault("?"))
            try {
                try {
                    YtDlp.execute(request, id, onLine)
                } catch (t: Throwable) {
                    when {
                        // Canlı kayıt kullanıcı tarafından durdurulduysa elde edilen kısım kaydedilir
                        DownloadQueue.get(id)?.stopRequested == true -> Unit
                        // Playlist'te istenen her video indi (hata yalnızca ek bir adımdaydı)
                        playlist?.hasSaved == true && playlist.remaining.isEmpty() -> Unit
                        // YouTube hızlı istemcisi indirmede reddedildiyse normal doğrulamayla bir kez daha
                        job.ytClient.isNotBlank() && DownloadQueue.get(id)?.status != JobStatus.CANCELED -> {
                            clearForRetry()
                            KLog.w("YouTube", "Hızlı istemciyle indirilemedi (${YtDlp.rawError(t)}), normal doğrulamayla yeniden")
                            KLog.jobLine(id, "[KONSEY] Hızlı YouTube istemcisi başarısız → normal doğrulamayla yeniden deneniyor")
                            DownloadQueue.update(id) { it.copy(stage = "YouTube doğrulaması yapılıyor…", percent = 0f, ytClient = "", infoFile = "") }
                            val retry = YtDlp.buildRequest(this, retryJob().copy(ytClient = "", infoFile = ""), settings, dir)
                            YtDlp.execute(retry, id, onLine)
                        }
                        // Hızlı indirici (aria2c) bu sitede sorun çıkardıysa normal indiriciyle bir kez daha
                        usedFast && DownloadQueue.get(id)?.status != JobStatus.CANCELED && !YtDlp.needsLogin(YtDlp.rawError(t)) -> {
                            clearForRetry()
                            KLog.w("İndirme", "Hızlı indirici başarısız, normal indiriciyle yeniden: ${YtDlp.rawError(t)}")
                            KLog.jobLine(id, "[KONSEY] Hızlı indirme başarısız → normal indiriciyle yeniden deneniyor")
                            DownloadQueue.update(id) { it.copy(stage = "Normal indiriciyle yeniden deneniyor…", percent = 0f) }
                            val retry = YtDlp.buildRequest(this, retryJob(), settings, dir, fast = false)
                            YtDlp.execute(retry, id, onLine)
                        }
                        // TikTok: çerezsiz olmadıysa giriş çerezi + tarayıcı kimliğiyle bir kez daha dene
                        DownloadQueue.get(id)?.status != JobStatus.CANCELED && YtDlp.shouldRetryWithCookies(this, job.url, t) -> {
                            clearForRetry()
                            DownloadQueue.update(id) { it.copy(stage = "Hesap oturumuyla yeniden deneniyor…") }
                            KLog.w("İndirme", "Çerezsiz denendi, hesap oturumuyla yeniden deneniyor: ${job.url}")
                            KLog.jobLine(id, "[KONSEY] İlk deneme başarısız: ${YtDlp.rawError(t)} → hesap oturumuyla yeniden deneniyor")
                            val retry = YtDlp.buildRequest(this, retryJob(), settings, dir, withCookies = true)
                            YtDlp.execute(retry, id, onLine)
                        }
                        else -> throw t
                    }
                }
            } catch (t: Throwable) {
                Storage.noteSessionError(job.url, YtDlp.rawError(t))
                val c = DownloadQueue.get(id)
                if (c?.status == JobStatus.CANCELED || c?.stopRequested == true) throw t
                if (playlist != null) {
                    // Listeden bir video bile indiyse onu sakla; eksikler iş kartında ve geçmişte yazar.
                    // Yedek yöntem burada kullanılmaz: sayfadan tek video yakalar, liste indirilmiş gibi görünürdü.
                    if (!playlist.hasSaved) throw t
                    playlist.keepOnlySaved(dir)
                    val missing = playlist.remaining.size
                    DownloadQueue.update(id) { it.copy(failedItems = missing) }
                    KLog.w("İndirme", "Playlist eksik tamamlandı, indirilemeyen: $missing · ${YtDlp.rawError(t)}")
                    KLog.jobLine(id, "[KONSEY] İndirilemeyen sıra numaraları: ${playlist.remainingItems}\n${t.message.orEmpty().take(4000)}")
                } else {
                    // Site yt-dlp'yi engellediyse: sayfayı telefonun tarayıcı motoruyla açıp oradan indir
                    if (!WebGrab.eligible(job.url) || job.isLive) throw t
                    if (!webFallback(id, job, dir, t)) throw t
                }
            }
            limitJob?.cancel()
            meterJob?.cancel()
            if (DownloadQueue.get(id)?.stopRequested == true) {
                YtDlp.reapChildren(id) // ffmpeg dosyayı kapatmadan kopyalama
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
            exportAndFinish(id, job, dir)
        } catch (t: Throwable) {
            limitJob?.cancel()
            meterJob?.cancel()
            if (DownloadQueue.get(id)?.status == JobStatus.CANCELED) YtDlp.reapChildren(id)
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

    /** İnen dosyaları kalıcı klasöre taşır ve işi bitirir. Kopyalanamayanlar silinmez, "Tekrar dene" ile kopyalanır. */
    private fun exportAndFinish(id: String, job: DownloadJob, dir: java.io.File) {
        DownloadQueue.update(id) { it.copy(status = JobStatus.PROCESSING, stage = "Dosyalar kaydediliyor…", percent = 100f) }
        val cur = DownloadQueue.get(id) ?: job
        val sub = if (cur.isLive || cur.channel.isNotBlank()) Storage.liveSubFolder(cur.channel) else ""
        val result = Storage.exportJobFiles(this, dir, sub)
        val files = cur.files + result.saved.map { it.first }
        val uris = cur.uris + result.saved.map { it.second }
        DownloadQueue.update(id) { it.copy(files = files, uris = uris) }
        if (result.failed.isNotEmpty()) {
            exportFailed(id, cur, result.cause)
            return
        }
        if (files.isEmpty()) error("İndirme tamamlandı ama dosya bulunamadı.")

        DownloadQueue.update(id) { it.copy(status = JobStatus.DONE, pendingExport = false, error = null, stage = "", speed = "", eta = "") }
        record(id, ok = true, error = null, files = files, uris = uris)
        KLog.i("İndirme", "Tamamlandı: ${cur.title} → ${files.joinToString()}")
        KLog.jobEnd(id, ok = true, note = files.joinToString())
        val missing = if (cur.failedItems > 0) " · ${cur.failedItems} video indirilemedi" else ""
        doneNotification(cur.title, "[OK] ${files.size} dosya kaydedildi$missing", ok = true)
    }

    private fun exportFailed(id: String, job: DownloadJob, cause: Throwable?) {
        val why = if (FileExporter.isStorageFull(cause)) "Depolama dolu. Yer açıp" else "Dosya kaydedilemedi (${cause?.message ?: "bilinmeyen hata"})."
        val msg = "$why \"Tekrar dene\"ye bas; video yeniden inmez."
        KLog.e("İndirme", "Kopyalanamadı: ${job.title} · $cause")
        KLog.jobEnd(id, ok = false, error = cause)
        DownloadQueue.update(id) { it.copy(status = JobStatus.FAILED, pendingExport = true, error = msg, stage = "", speed = "", eta = "") }
        record(id, ok = false, error = msg, files = emptyList())
        doneNotification(job.title, "[HATA] $msg", ok = false)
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
                        // aria2c özeti birkaç satırdır; hız yalnızca birinde yazar
                        speed = p.speed.ifBlank { j.speed },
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
