package io.github.samulvanunu.konsey.player

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import io.github.samulvanunu.konsey.core.HistoryEntry
import io.github.samulvanunu.konsey.core.Storage

/**
 * Geçmiş kayıtlarından oynatıcı sırası (MediaItem) üretir.
 * Denetleyici → servis arasında adres (localConfiguration) taşınmadığı için
 * adres ve altyazılar requestMetadata'da gönderilir, serviste [restore] ile geri kurulur.
 */
object PlayerQueue {

    private const val EXTRA_SUB_URIS = "konsey.subUris"
    private const val EXTRA_SUB_LANGS = "konsey.subLangs"
    const val EXTRA_ENTRY_ID = "konsey.entryId"
    const val EXTRA_FILE_NAME = "konsey.fileName"
    const val EXTRA_LIVE = "konsey.live"

    /** Canlı yayını doğrudan izlemek için (HLS akışı, hiçbir şey indirilmez) */
    fun liveItem(info: io.github.samulvanunu.konsey.core.VideoInfo): MediaItem? {
        val hls = info.hlsUrl ?: return null
        val extras = Bundle().apply {
            putBoolean(EXTRA_LIVE, true)
            putString(EXTRA_FILE_NAME, info.title)
        }
        val uri = Uri.parse(hls)
        return MediaItem.Builder()
            .setMediaId(hls)
            .setUri(uri)
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(info.title)
                    .setArtist(listOf(info.uploader, "● CANLI").filter { it.isNotBlank() }.joinToString(" · "))
                    .setArtworkUri(info.thumbnail.takeIf { it.isNotBlank() }?.let(Uri::parse))
                    .setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO)
                    .setExtras(extras)
                    .build()
            )
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).setExtras(extras).build())
            .build()
    }

    fun isLive(item: MediaItem?): Boolean =
        item?.mediaMetadata?.extras?.getBoolean(EXTRA_LIVE) == true ||
            item?.requestMetadata?.extras?.getBoolean(EXTRA_LIVE) == true

    /** Çalan öğenin dosya adı (paylaşımda gerçek adla görünsün diye) */
    fun fileName(item: MediaItem?): String =
        item?.mediaMetadata?.extras?.getString(EXTRA_FILE_NAME)
            ?: item?.requestMetadata?.extras?.getString(EXTRA_FILE_NAME)
            ?: (item?.mediaMetadata?.title?.toString() ?: "KONSEY") + if (isAudio(item)) ".mp3" else ".mp4"

    private val subtitleExt = setOf("srt", "vtt")

    /** Bir kayıttan oynatılabilir MediaItem (dosya bulunamazsa null). IO iş parçacığında çağrılmalı. */
    fun itemFor(context: Context, entry: HistoryEntry): MediaItem? =
        itemFor(context, entry.id, entry.title, entry.platform, entry.files, entry.uris, entry.thumbnail)

    fun itemFor(
        context: Context,
        entryId: Long,
        title: String,
        platform: String,
        files: List<String>,
        uris: List<String>,
        thumbnail: String,
    ): MediaItem? {
        val playable = Storage.findPlayable(context, files, uris) ?: return null

        // Aynı indirmede gelen altyazılar: "Başlık.tr.srt" → dil "tr"
        val subs = files.mapIndexedNotNull { i, rel ->
            val name = rel.substringAfterLast('/')
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext !in subtitleExt) return@mapIndexedNotNull null
            val uri = uris.getOrNull(i)?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
            val lang = name.removeSuffix(".$ext").substringAfterLast('.', "").takeIf { it.length in 2..8 } ?: "und"
            uri to lang
        }

        val extras = Bundle().apply {
            putStringArrayList(EXTRA_SUB_URIS, ArrayList(subs.map { it.first }))
            putStringArrayList(EXTRA_SUB_LANGS, ArrayList(subs.map { it.second }))
            putLong(EXTRA_ENTRY_ID, entryId)
            putString(EXTRA_FILE_NAME, playable.name)
        }
        val id = playable.uri.toString()
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(platform.ifBlank { "KONSEY" })
            .setAlbumTitle("KONSEY Mobil")
            .setArtworkUri(thumbnail.takeIf { it.isNotBlank() }?.let(Uri::parse))
            .setMediaType(if (playable.isAudio) MediaMetadata.MEDIA_TYPE_MUSIC else MediaMetadata.MEDIA_TYPE_VIDEO)
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(playable.uri)
            .setMediaMetadata(metadata)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(playable.uri).setExtras(extras).build())
            .setSubtitleConfigurations(subtitleConfigs(subs))
            .build()
    }

    private fun subtitleConfigs(subs: List<Pair<String, String>>): List<MediaItem.SubtitleConfiguration> =
        subs.mapIndexed { i, (uri, lang) ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(uri))
                .setMimeType(if (uri.endsWith(".vtt")) MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP)
                .setLanguage(lang)
                .setLabel(lang.uppercase())
                .setSelectionFlags(if (i == 0) C.SELECTION_FLAG_DEFAULT else 0)
                .build()
        }

    /** Serviste: denetleyiciden gelen öğeyi adres ve altyazılarıyla yeniden kurar */
    fun restore(item: MediaItem): MediaItem {
        if (item.localConfiguration != null) return item
        val uri = item.requestMetadata.mediaUri ?: Uri.parse(item.mediaId)
        val extras = item.requestMetadata.extras ?: item.mediaMetadata.extras
        val subUris = extras?.getStringArrayList(EXTRA_SUB_URIS).orEmpty()
        val subLangs = extras?.getStringArrayList(EXTRA_SUB_LANGS).orEmpty()
        val subs = subUris.mapIndexed { i, u -> u to (subLangs.getOrNull(i) ?: "und") }
        val b = item.buildUpon()
            .setUri(uri)
            .setSubtitleConfigurations(subtitleConfigs(subs))
        if (extras?.getBoolean(EXTRA_LIVE) == true) b.setMimeType(MimeTypes.APPLICATION_M3U8)
        return b.build()
    }

    fun isAudio(item: MediaItem?): Boolean =
        item?.mediaMetadata?.mediaType == MediaMetadata.MEDIA_TYPE_MUSIC
}
