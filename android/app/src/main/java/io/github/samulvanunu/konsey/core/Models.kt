package io.github.samulvanunu.konsey.core

data class Resolution(
    val height: Int,          // kısa kenar (dikey videoda genişlik)
    val rawWidth: Int?,
    val rawHeight: Int,
    val isVertical: Boolean,
    val fps: Double,
    val estBytes: Long,
)

data class Chapter(val title: String, val start: Double, val end: Double)

data class VideoInfo(
    val id: String,
    val title: String,
    val uploader: String,
    val duration: Double?,
    val extractor: String,
    val webpageUrl: String,
    val thumbnail: String,
    val resolutions: List<Resolution>,
    val bestAudioSize: Long,
    val hasSubtitles: Boolean,
    val subLangs: List<String>,
    val chapters: List<Chapter>,
    /** is_live / is_upcoming / was_live / not_live */
    val liveStatus: String = "not_live",
    /** Canlı yayını doğrudan izlemek için HLS (m3u8) adresi */
    val hlsUrl: String? = null,
    /** YouTube: analizde kullanılan hızlı oynatıcı istemcisi (indirmede de aynısı kullanılır) */
    val ytClient: String = "",
    /** YouTube: analizin saklanan yanıtı; indirme bununla ikinci sorgu yapmadan başlar */
    val infoFile: String = "",
) {
    val platform: String get() = Format.platformName(extractor, webpageUrl)
    val isLive: Boolean get() = liveStatus == "is_live" || liveStatus == "is_upcoming"
}

data class PlaylistEntry(
    val index: Int,
    val id: String,
    val title: String,
    val duration: Double?,
    val url: String,
)

data class PlaylistInfo(
    val id: String,
    val title: String,
    val uploader: String,
    val webpageUrl: String,
    val entries: List<PlaylistEntry>,
)

sealed class ProbeResult {
    data class Single(val info: VideoInfo) : ProbeResult()
    data class Playlist(val info: PlaylistInfo) : ProbeResult()
}

sealed class QualityChoice {
    /** height == null → en yüksek kalite (otomatik) */
    data class Video(val height: Int? = null) : QualityChoice()
    data class Audio(val format: String) : QualityChoice()
    data object ThumbnailOnly : QualityChoice()

    val label: String
        get() = when (this) {
            is Video -> if (height == null) "En yüksek" else "${height}p"
            is Audio -> format.uppercase()
            ThumbnailOnly -> "Kapak"
        }
    val kind: String
        get() = when (this) {
            is Video -> "video"
            is Audio -> "audio"
            ThumbnailOnly -> "thumbnail"
        }
}

data class Extras(
    val clip: ClipInfo? = null,
    val exactCut: Boolean = false,
    val downloadSubs: Boolean = false,
    val subLangs: String = "tr,en",
    val autoSubs: Boolean = true,
    val embedSubs: Boolean = false,
    val saveThumbnail: Boolean = false,
    val sponsorBlock: Boolean = false,
    /** Canlı yayın kaydı: 0 = sınırsız, aksi halde dakika */
    val liveLimitMin: Int = 0,
    val liveUpcoming: Boolean = false,
)

data class KonseySettings(
    val theme: String = "konsey",
    val filenameTemplateId: String = "clean",
    val defaultAudioFormat: String = "mp3",
    val audioToMusic: Boolean = true,
    val subtitleLangs: String = "tr,en",
    val autoSubtitles: Boolean = true,
    val embedMetadata: Boolean = true,
    val embedThumbnailOnAudio: Boolean = true,
    val sponsorBlockRemove: Boolean = false,
    val clipboardAutoDetect: Boolean = true,
    val hasCookies: Boolean = false,
    val autoUpdateEngine: Boolean = true,
    val nightlyEngine: Boolean = true,
    val loggedInSites: Set<String> = emptySet(),
    /** Çerezi duran ama sitenin kabul etmediği oturumlar */
    val rejectedSites: Set<String> = emptySet(),
    val autoCheckAppUpdate: Boolean = true,
    val liveNotifications: Boolean = true,
    /** "dark" / "light" / "system" */
    val appearance: String = "dark",
    /** Mobil veride indirme bekletilir */
    val wifiOnly: Boolean = false,
    /** Ayrıntılı kayıt: yt-dlp'nin tüm çıktısı (ilerleme dahil) ve --verbose */
    val verboseLog: Boolean = false,
    /**
     * Hızlı indirme: aria2c ile dosyayı parçalara bölüp çoklu bağlantıyla indir.
     * Kapalı gelir: YouTube'da yt-dlp'nin kendi indiricisi daha hızlı (telefonda 40 sn'ye karşı 48 sn).
     */
    val fastMode: Boolean = false,
    /** Parçalı (HLS/DASH) videolarda aynı anda indirilecek parça sayısı */
    val fragments: Int = 8,
    /** Aynı anda kaç indirme çalışsın */
    val parallelJobs: Int = 2,
    /** Ekolayzer ön ayarı: normal / bass / vocal / treble / night / rock */
    val eqPreset: String = "normal",
    /** Ses yükseltme (milibel, 0–1200) */
    val loudnessMb: Int = 0,
    /** Bas güçlendirme (0–1000) */
    val bassStrength: Int = 0,
)

