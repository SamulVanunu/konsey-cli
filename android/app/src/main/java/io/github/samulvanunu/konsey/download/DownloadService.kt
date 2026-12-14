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
import io.github.samulvanunu.konsey.core.Format
import io.github.samulvanunu.konsey.core.HistoryEntry
import io.github.samulvanunu.konsey.core.JobStatus
import io.github.samulvanunu.konsey.core.QualityChoice
import io.github.samulvanunu.konsey.core.Storage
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

    private fun processQueue() {
        while (true) {
            val job = DownloadQueue.nextQueued() ?: break
            runJob(job.id)
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun runJob(id: String) {
        val job = DownloadQueue.get(id) ?: return
        val settings = Storage.settings.value
        val dir = Storage.jobDir(this, id)
        DownloadQueue.update(id) { it.copy(status = JobStatus.RUNNING, stage = "Konsey ağına bağlanıldı…") }
        notify(job.title, "Bağlanıyor…", 0f, true)

        try {
            val request = YtDlp.buildRequest(this, job, settings, dir)
            YtDlp.execute(request, id) { p ->
                val stage = p.stage
                DownloadQueue.update(id) { j ->
                    if (j.status == JobStatus.CANCELED) j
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
                    val text = stage ?: String.format(Locale.US, "%.1f%%  %s", p.percent.coerceAtLeast(0f), p.speed)
                    notify(job.title, text, p.percent, stage != null)
                }
            }

            if (DownloadQueue.get(id)?.status == JobStatus.CANCELED) {
                dir.deleteRecursively()
                return
            }
            DownloadQueue.update(id) { it.copy(status = JobStatus.PROCESSING, stage = "Dosyalar kaydediliyor…", percent = 100f) }
            val exported = Storage.exportJobFiles(this, dir)
            if (exported.isEmpty()) error("İndirme tamamlandı ama dosya bulunamadı.")
            val files = exported.map { it.first }
            val uris = exported.map { it.second }

            DownloadQueue.update(id) { it.copy(status = JobStatus.DONE, files = files, uris = uris, stage = "", speed = "", eta = "") }
            record(id, ok = true, error = null, files = files, uris = uris)
            doneNotification(job.title, "[OK] ${files.size} dosya kaydedildi", ok = true)
        } catch (t: Throwable) {
            dir.deleteRecursively()
            if (DownloadQueue.get(id)?.status == JobStatus.CANCELED) return
            val msg = YtDlp.cleanError(t)
            DownloadQueue.update(id) { it.copy(status = JobStatus.FAILED, error = msg, stage = "") }
            record(id, ok = false, error = msg, files = emptyList())
            doneNotification(job.title, "[HATA] $msg", ok = false)
        }
    }

    private fun record(id: String, ok: Boolean, error: String?, files: List<String>, uris: List<String> = emptyList()) {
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
            NotificationManagerCompat.from(this).notify(NOTIF_PROGRESS, progressNotification(title, text, percent, indeterminate))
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
        }
    }
}
