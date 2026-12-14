package io.github.samulvanunu.konsey.core

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.samulvanunu.konsey.MainActivity
import io.github.samulvanunu.konsey.download.DownloadService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * "Canlı listem": kullanıcının takip ettiği canlı yayınlar.
 * Arka planda (WatchWorker) düzenli denetlenir; yayın bitince ya da başlayınca bildirim gönderilir.
 */
object LiveWatch {

    private val _items = MutableStateFlow<List<LiveItem>>(emptyList())
    val items: StateFlow<List<LiveItem>> = _items.asStateFlow()

    private lateinit var file: File

    fun init(context: Context) {
        file = File(context.filesDir, "live.json")
        _items.value = load()
    }

    private fun load(): List<LiveItem> = runCatching {
        if (!file.exists()) return emptyList()
        val arr = JSONArray(file.readText())
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            LiveItem(
                id = o.optString("id"),
                url = o.optString("url"),
                title = o.optString("title"),
                channel = o.optString("channel"),
                thumbnail = o.optString("thumbnail"),
                status = o.optString("status", "not_live"),
                addedAt = o.optLong("addedAt"),
                lastChecked = o.optLong("lastChecked"),
            )
        }
    }.getOrDefault(emptyList())

    @Synchronized
    private fun save(list: List<LiveItem>) {
        _items.value = list
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("url", it.url)
                    .put("title", it.title)
                    .put("channel", it.channel)
                    .put("thumbnail", it.thumbnail)
                    .put("status", it.status)
                    .put("addedAt", it.addedAt)
                    .put("lastChecked", it.lastChecked)
            )
        }
        runCatching { file.writeText(arr.toString()) }
    }

    fun contains(id: String) = _items.value.any { it.id == id }

    /** Listeye ekler; zaten varsa bilgilerini günceller */
    fun add(info: VideoInfo) {
        val id = info.id.ifBlank { info.webpageUrl }
        val item = LiveItem(
            id = id,
            url = info.webpageUrl,
            title = info.title,
            channel = info.uploader,
            thumbnail = info.thumbnail,
            status = info.liveStatus,
            addedAt = System.currentTimeMillis(),
            lastChecked = System.currentTimeMillis(),
        )
        save(listOf(item) + _items.value.filterNot { it.id == id })
    }

    fun remove(id: String) = save(_items.value.filterNot { it.id == id })

    fun clearEnded() = save(_items.value.filterNot { it.isEnded })

    /**
     * Canlı ya da yaklaşan yayınları denetler ve durum değişikliklerinde bildirim gönderir.
     * IO iş parçacığında çağrılmalı (her yayın için yt-dlp çalışır).
     * Dönüş: durumu değişen yayın sayısı.
     */
    fun checkAll(context: Context, notify: Boolean = Storage.settings.value.liveNotifications): Int {
        var changed = 0
        _items.value.filter { !it.isEnded }.forEach { item ->
            val status = YtDlp.liveStatus(context, item.url) ?: return@forEach
            val now = System.currentTimeMillis()
            val current = _items.value.firstOrNull { it.id == item.id } ?: return@forEach
            if (status != current.status) {
                changed++
                if (notify) {
                    when {
                        current.isOn && status != "is_live" -> notifyLive(context, current, ended = true)
                        current.isUpcoming && status == "is_live" -> notifyLive(context, current, ended = false)
                    }
                }
            }
            save(_items.value.map { if (it.id == item.id) it.copy(status = status, lastChecked = now) else it })
        }
        return changed
    }

    private fun notifyLive(context: Context, item: LiveItem, ended: Boolean) {
        val open = PendingIntent.getActivity(
            context, item.id.hashCode(),
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, DownloadService.CHANNEL_LIVE)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(if (ended) "Yayın sona erdi" else "Yayın başladı")
            .setContentText(item.title)
            .setSubText(item.channel.ifBlank { null })
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                if (ended) "${item.title}\nCanlı yayın bitti. Kaydı birkaç dakika içinde normal video olarak indirebilirsin."
                else "${item.title}\nŞimdi canlı: izlemek ya da kaydetmek için dokun."
            ))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(5000 + (item.id.hashCode() and 0xFFF), n) }
    }
}
