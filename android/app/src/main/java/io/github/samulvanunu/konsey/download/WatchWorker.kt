package io.github.samulvanunu.konsey.download

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.samulvanunu.konsey.MainActivity
import io.github.samulvanunu.konsey.core.KLog
import io.github.samulvanunu.konsey.core.AppUpdater
import io.github.samulvanunu.konsey.core.LiveWatch
import io.github.samulvanunu.konsey.core.Storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Arka plan denetimi (yaklaşık 15 dakikada bir, uygulama kapalıyken de):
 * - Canlı listesindeki yayınlar: başladı / sona erdi bildirimi
 * - Yeni KONSEY sürümü: güncelleme bildirimi (6 saatte bir denetlenir)
 */
class WatchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        Storage.markWorkerRun()
        KLog.d("Arka plan", "Denetim çalıştı")
        runCatching {
            if (LiveWatch.items.value.any { !it.isEnded }) LiveWatch.checkAll(ctx)
        }.onFailure { KLog.w("Arka plan", "Canlı denetimi başarısız: ${it.message}") }
        runCatching {
            AppUpdater.autoCheck(ctx, intervalMs = 60L * 60 * 1000) // arka planda saatte bir
            val state = AppUpdater.state.value
            if (state is AppUpdater.State.Available) {
                KLog.i("Arka plan", "Yeni sürüm bulundu: ${state.release.version}")
                notifyUpdate(ctx, state.release)
            }
        }.onFailure { KLog.w("Arka plan", "Sürüm denetimi başarısız: ${it.message}") }
        Result.success()
    }

    companion object {
        private const val NAME = "konsey-watch"

        /** Ayarlar'dan "Şimdi denetle": arka plan işini hemen bir kez çalıştırır */
        fun runNow(context: Context) {
            WorkManager.getInstance(context).enqueue(
                androidx.work.OneTimeWorkRequestBuilder<WatchWorker>().build()
            )
        }

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<WatchWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** Aynı sürüm için yalnızca bir kez bildirir */
        fun notifyUpdate(context: Context, release: AppUpdater.Release) {
            val prefs = Storage.prefs()
            if (prefs.getString("notifiedVersion", null) == release.version) return
            val open = PendingIntent.getActivity(
                context, 77,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val n = NotificationCompat.Builder(context, DownloadService.CHANNEL_UPDATE)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("KONSEY Mobil ${release.version} çıktı")
                .setContentText("Güncellemek için dokun (şu an v${AppUpdater.currentVersion}).")
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
            val ok = runCatching { NotificationManagerCompat.from(context).notify(4242, n) }.isSuccess
            if (ok) prefs.edit().putString("notifiedVersion", release.version).apply()
        }
    }
}
