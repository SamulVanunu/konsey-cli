package io.github.samulvanunu.konsey.core

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import io.github.samulvanunu.konsey.download.SavedFile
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

    private val speedRegex = Regex("""at\s+(~?\s*[\d.]+\s*[KMGT]?i?B/s)""")

    @Volatile
    var initError: String? = null
        private set

    @Volatile
    var ready: Boolean = false
        private set

    /** Hızlı indirici (aria2c) kullanılabilir mi */
    @Volatile
    var aria2Ready: Boolean = false
        private set

    private val initLatch = CountDownLatch(1)

    /** İlk açılışta Python/yt-dlp paketleri açılır; arka planda çağrılmalı. */
    fun init(context: Context) {
        try {
            YoutubeDL.getInstance().init(context)
            FFmpeg.getInstance().init(context)
            aria2Ready = runCatching { com.yausername.aria2c.Aria2c.getInstance().init(context) }
                .onFailure { KLog.w("Motor", "aria2c başlatılamadı, normal indirici kullanılacak: ${it.message}") }
                .isSuccess
            ready = true
            KLog.i("Motor", "Hazır · yt-dlp ${runCatching { YoutubeDL.getInstance().version(context) }.getOrNull() ?: "?"}")
        } catch (e: Exception) {
            initError = e.message ?: e.toString()
            KLog.e("Motor", "Başlatılamadı", e)
        } finally {
            initLatch.countDown()
        }
    }

    /** Motor hazır olana kadar bekler (IO iş parçacığında çağrılır). */
    fun ensureReady() {
        initLatch.await(120, TimeUnit.SECONDS)
        if (!ready) throw IllegalStateException("İndirme motoru başlatılamadı: ${initError ?: "zaman aşımı"}")
        // Arka planda otomatik güncelleme sürüyorsa bitmesini bekle (en fazla 90 sn)
        var waited = 0
        while (updating && waited < 900) {
            Thread.sleep(100)
            waited++
        }
    }

    fun version(context: Context): String? =
        runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()

    /** konsey --update karşılığı. Nightly kanalı site değişikliklerine (TikTok vb.) çok daha hızlı yetişir. */
    suspend fun update(context: Context, nightly: Boolean = true): String = withContext(Dispatchers.IO) {
        ensureReady()
        val channel = if (nightly) YoutubeDL.UpdateChannel.NIGHTLY else YoutubeDL.UpdateChannel.STABLE
        val status = YoutubeDL.getInstance().updateYoutubeDL(context, channel)
        Storage.markEngineUpdated()
        when (status) {
            YoutubeDL.UpdateStatus.DONE -> "Güncellendi: ${version(context) ?: "?"}"
            YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Zaten güncel: ${version(context) ?: "?"}"
            else -> "Güncelleme tamamlandı"
        }
    }

    /** Uygulama açılışında en fazla günde bir kez sessizce günceller. */
    fun autoUpdateIfDue(context: Context) {
        val s = Storage.settings.value
        if (!s.autoUpdateEngine || !ready) return
        if (System.currentTimeMillis() - Storage.lastEngineUpdate() < 20L * 60 * 60 * 1000) return
        updating = true
        try {
            val channel = if (s.nightlyEngine) YoutubeDL.UpdateChannel.NIGHTLY else YoutubeDL.UpdateChannel.STABLE
            YoutubeDL.getInstance().updateYoutubeDL(context, channel)
            Storage.markEngineUpdated()
        } catch (t: Throwable) {
            KLog.w("Motor", "Otomatik güncelleme yapılamadı: ${t.message?.take(300) ?: t}")
            // Ağ yoksa bir sonraki açılışta tekrar denenir
        } finally {
            updating = false
        }
    }

    @Volatile
    var updating: Boolean = false
        private set

    /**
     * withCookies: null = siteye göre karar ver. TikTok herkese açık videolarda çerezsiz denenir
     * (çerezle gelen istek, tarayıcı kimliği tutmazsa 403 alıyor); giriş gerekirse çerez + kimlikle yeniden denenir.
     */
    private fun baseRequest(url: String, context: Context, withCookies: Boolean? = null): YoutubeDLRequest {
        ensureReady()
        val req = YoutubeDLRequest(url)
        req.addOption("--no-warnings")
        // Kalıcı önbellek: YouTube doğrulama (JS) sonuçları burada tutulur; cacheDir'i
        // telefon temizleyicileri siliyordu ve her seferinde 1 dakikalık çözüm baştan yapılıyordu
        req.addOption("--cache-dir", File(context.filesDir, "ytdlp-cache").absolutePath)
        val site = Storage.siteForUrl(url)
        val useCookies = withCookies ?: (site?.id != "tiktok")
        val cookies = Storage.cookiesFile(context)
        if (useCookies && cookies != null) {
            req.addOption("--cookies", cookies.absolutePath)
            // Giriş yapılan WebView'in kimliği (eski girişlerde kaydedilmemişse sistemin WebView kimliği)
            val ua = Storage.userAgent() ?: runCatching {
                android.webkit.WebSettings.getDefaultUserAgent(context).replace("; wv", "").replace(Regex("""Version/[\d.]+\s*"""), "")
            }.getOrNull()
            if (site != null && site.sendUserAgent && site.id in Storage.settings.value.loggedInSites && !ua.isNullOrBlank()) {
                req.addOption("--user-agent", ua)
            }
        }
        return req
    }

    /** İlk deneme çerezsiz yapıldıysa ve giriş gerekiyorsa çerezle tekrar denenmeli mi */
    fun shouldRetryWithCookies(context: Context, url: String, t: Throwable): Boolean =
        Storage.siteForUrl(url)?.id == "tiktok" && Storage.cookiesFile(context) != null && needsLogin(rawError(t))

    private fun newProbeId(): String = "probe-${System.nanoTime()}".also { currentProbeId = it }

    fun isYouTube(url: String): Boolean {
        val h = runCatching { android.net.Uri.parse(url).host?.lowercase() }.getOrNull() ?: return false
        return h.endsWith("youtube.com") || h == "youtu.be"
    }

    /** YouTube bağlantısıysa bulmaca istemeyen hızlı istemci, değilse boş */
    fun fastClientFor(url: String): String = if (isYouTube(url)) YouTubeArgs.FAST_CLIENT else ""

    private const val INFO_TTL_MS = 60L * 60 * 1000 // YouTube adresleri birkaç saat geçerli

    private fun infoDir(context: Context) = File(context.cacheDir, "info")

    /**
     * Analizin yanıtını saklar; indirme bunu kullanınca YouTube ikinci kez sorgulanmaz.
     * Adres eskimişse yt-dlp kendiliğinden bağlantıdan yeniden okur.
     */
    private fun saveInfo(context: Context, info: JSONObject): String = runCatching {
        val dir = infoDir(context).apply { mkdirs() }
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > INFO_TTL_MS }?.forEach { it.delete() }
        File(dir, "${System.nanoTime()}.json").apply { writeText(info.toString()) }.absolutePath
    }.getOrDefault("")

    private fun usableInfo(path: String): Boolean =
        path.isNotBlank() && File(path).let { it.isFile && System.currentTimeMillis() - it.lastModified() < INFO_TTL_MS }

    private fun fastProbe(context: Context, url: String): JSONObject? =
        runCatching { dumpJson(context, url, listOf("--no-playlist"), YouTubeArgs.FAST_CLIENT) }
            .onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                KLog.w("YouTube", "Hızlı analiz olmadı: ${rawError(it)}")
            }
            .getOrNull()

    private fun dumpJson(context: Context, url: String, extra: List<String>, ytClient: String = ""): JSONObject {
        fun run(withCookies: Boolean?): JSONObject {
            val req = baseRequest(url, context, withCookies)
            if (ytClient.isNotBlank()) req.addOption("--extractor-args", "youtube:player_client=$ytClient")
            req.addOption("--dump-single-json")
            extra.forEach { req.addOption(it) }
            val out = YoutubeDL.getInstance().execute(req, newProbeId(), null).out
            return JSONObject(out.trim().lineSequence().last { it.isNotBlank() })
        }
        return try {
            run(null)
        } catch (t: Throwable) {
            if (shouldRetryWithCookies(context, url, t)) run(true) else throw t
        }
    }

    // ---------- Bilgi çekme ----------

    @Volatile
    private var currentProbeId: String? = null

    /** Süren bilgi çekme işlemini (yt-dlp sürecini) sonlandırır */
    fun cancelProbe() {
        currentProbeId?.let { cancel(it) }
    }

    suspend fun probe(context: Context, rawUrl: String): ProbeResult = withContext(Dispatchers.IO) {
        val url = resolveShareLink(rawUrl)
        // YouTube tek video: önce doğrulama gerektirmeyen hızlı istemciyi dene
        if (isYouTube(url) && !url.contains("list=") && !url.contains("/playlist") && !url.contains("/@") && !url.contains("/channel/")) {
            val t0 = System.currentTimeMillis()
            val fast = fastProbe(context, url)
            val formats = fast?.optJSONArray("formats")
            // En yüksek kalite (dikey videoda kısa kenar)
            val maxRes = formats?.let { a ->
                (0 until a.length()).maxOfOrNull { i ->
                    val f = a.optJSONObject(i) ?: return@maxOfOrNull 0
                    val h = f.num("height")?.toInt() ?: 0
                    val w = f.num("width")?.toInt() ?: h
                    if (h <= 0) 0 else minOf(h, w)
                }
            } ?: 0
            val secs = (System.currentTimeMillis() - t0) / 1000
            // YouTube bu istemciye çoğu zaman yalnızca 360p veriyor: o zaman kalite listesi eksik olur, normal yola geç
            val status = fast?.optString("live_status").orEmpty()
            val liveOk = status != "is_upcoming" && (status != "is_live" || formats?.let { bestHls(it) } != null)
            if (fast != null && maxRes > 360 && liveOk) {
                KLog.i("YouTube", "Hızlı analiz (${YouTubeArgs.FAST_CLIENT}) ${secs} sn · en yüksek ${maxRes}p")
                return@withContext ProbeResult.Single(
                    parseVideo(fast, url).copy(
                        ytClient = YouTubeArgs.FAST_CLIENT,
                        infoFile = if (status == "is_live") "" else saveInfo(context, fast),
                    )
                )
            }
            KLog.w("YouTube", "Hızlı analiz yetersiz (${secs} sn, en yüksek ${maxRes}p${if (status.isNotBlank()) ", $status" else ""}), normal doğrulamaya geçiliyor")
        }
        val data = try {
            dumpJson(context, url, listOf("--flat-playlist"))
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException || !WebGrab.eligible(url)) throw t
            // Site yt-dlp'yi engelledi / desteklenmiyor: sayfayı telefonun tarayıcı motoruyla oku
            KLog.w("Yedek", "yt-dlp başarısız (${rawError(t)}), tarayıcı yöntemi deneniyor")
            val w = WebGrab.extract(context, url) ?: throw t
            return@withContext ProbeResult.Single(WebGrab.toVideoInfo(w))
        }

        val entries = data.optJSONArray("entries")
        val formats = data.optJSONArray("formats")
        when {
            data.str("_type") == "playlist" && entries != null && entries.length() > 0 ->
                ProbeResult.Playlist(parsePlaylist(data, entries, url))
            // Tek video: ilk yanıtta formatlar zaten var, ikinci kez çekme (YouTube'da süreyi yarıya indirir)
            formats != null && formats.length() > 0 -> {
                val v = parseVideo(data, url)
                ProbeResult.Single(if (isYouTube(url) && !v.isLive) v.copy(infoFile = saveInfo(context, data)) else v)
            }
            else -> ProbeResult.Single(fetchSingle(context, url))
        }
    }

    /** Tarayıcıda yakalanan HLS (m3u8) akışını indirir */
    fun downloadHls(m3u8: String, ua: String, referer: String, outFile: File, processId: String, onProgress: (Progress) -> Unit) {
        ensureReady()
        val req = YoutubeDLRequest(m3u8)
        req.addOption("--newline")
        req.addOption("--no-mtime")
        req.addOption("--user-agent", ua)
        req.addOption("--referer", referer)
        req.addOption("--concurrent-fragments", "8")
        req.addOption("--merge-output-format", "mp4")
        req.addOption("-o", outFile.absolutePath)
        execute(req, processId, onProgress)
    }

    /** İndirilmiş yerel bir videodan sesi ayırır (yt-dlp'nin ffmpeg'iyle) */
    fun convertLocalToAudio(src: File, format: String, outDir: File, processId: String) {
        ensureReady()
        val req = YoutubeDLRequest(src.toURI().toString())
        req.addOption("--enable-file-urls")
        req.addOption("--no-mtime")
        req.addOption("-x")
        req.addOption("--audio-format", format)
        req.addOption("--audio-quality", "0")
        req.addOption("-o", File(outDir, src.nameWithoutExtension + ".%(ext)s").absolutePath)
        YoutubeDL.getInstance().execute(req, processId, null)
    }

    /** Yedek yöntemle bulunan TikTok videosu için format ekranının beklediği bilgi */
    fun tikTokInfo(w: TikTokWeb.Info): VideoInfo {
        val short = if (w.width > 0 && w.height > 0) minOf(w.width, w.height) else 720
        return VideoInfo(
            id = w.id,
            title = w.title,
            uploader = w.author,
            duration = w.duration.takeIf { it > 0 },
            extractor = "TikTok",
            webpageUrl = w.pageUrl,
            thumbnail = w.thumbnail,
            resolutions = listOf(
                Resolution(
                    height = short,
                    rawWidth = w.width.takeIf { it > 0 },
                    rawHeight = w.height.takeIf { it > 0 } ?: short,
                    isVertical = w.height > w.width,
                    fps = 30.0,
                    estBytes = 0L,
                )
            ),
            bestAudioSize = 0L,
            hasSubtitles = false,
            subLangs = emptyList(),
            chapters = emptyList(),
        )
    }

    suspend fun fetchSingle(context: Context, url: String): VideoInfo = withContext(Dispatchers.IO) {
        val fast = if (isYouTube(url)) fastProbe(context, url)?.let { parseVideo(it, url) } else null
        if (fast != null && (fast.liveStatus != "is_live" || fast.hlsUrl != null)) fast
        else parseVideo(dumpJson(context, url, listOf("--no-playlist")), url)
    }

    private val shortLinkPatterns = listOf(
        Regex("""^https?://(www\.|old\.|m\.)?reddit\.com/(r|u|user)/[^/]+/s/\w+""", RegexOption.IGNORE_CASE),
        Regex("""^https?://(vm|vt)\.tiktok\.com/""", RegexOption.IGNORE_CASE),
        Regex("""^https?://(www\.)?tiktok\.com/t/""", RegexOption.IGNORE_CASE),
        Regex("""^https?://redd\.it/""", RegexOption.IGNORE_CASE),
    )

    /**
     * Uygulamaların "paylaş" ile verdiği kısa linkleri (reddit.com/.../s/…, vm.tiktok.com/…)
     * gerçek adrese çevirir; yt-dlp bazılarını tanımıyor.
     */
    fun resolveShareLink(url: String): String {
        if (shortLinkPatterns.none { it.containsMatchIn(url) }) return url
        var current = url
        repeat(5) {
            val conn = (java.net.URL(current).openConnection() as java.net.HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36")
            }
            val location = try {
                if (conn.responseCode in 300..399) conn.getHeaderField("Location") else null
            } catch (_: Exception) {
                null
            } finally {
                conn.disconnect()
            }
            if (location.isNullOrBlank()) return current
            current = java.net.URL(java.net.URL(current), location).toString()
            if (shortLinkPatterns.none { it.containsMatchIn(current) }) {
                // Takip parametrelerini at (reddit ?share_id=…, tiktok ?_r=…)
                return current.substringBefore('?')
            }
        }
        return current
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
            val tbr = f.num("tbr") ?: 0.0
            // Boyut yoksa bit hızı × süreden tahmin et; o da yoksa bilinmiyor (0) — yalnızca ses boyutunu gösterme
            val dur = info.num("duration") ?: 0.0
            val videoPart = f.size().takeIf { it > 0 } ?: (tbr * 125 * dur).toLong()
            val size = if (videoPart <= 0) 0L else videoPart + if (f.str("acodec") == "none") bestAudio else 0L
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
            liveStatus = info.str("live_status")
                ?: if (info.optBoolean("is_live")) "is_live" else "not_live",
            hlsUrl = bestHls(formats),
        )
    }

    /** Ses ve görüntüsü birlikte olan en yüksek çözünürlüklü HLS akışı (canlı izleme için) */
    private fun bestHls(formats: JSONArray): String? {
        var best: String? = null
        var bestH = -1
        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            val proto = f.str("protocol") ?: continue
            if (!proto.startsWith("m3u8")) continue
            val vc = f.str("vcodec")
            val ac = f.str("acodec")
            if (vc == "none" || ac == "none") continue
            val h = f.num("height")?.toInt() ?: 0
            val u = f.str("manifest_url") ?: f.str("url") ?: continue
            if (h > bestH) {
                bestH = h
                best = u
            }
        }
        return best
    }

    /** Canlı listesi denetimi: yayının şu anki durumu (is_live, was_live, …). Hata olursa null. */
    fun liveStatus(context: Context, url: String): String? {
        val client = fastClientFor(url)
        return (if (client.isNotBlank()) queryLiveStatus(context, url, client) else null) ?: queryLiveStatus(context, url, "")
    }

    private fun queryLiveStatus(context: Context, url: String, client: String): String? = runCatching {
        val req = baseRequest(url, context)
        if (client.isNotBlank()) req.addOption("--extractor-args", "youtube:player_client=$client")
        req.addOption("--skip-download")
        req.addOption("--no-playlist")
        req.addOption("--print", "%(live_status)s")
        YoutubeDL.getInstance().execute(req, "live-${System.nanoTime()}", null).out
            .lineSequence().map { it.trim() }.lastOrNull { it.isNotEmpty() && it != "NA" }
    }.getOrNull()

    // ---------- İndirme ----------

    /** buildDownloadArgs'ın birebir karşılığı */
    fun buildRequest(
        context: Context,
        job: DownloadJob,
        settings: KonseySettings,
        outDir: File,
        withCookies: Boolean? = null,
        fast: Boolean = settings.fastMode && aria2Ready,
    ): YoutubeDLRequest {
        outDir.mkdirs()
        val req = baseRequest(job.url, context, withCookies)
        if (job.ytClient.isNotBlank()) req.addOption("--extractor-args", "youtube:player_client=${job.ytClient}")
        if (!job.isLive && job.playlistItems == null && withCookies == null && usableInfo(job.infoFile)) {
            req.addOption("--load-info-json", job.infoFile)
        }
        val template = FilenameTemplates.byId(
            if (job.playlistItems != null && settings.filenameTemplateId == "clean") "playlist_indexed" else settings.filenameTemplateId
        ).template
        req.addOption("--newline")
        req.addOption("--progress")
        req.addOption("--no-mtime")
        if (KLog.verbose) req.addOption("--verbose")
        req.addOption("--print", SavedFile.PRINT)
        // Toplu indirmede başlık ve kapak, indirme başlamadan önce yt-dlp'den gelir
        // Canlı kayıtta kanal adı (klasör için) da buradan gelir
        if (job.titlePending || job.isLive) {
            req.addOption("--print", MetaLine.PRINT)
        }
        req.addOption("-o", File(outDir, template).absolutePath)

        if (job.playlistItems != null) {
            req.addOption("--yes-playlist")
            req.addOption("--playlist-items", job.playlistItems)
        } else {
            req.addOption("--no-playlist")
        }

        val q = job.quality
        val ex = job.extras

        // ---------- Hız ----------
        // aria2c: dosyayı parçalara bölüp 16 bağlantıyla indirir (SnapTube gibi uygulamaların yaptığı).
        // Kapalıysa yt-dlp'nin kendi indiricisi parçalı videolarda birden çok parçayı aynı anda çeker.
        if (!job.isLive) {
            DownloaderArgs.build(fast, settings.fragments).forEach { (k, v) -> req.addOption(k, v) }
            if (fast) {
                // Kütüphanenin kendi sertifika dosyası (YoutubeDL.init ile aynı yol)
                val cert = File(context.noBackupFilesDir, "youtubedl-android/packages/python/usr/etc/tls/cert.pem")
                if (cert.isFile) req.addCommands(DownloaderArgs.aria2cTail(cert.absolutePath))
                else KLog.w("Motor", "Sertifika dosyası yok, hızlı indirmede ilerleme görünmeyebilir")
            }
        }

        // ---------- Canlı yayın kaydı ----------
        // Yerel HLS indirici + MPEG-TS: istediğin an durdurulabilir, yarım dosya bile oynatılabilir.
        if (job.isLive) {
            req.addOption("--no-part")
            req.addOption("--hls-use-mpegts")
            req.addOption("--downloader", "m3u8:native")
            // Canlıyı yt-dlp ffmpeg'le kaydeder; her paket hemen yazılsın: durdurunca kayıp az, süre/boyut güncel
            req.addOption("--downloader-args", "ffmpeg_o:-flush_packets 1")
            req.addOption("-f", "best/bestvideo+bestaudio")
            (q as? QualityChoice.Video)?.height?.let { req.addOption("-S", "res:$it") }
            if (ex.liveUpcoming) req.addOption("--wait-for-video", "15-60")
            return req
        }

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
                req.addOption("-f", YouTubeArgs.videoFormat(job.ytClient, q.height))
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

    data class Progress(
        val percent: Float,
        val etaSeconds: Long,
        val speed: String,
        val stage: String?,
        val liveSize: String = "",
        val liveElapsed: String = "",
        /** Toplu indirme: (başlık, kapak, site) */
        /** başlık, kapak, site, kanal */
        val meta: List<String>? = null,
        /** Bu satırla biten dosya (playlist'te videolar tek tek biter) */
        val saved: SavedFile? = null,
    )

    /** aria2c özet satırı: "[#2089b0 4.0MiB/33.2MiB(12%) CN:16 DL:2.1MiB ETA:14s]" */
    private val ariaRegex = Regex("""\[#\w+\s+([\d.]+\w+)/([\d.]+\w+)\((\d+)%\).*?DL:([\d.]+\w+)(?:\s+ETA:(\w+))?""")

    private fun ariaEta(s: String): Long {
        var total = 0L
        Regex("""(\d+)([hms])""").findAll(s).forEach { m ->
            val n = m.groupValues[1].toLong()
            total += when (m.groupValues[2]) { "h" -> n * 3600; "m" -> n * 60; else -> n }
        }
        return total
    }

    /** Canlı kayıt satırı: "[download]   12.34MiB at  1.20MiB/s (00:01:23)" */
    private val liveRegex = Regex("""^\[download]\s+~?\s*([\d.]+\s*[KMGT]?i?B)\s+at\s+.*?\((\d{1,2}:\d{2}(?::\d{2})?)\)""")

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
            val aria = ariaRegex.find(line)
            val speed = aria?.groupValues?.get(4) ?: speedRegex.find(line)?.groupValues?.get(1)?.replace(" ", "") ?: ""
            val live = liveRegex.find(line.trim())
            KLog.jobLine(processId, line)
            val meta = MetaLine.parse(line)
            onProgress(
                Progress(
                    aria?.groupValues?.get(3)?.toFloatOrNull() ?: percent,
                    aria?.groupValues?.get(5)?.let { ariaEta(it) } ?: eta,
                    if (aria != null) "$speed/s" else speed,
                    stage,
                    liveSize = live?.groupValues?.get(1)?.replace(" ", "") ?: "",
                    liveElapsed = live?.groupValues?.get(2) ?: "",
                    meta = meta,
                    saved = SavedFile.parse(line),
                )
            )
        }
        return response.out.lineSequence()
            .mapNotNull { SavedFile.parse(it)?.path }
            .toList()
    }

    fun cancel(processId: String) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
        kotlin.concurrent.thread(name = "konsey-reaper", isDaemon = true) { reapChildren(processId) }
    }

    /**
     * İşin aria2c / ffmpeg süreçlerini kapatır ve kapanmalarını bekler (en fazla birkaç saniye).
     * Kütüphanenin iptali yalnızca Python'u kapatıyor. Ana iş parçacığında çağrılmamalı.
     */
    fun reapChildren(processId: String) {
        ProcessReaper.reap(processId) { pid, signal -> android.system.Os.kill(pid, signal) }
    }

    /** yt-dlp'nin uzun çıktısından asıl hata satırı */
    fun rawError(t: Throwable): String {
        val msg = t.message ?: t.toString()
        val err = msg.lineSequence().map { it.trim() }.filter { it.startsWith("ERROR:") }.toList()
        return (err.lastOrNull() ?: msg.lineSequence().lastOrNull { it.isNotBlank() } ?: msg)
            .removePrefix("ERROR:").trim()
    }

    /** Sadece gerçekten oturum isteyen hatalar (yt-dlp'nin genel "--cookies" ipucu sayılmaz) */
    fun needsLogin(text: String): Boolean {
        val t = text.lowercase()
        return "login required" in t || "sign in to confirm" in t || "requires authentication" in t ||
            "authentication is required" in t || "account authentication" in t ||
            ("http error 403" in t && ("tiktok" in t || "instagram" in t || "facebook" in t || "reddit" in t || "twitter" in t)) ||
            "log in" in t || "logged-in" in t || "only available for registered users" in t ||
            "private video" in t || "rate-limit reached or login required" in t ||
            ("instagram" in t && "not available" in t)
    }

    /** Site, gönderilen oturumu kabul etmedi: hesap "Bağlı" görünse de yeniden giriş gerekir */
    fun sessionRejected(text: String): Boolean {
        val t = text.lowercase()
        return "login required" in t || "requires authentication" in t || "authentication is required" in t
    }

    /** Ekranda gösterilecek kısa Türkçe açıklama + yt-dlp'nin özgün hatası */
    fun cleanError(t: Throwable): String {
        val text = rawError(t)
        val short = text.substringBefore(" Use --cookies").substringBefore(" Use --cookies-from-browser")
            .substringBefore("; please report this issue").trim()
        return when {
            needsLogin(text) -> "Giriş gerekli. Aşağıdaki butonla bir kez giriş yapıp tekrar dene. ($short)"
            "unable to access the Reddit API" in text || "blocked by network security" in text ->
                "Reddit bu internet bağlantısını (IP adresini) engelliyor. VPN / tünel uygulaması açıksa kapatıp tekrar deneyin ya da mobil veri ↔ Wi-Fi değiştirin."
            "Unsupported URL" in text -> "Bu bağlantı desteklenmiyor."
            "No space left" in text || "ENOSPC" in text -> "Telefonun depolaması dolu. Yer açıp tekrar deneyin."
            "File name too long" in text || "unable to open for writing" in text ->
                "Dosya adı çok uzun. Bu sürümde düzeltildi; tekrar deneyin."
            "Unable to resolve host" in text || "Failed to resolve" in text || "Network is unreachable" in text ->
                "İnternet bağlantısı yok."
            "Unable to extract" in text || "Unable to download" in text ->
                "Site yapısı değişmiş olabilir. Ayarlar → Güncelle ile motoru güncelleyip tekrar deneyin. ($short)"
            else -> short.take(400)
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
