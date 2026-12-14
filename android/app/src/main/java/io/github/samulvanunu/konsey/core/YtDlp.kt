package io.github.samulvanunu.konsey.core

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * src/ytdlp.mjs'in Android karşılığı. yt-dlp, Python, ffmpeg ve QuickJS
 * youtubedl-android kütüphanesiyle APK'nın içinde gelir.
 */
object YtDlp {

    private const val FILE_MARK = "__KONSEY_FILE__|"
    private val speedRegex = Regex("""at\s+(~?\s*[\d.]+\s*[KMGT]?i?B/s)""")

    @Volatile
    var initError: String? = null
        private set

    @Volatile
    var ready: Boolean = false
        private set

    private val initLatch = CountDownLatch(1)

    /** İlk açılışta Python/yt-dlp paketleri açılır; arka planda çağrılmalı. */
    fun init(context: Context) {
        try {
            YoutubeDL.getInstance().init(context)
            FFmpeg.getInstance().init(context)
            ready = true
        } catch (e: Exception) {
            initError = e.message ?: e.toString()
        } finally {
            initLatch.countDown()
        }
    }

    /** Motor hazır olana kadar bekler (IO iş parçacığında çağrılır). */
    fun ensureReady() {
        initLatch.await(120, TimeUnit.SECONDS)
        if (!ready) throw IllegalStateException("İndirme motoru başlatılamadı: ${initError ?: "zaman aşımı"}")
    }

    fun version(context: Context): String? =
        runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()

    /** konsey --update karşılığı */
    suspend fun update(context: Context): String = withContext(Dispatchers.IO) {
        ensureReady()
        val status = YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
        when (status) {
            YoutubeDL.UpdateStatus.DONE -> "Güncellendi: ${version(context) ?: "?"}"
            YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Zaten güncel: ${version(context) ?: "?"}"
            else -> "Güncelleme tamamlandı"
        }
    }

    private fun baseRequest(url: String, context: Context): YoutubeDLRequest {
        ensureReady()
        val req = YoutubeDLRequest(url)
        req.addOption("--no-warnings")
        req.addOption("--cache-dir", File(context.cacheDir, "ytdlp-cache").absolutePath)
        Storage.cookiesFile(context)?.let { req.addOption("--cookies", it.absolutePath) }
        return req
    }

    // ---------- Bilgi çekme ----------

    suspend fun probe(context: Context, url: String): ProbeResult = withContext(Dispatchers.IO) {
        val req = baseRequest(url, context)
        req.addOption("--dump-single-json")
        req.addOption("--flat-playlist")
        val out = YoutubeDL.getInstance().execute(req, null, null).out
        val data = JSONObject(out.trim().lineSequence().last { it.isNotBlank() })

        val entries = data.optJSONArray("entries")
        if (data.str("_type") == "playlist" && entries != null && entries.length() > 0) {
            ProbeResult.Playlist(parsePlaylist(data, entries, url))
        } else {
            ProbeResult.Single(fetchSingle(context, url))
        }
    }

    suspend fun fetchSingle(context: Context, url: String): VideoInfo = withContext(Dispatchers.IO) {
        val req = baseRequest(url, context)
        req.addOption("--dump-single-json")
        req.addOption("--no-playlist")
        val out = YoutubeDL.getInstance().execute(req, null, null).out
        parseVideo(JSONObject(out.trim().lineSequence().last { it.isNotBlank() }), url)
    }

    private fun parsePlaylist(data: JSONObject, entries: JSONArray, url: String): PlaylistInfo {
        val list = mutableListOf<PlaylistEntry>()
        for (i in 0 until entries.length()) {
            val e = entries.optJSONObject(i) ?: continue
            val id = e.str("id") ?: ""
            val eUrl = e.str("url")?.takeIf { it.startsWith("http") }
                ?: e.str("webpage_url")
                ?: "https://www.youtube.com/watch?v=$id"
            list += PlaylistEntry(
                index = i + 1,
                id = id,
                title = e.str("title") ?: "Video #${i + 1}",
                duration = e.num("duration"),
                url = eUrl,
            )
        }
        return PlaylistInfo(
            id = data.str("id") ?: "",
            title = data.str("title") ?: "Oynatma Listesi",
            uploader = data.str("uploader") ?: data.str("channel") ?: "",
            webpageUrl = data.str("webpage_url") ?: url,
            entries = list,
        )
    }

