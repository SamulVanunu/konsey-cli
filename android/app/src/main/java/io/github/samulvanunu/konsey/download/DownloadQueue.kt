package io.github.samulvanunu.konsey.download

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import io.github.samulvanunu.konsey.core.DownloadJob
import io.github.samulvanunu.konsey.core.Extras
import io.github.samulvanunu.konsey.core.JobStatus
import io.github.samulvanunu.konsey.core.QualityChoice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/** Uygulama genelindeki indirme kuyruğu. Arayüz bu akışı izler, DownloadService sırayla işler. */
object DownloadQueue {

    private val _jobs = MutableStateFlow<List<DownloadJob>>(emptyList())
    val jobs: StateFlow<List<DownloadJob>> = _jobs.asStateFlow()

    fun enqueue(
        context: Context,
        url: String,
        title: String,
        thumbnail: String,
        platform: String,
        quality: QualityChoice,
        extras: Extras,
        playlistItems: String? = null,
        isLive: Boolean = false,
        wifiOnly: Boolean = io.github.samulvanunu.konsey.core.Storage.settings.value.wifiOnly,
        titlePending: Boolean = false,
        channel: String = "",
        ytClient: String = "",
        infoFile: String = "",
    ): DownloadJob {
        val job = DownloadJob(
            id = UUID.randomUUID().toString(),
            url = url,
            title = title,
            thumbnail = thumbnail,
            platform = platform,
            quality = quality,
            extras = extras,
            playlistItems = playlistItems,
            isLive = isLive,
            wifiOnly = wifiOnly,
            titlePending = titlePending,
            channel = channel,
            ytClient = ytClient,
            infoFile = infoFile,
        )
        _jobs.update { it + job }
        ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        return job
    }

    fun nextQueued(): DownloadJob? = _jobs.value.firstOrNull { it.status == JobStatus.QUEUED }

    /** Paralel indirmede iki işçinin aynı işi almaması için sıradakini atomik olarak üstlenir */
    @Synchronized
    fun claimNext(): DownloadJob? {
        val j = nextQueued() ?: return null
        update(j.id) { it.copy(status = JobStatus.RUNNING, stage = "Konsey ağına bağlanıldı…") }
        return j
    }

    val runningCount: Int get() = _jobs.value.count { it.status == JobStatus.RUNNING || it.status == JobStatus.PROCESSING }

    fun update(id: String, transform: (DownloadJob) -> DownloadJob) {
        _jobs.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }

    fun get(id: String): DownloadJob? = _jobs.value.firstOrNull { it.id == id }

    fun cancel(id: String) {
        val job = get(id) ?: return
        when (job.status) {
            JobStatus.QUEUED -> update(id) { it.copy(status = JobStatus.CANCELED) }
            JobStatus.RUNNING, JobStatus.PROCESSING -> {
                update(id) { it.copy(status = JobStatus.CANCELED) }
                io.github.samulvanunu.konsey.core.YtDlp.cancel(id)
            }
            else -> Unit
        }
    }

    /** Canlı kaydı durdurur; o ana kadar kaydedilen kısım dosya olarak saklanır */
    fun stopLive(id: String) {
        val job = get(id) ?: return
        if (!job.isLive || job.status !in setOf(JobStatus.RUNNING, JobStatus.PROCESSING, JobStatus.QUEUED)) return
        if (job.status == JobStatus.QUEUED) {
            update(id) { it.copy(status = JobStatus.CANCELED) }
            return
        }
        update(id) { it.copy(stopRequested = true, stage = "Kayıt durduruluyor…") }
        io.github.samulvanunu.konsey.core.YtDlp.cancel(id)
    }

    fun retry(context: Context, id: String) {
        val job = get(id) ?: return
        update(id) { it.copy(status = JobStatus.QUEUED, percent = 0f, error = null, stage = "", speed = "", eta = "", stopRequested = false, liveSize = "", liveElapsed = "", failedItems = if (it.pendingExport) it.failedItems else 0) }
        ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
    }

    fun clearFinished() {
        _jobs.update { list -> list.filter { it.status == JobStatus.QUEUED || it.status == JobStatus.RUNNING || it.status == JobStatus.PROCESSING } }
    }

    val activeCount: Int
        get() = _jobs.value.count { it.status == JobStatus.QUEUED || it.status == JobStatus.RUNNING || it.status == JobStatus.PROCESSING }
}