/** Kitaplık çalma listesi: geçmiş kayıtlarının kimlikleri, sıralı */
data class UserPlaylist(val id: Long, val name: String, val entryIds: List<Long>, val createdAt: Long)

data class HistoryEntry(
    val id: Long,
    val url: String,
    val title: String,
    val platform: String,
    val detail: String,      // "1080p · MP4", "MP3", "Kesit 00:05 → 00:15"
    val kind: String,        // video | audio | thumbnail | clip
    val ok: Boolean,
    val error: String?,
    val timestamp: Long,
    val files: List<String>,
    /** files ile aynı sırada, oynatıcının açtığı içerik adresleri (content://…) */
    val uris: List<String> = emptyList(),
    val thumbnail: String = "",
    /** false: geçmiş temizlendi ama dosya Kitaplık'ta kalır */
    val inHistory: Boolean = true,
    /** Canlı yayın kaydı */
    val live: Boolean = false,
    /** Kanal adı (canlı kayıtlar kanal klasörüne ayrılır) */
    val channel: String = "",
)

enum class JobStatus { QUEUED, RUNNING, PROCESSING, DONE, FAILED, CANCELED }

data class DownloadJob(
    val id: String,
    val url: String,
    val title: String,
    val thumbnail: String,
    val platform: String,
    val quality: QualityChoice,
    val extras: Extras,
    val playlistItems: String? = null,
    val status: JobStatus = JobStatus.QUEUED,
    val percent: Float = 0f,
    val speed: String = "",
    val eta: String = "",
    val stage: String = "",
    val error: String? = null,
    val files: List<String> = emptyList(),
    val uris: List<String> = emptyList(),
    val isLive: Boolean = false,
    /** Canlı kayıtta "Durdur ve kaydet" istendi */
    val stopRequested: Boolean = false,
    val liveSize: String = "",
    val liveElapsed: String = "",
    /** Mobil veride beklet */
    val wifiOnly: Boolean = false,
    /** Toplu indirme: başlık indirme başlayınca yt-dlp'den gelir */
    val titlePending: Boolean = false,
    /** Kanal / yükleyen (canlı kayıt klasörü için) */
    val channel: String = "",
    /** YouTube hızlı istemcisi ("" = yt-dlp varsayılanı) */
    val ytClient: String = "",
    /** Playlist: listeden indirilemeyen video sayısı (silinmiş, gizli vb.) */
    val failedItems: Int = 0,
    /** İndirme bitti ama dosya kalıcı klasöre kopyalanamadı; "Tekrar dene" yeniden indirmeden kopyalar */
    val pendingExport: Boolean = false,
    /** Analizin saklanan yanıtı ("" = yok) */
    val infoFile: String = "",
) {
    val detail: String
        get() = buildList {
            add(
                when (quality) {
                    is QualityChoice.Video -> "${quality.label} · MP4"
                    is QualityChoice.Audio -> quality.label
                    QualityChoice.ThumbnailOnly -> "Kapak PNG"
                }
            )
            extras.clip?.let { add("Kesit ${it.display}") }
            playlistItems?.let { items -> add("${items.split(',').size} video") }
            if (failedItems > 0) add("$failedItems video indirilemedi")
        }.joinToString(" · ")
}

object FilenameTemplates {
    data class Template(val id: String, val label: String, val template: String)

    val all = listOf(
        Template("clean", "Sade başlık", "%(title).150B.%(ext)s"),
        Template("channel_folder", "Kanal klasörü", "%(uploader,channel|Unknown).60B/%(title).150B.%(ext)s"),
        Template("dated", "Tarih + başlık", "%(upload_date>%Y-%m-%d,release_date>%Y-%m-%d|Tarihsiz)s - %(title).150B.%(ext)s"),
        Template("channel_dated", "Kanal + tarih", "%(uploader,channel|Unknown).60B/%(upload_date>%Y-%m-%d|0000-00-00)s_%(title).150B [%(id)s].%(ext)s"),
        Template("playlist_indexed", "Playlist sıralı", "%(playlist_title|Single).60B/%(playlist_index|00)02d - %(title).150B.%(ext)s"),
    )

    fun byId(id: String): Template = all.firstOrNull { it.id == id } ?: all.first()
}

/** "Canlı listem": izlenmek / takip edilmek üzere kaydedilen canlı yayınlar */
data class LiveItem(
    val id: String,
    val url: String,
    val title: String,
    val channel: String,
    val thumbnail: String,
    /** is_live / is_upcoming / was_live / post_live / not_live */
    val status: String,
    val addedAt: Long,
    val lastChecked: Long = 0L,
) {
    val isOn: Boolean get() = status == "is_live"
    val isUpcoming: Boolean get() = status == "is_upcoming"
    val isEnded: Boolean get() = !isOn && !isUpcoming
}