    /** fetchSingleVideoInfo'nun birebir karşılığı: dikey videoda kısa kenar (genişlik) çözünürlük sayılır */
    fun parseVideo(info: JSONObject, url: String): VideoInfo {
        val formats = info.optJSONArray("formats") ?: JSONArray()
        var bestAudio = 0L
        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            val ac = f.str("acodec")
            val vc = f.str("vcodec")
            if (ac != null && ac != "none" && (vc == null || vc == "none")) {
                val sz = f.size()
                if (sz > bestAudio) bestAudio = sz
            }
        }

        data class Cand(val res: Resolution, val tbr: Double)
        val map = LinkedHashMap<Int, Cand>()
        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            val vc = f.str("vcodec")
            val h = f.num("height")?.toInt() ?: continue
            if (vc == null || vc == "none" || h <= 0) continue
            val w = f.num("width")?.toInt()
            val vertical = w != null && h > w
            val res = if (vertical) w!! else h
            val size = f.size() + if (f.str("acodec") == "none") bestAudio else 0L
            val tbr = f.num("tbr") ?: 0.0
            val prev = map[res]
            if (prev == null || tbr > prev.tbr) {
                map[res] = Cand(
                    Resolution(res, w, h, vertical, f.num("fps") ?: 0.0, size),
                    tbr,
                )
            }
        }
        val resolutions = map.values.map { it.res }.sortedByDescending { it.height }

        val subs = info.optJSONObject("subtitles")?.keys()?.asSequence()?.toList().orEmpty()
        val autoSubs = info.optJSONObject("automatic_captions")?.keys()?.asSequence()?.toList().orEmpty()

        val chapters = mutableListOf<Chapter>()
        info.optJSONArray("chapters")?.let { arr ->
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                chapters += Chapter(
                    title = c.str("title") ?: "Bölüm ${i + 1}",
                    start = c.num("start_time") ?: 0.0,
                    end = c.num("end_time") ?: 0.0,
                )
            }
        }

        return VideoInfo(
            id = info.str("id") ?: "",
            title = info.str("title") ?: "Medya",
            uploader = info.str("uploader") ?: info.str("channel") ?: info.str("extractor_key") ?: "",
            duration = info.num("duration"),
            extractor = info.str("extractor_key") ?: info.str("extractor") ?: "",
            webpageUrl = info.str("webpage_url") ?: url,
            thumbnail = info.str("thumbnail") ?: "",
            resolutions = resolutions,
            bestAudioSize = bestAudio,
            hasSubtitles = subs.isNotEmpty() || autoSubs.isNotEmpty(),
            subLangs = subs.take(12),
            chapters = chapters,
        )
    }

    // ---------- İndirme ----------

    /** buildDownloadArgs'ın birebir karşılığı */
    fun buildRequest(context: Context, job: DownloadJob, settings: KonseySettings, outDir: File): YoutubeDLRequest {
        outDir.mkdirs()
        val req = baseRequest(job.url, context)
        val template = FilenameTemplates.byId(
            if (job.playlistItems != null && settings.filenameTemplateId == "clean") "playlist_indexed" else settings.filenameTemplateId
        ).template
        req.addOption("--newline")
        req.addOption("--progress")
        req.addOption("--no-mtime")
        req.addOption("--print", "after_move:$FILE_MARK%(filepath)s")
        req.addOption("-o", File(outDir, template).absolutePath)

        if (job.playlistItems != null) {
            req.addOption("--yes-playlist")
            req.addOption("--playlist-items", job.playlistItems)
        } else {
            req.addOption("--no-playlist")
        }

        val q = job.quality
        val ex = job.extras
        when (q) {
            QualityChoice.ThumbnailOnly -> {
                req.addOption("--skip-download")
                req.addOption("--write-thumbnail")
                req.addOption("--convert-thumbnails", "png")
            }
            is QualityChoice.Audio -> {
                req.addOption("-x")
                req.addOption("--audio-format", q.format)
                req.addOption("--audio-quality", "0")
                if (settings.embedThumbnailOnAudio && q.format != "wav") req.addOption("--embed-thumbnail")
            }
            is QualityChoice.Video -> {
                req.addOption("-f", "bestvideo+bestaudio/best")
                // yt-dlp "res:N" sıralayıcısı dikey videoda kısa kenarı baz alır
                q.height?.let { req.addOption("-S", "res:$it") }
                req.addOption("--merge-output-format", "mp4")
            }
        }

        if (ex.clip != null && q != QualityChoice.ThumbnailOnly) {
            req.addOption("--download-sections", ex.clip.sectionArg)
            if (ex.exactCut) req.addOption("--force-keyframes-at-cuts")
        }

        if (ex.downloadSubs && q != QualityChoice.ThumbnailOnly) {
            req.addOption("--ignore-errors")
            req.addOption("--sleep-subtitles", "1")
            req.addOption("--write-subs")
            if (ex.autoSubs) req.addOption("--write-auto-subs")
            req.addOption("--sub-langs", ex.subLangs.ifBlank { settings.subtitleLangs })
            req.addOption("--convert-subs", "srt")
            if (ex.embedSubs && q is QualityChoice.Video) req.addOption("--embed-subs")
        }

        if (ex.saveThumbnail && q != QualityChoice.ThumbnailOnly) {
            req.addOption("--write-thumbnail")
            req.addOption("--convert-thumbnails", "png")
        }

        if (settings.embedMetadata && q != QualityChoice.ThumbnailOnly) req.addOption("--embed-metadata")
        if (ex.sponsorBlock && q != QualityChoice.ThumbnailOnly) {
            req.addOption("--sponsorblock-remove", "sponsor,selfpromo")
        }
        return req
    }

    data class Progress(val percent: Float, val etaSeconds: Long, val speed: String, val stage: String?)

    /**
     * İndirmeyi çalıştırır; tamamlanınca yt-dlp'nin kaydettiği dosyaların yollarını döndürür.
     * İptal için [cancel] aynı job.id ile çağrılır.
     */
    fun execute(request: YoutubeDLRequest, processId: String, onProgress: (Progress) -> Unit): List<String> {
        val response = YoutubeDL.getInstance().execute(request, processId) { percent, eta, line ->
            val stage = when {
                line.startsWith("[Merger]") || line.startsWith("[ExtractAudio]") ||
                    line.startsWith("[VideoConvertor]") || line.startsWith("[FixupM3u8]") ->
                    "Ses ve görüntü birleştiriliyor / dönüştürülüyor…"
                line.contains("Writing video subtitles") -> "Altyazılar kaydediliyor…"
                line.contains("Writing thumbnail") || line.startsWith("[ThumbnailsConvertor]") -> "Kapak görseli kaydediliyor…"
                line.startsWith("[SponsorBlock]") || line.startsWith("[ModifyChapters]") -> "SponsorBlock kesimleri uygulanıyor…"
                else -> null
            }
            val speed = speedRegex.find(line)?.groupValues?.get(1)?.replace(" ", "") ?: ""
            onProgress(Progress(percent, eta, speed, stage))
        }
        return response.out.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith(FILE_MARK) }
            .map { it.removePrefix(FILE_MARK).trim() }
            .filter { it.isNotEmpty() && it != "NA" }
            .toList()
    }

    fun cancel(processId: String) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
    }

    /** yt-dlp'nin uzun hata çıktısından okunur tek satır üretir */
    fun cleanError(t: Throwable): String {
        val msg = t.message ?: t.toString()
        val err = msg.lineSequence().map { it.trim() }.filter { it.startsWith("ERROR:") }.toList()
        val text = (err.lastOrNull() ?: msg.lineSequence().lastOrNull { it.isNotBlank() } ?: msg)
            .removePrefix("ERROR:").trim()
        return when {
            "Sign in" in text || "login" in text.lowercase() || "cookies" in text.lowercase() ->
                "Giriş gerekli. Ayarlar'dan çerez dosyası (cookies.txt) ekleyin."
            "Unsupported URL" in text -> "Bu bağlantı desteklenmiyor."
            "Unable to resolve host" in text || "Failed to resolve" in text || "Network is unreachable" in text ->
                "İnternet bağlantısı yok."
            else -> text.take(300)
        }
    }

    // ---------- JSON yardımcıları ----------

    private fun JSONObject.str(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }

    private fun JSONObject.num(key: String): Double? =
        if (!has(key) || isNull(key)) null else optDouble(key).takeIf { !it.isNaN() }

    private fun JSONObject.size(): Long =
        (num("filesize") ?: num("filesize_approx") ?: 0.0).toLong()
}
