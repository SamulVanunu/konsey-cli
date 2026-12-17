package io.github.samulvanunu.konsey.core

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.samulvanunu.konsey.download.DownloadService

/**
 * Arka plan bildirimleri (güncelleme, canlı yayın) bazı telefonlarda, özellikle Xiaomi/Redmi/POCO'da,
 * pil kısıtlaması ve "otomatik başlatma" kapalıyken çalışmaz. Bu yardımcılar teşhis ve düzeltme için.
 */
object BackgroundHelp {

    val isXiaomi: Boolean
        get() = Build.MANUFACTURER.lowercase().let { it.contains("xiaomi") || it.contains("redmi") || it.contains("poco") }

    fun isIgnoringBattery(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /** "Pil kısıtlamasını kaldır" sistem penceresi */
    @SuppressLint("BatteryLife")
    fun requestIgnoreBattery(context: Context) {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
        val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        runCatching { context.startActivity(direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .recoverCatching { context.startActivity(list.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Xiaomi "Otomatik başlatma" ekranı; yoksa uygulama bilgileri */
    fun openAutostart(context: Context) {
        val candidates = listOf(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            ComponentName("com.miui.securitycenter", "com.miui.powercenter.PowerSettings"),
        )
        for (c in candidates) {
            val ok = runCatching {
                context.startActivity(Intent().setComponent(c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (ok) return
        }
        openAppDetails(context)
    }

    fun openAppDetails(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** Bildirimlerin gerçekten göründüğünü denemek için */
    fun testNotification(context: Context): Boolean {
        val n = NotificationCompat.Builder(context, DownloadService.CHANNEL_UPDATE)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("KONSEY bildirim testi")
            .setContentText("Bunu görüyorsan güncelleme ve canlı yayın bildirimleri gelebilir.")
            .setAutoCancel(true)
            .build()
        return runCatching { NotificationManagerCompat.from(context).notify(4343, n) }.isSuccess &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** "12 dk önce" gibi */
    fun ago(ms: Long): String {
        if (ms <= 0) return "hiç çalışmadı"
        val min = (System.currentTimeMillis() - ms) / 60_000
        return when {
            min < 1 -> "az önce"
            min < 60 -> "$min dk önce"
            min < 60 * 24 -> "${min / 60} saat önce"
            else -> "${min / (60 * 24)} gün önce"
        }
    }
}
