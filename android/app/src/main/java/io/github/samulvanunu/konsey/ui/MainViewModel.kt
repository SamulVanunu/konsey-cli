package io.github.samulvanunu.konsey.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.samulvanunu.konsey.core.KLog
import io.github.samulvanunu.konsey.core.AppUpdater
import io.github.samulvanunu.konsey.core.HistoryEntry
import io.github.samulvanunu.konsey.core.LiveItem
import io.github.samulvanunu.konsey.core.LiveWatch
import io.github.samulvanunu.konsey.player.PlayerConnection
import io.github.samulvanunu.konsey.player.PlayerQueue
import io.github.samulvanunu.konsey.core.ClipResult
import io.github.samulvanunu.konsey.core.Extras
import io.github.samulvanunu.konsey.core.Format
import io.github.samulvanunu.konsey.core.PlaylistInfo
import io.github.samulvanunu.konsey.core.ProbeResult
import io.github.samulvanunu.konsey.core.QualityChoice
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.core.VideoInfo
import io.github.samulvanunu.konsey.core.YtDlp
import io.github.samulvanunu.konsey.download.DownloadQueue
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Ana ekranda seçilen hızlı mod (Video / Ses / Kesit / Kapak) */
enum class QuickMode { VIDEO, AUDIO, CLIP, THUMB }

sealed class ProbeState {
    data object Idle : ProbeState()
    data class Loading(val url: String) : ProbeState()
    data class Error(val url: String, val message: String, val raw: String, val loginSite: String?) : ProbeState()
    data class Ready(val url: String) : ProbeState()
}

/** Kesit ve ekstralar ekranının düzenlenebilir hali */
data class ExtrasForm(
    val clipEnabled: Boolean = false,
    val clipStart: String = "00:00",
    val clipEnd: String = "",
    val exactCut: Boolean = false,
    val downloadSubs: Boolean = false,
    val subLangs: String = "tr,en",
    val saveThumbnail: Boolean = false,
    val sponsorBlock: Boolean = false,
    /** Canlı yayın kaydı süre sınırı (dk), 0 = sınırsız */
    val liveLimitMin: Int = 0,
)

sealed class NavEvent {
    data object ToFormat : NavEvent()
    data object ToPlaylist : NavEvent()
    data object ToDownloads : NavEvent()
    data object ToPlayer : NavEvent()
    data object ToBulk : NavEvent()
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    companion object {
        const val PROBE_TIMEOUT_MS = 180_000L
    }

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    /** Panoda bulunan ve henüz yoksayılmamış bağlantı */
    private val _clipboardUrl = MutableStateFlow<String?>(null)
    val clipboardUrl: StateFlow<String?> = _clipboardUrl.asStateFlow()
    private val dismissedClips = mutableSetOf<String>()

    private val _mode = MutableStateFlow(QuickMode.VIDEO)
    val mode: StateFlow<QuickMode> = _mode.asStateFlow()

    private val _probe = MutableStateFlow<ProbeState>(ProbeState.Idle)
    val probe: StateFlow<ProbeState> = _probe.asStateFlow()

    private val _video = MutableStateFlow<VideoInfo?>(null)
    val video: StateFlow<VideoInfo?> = _video.asStateFlow()

    private val _playlist = MutableStateFlow<PlaylistInfo?>(null)
    val playlist: StateFlow<PlaylistInfo?> = _playlist.asStateFlow()

    private val _selectedItems = MutableStateFlow<Set<Int>>(emptySet())
    val selectedItems: StateFlow<Set<Int>> = _selectedItems.asStateFlow()

    private val _quality = MutableStateFlow<QualityChoice>(QualityChoice.Video())
    val quality: StateFlow<QualityChoice> = _quality.asStateFlow()

    private val _extras = MutableStateFlow(ExtrasForm())
    val extras: StateFlow<ExtrasForm> = _extras.asStateFlow()

    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val message: SharedFlow<String> = _message.asSharedFlow()

    private val _nav = MutableSharedFlow<NavEvent>(extraBufferCapacity = 4)
    val nav: SharedFlow<NavEvent> = _nav.asSharedFlow()

    private var probeJob: Job? = null

    fun setUrl(text: String) { _urlInput.value = text }
    fun setMode(m: QuickMode) { _mode.value = m }

    fun onClipboardText(text: String?) {
        if (!Storage.settings.value.clipboardAutoDetect) return
        val url = Format.extractFirstUrl(text) ?: return
        if (url in dismissedClips) return
        _clipboardUrl.value = url
    }

    fun dismissClipboard() {
        _clipboardUrl.value?.let { dismissedClips += it }
        _clipboardUrl.value = null
    }

    // ---------- Toplu indirme ----------

    private val _bulkText = MutableStateFlow("")
    val bulkText: StateFlow<String> = _bulkText.asStateFlow()

    fun openBulk(text: String = "") {
        _bulkText.value = text
        _nav.tryEmit(NavEvent.ToBulk)
    }

    fun startBulk(urls: List<String>, quality: QualityChoice, wifiOnly: Boolean) {
        if (urls.isEmpty()) return
        urls.forEach { url ->
            DownloadQueue.enqueue(
                context = getApplication(),
                url = url,
                title = url.removePrefix("https://").removePrefix("http://").removePrefix("www.").take(70),
                thumbnail = "",
                platform = Format.platformName(null, url),
                quality = quality,
                extras = Extras(
                    subLangs = Storage.settings.value.subtitleLangs,
                    sponsorBlock = Storage.settings.value.sponsorBlockRemove,
                ),
                wifiOnly = wifiOnly,
                titlePending = true,
                ytClient = YtDlp.fastClientFor(url),
            )
        }
        _bulkText.value = ""
        _message.tryEmit("${urls.size} bağlantı sıraya eklendi.")
        _nav.tryEmit(NavEvent.ToDownloads)
    }

    /** Widget'tan "Panodan indir" */
    fun pasteAndGo(text: String?) {
        val all = Format.extractAllUrls(text)
        when {
            all.size > 1 -> openBulk(all.joinToString("\n"))
            all.size == 1 -> startProbe(all.first())
            else -> _message.tryEmit("Panoda bağlantı yok. Önce bir video bağlantısını kopyala.")
        }
    }

    /** "Paylaş → KONSEY" ile gelen metin */
    fun onShared(text: String?) {
        val all = Format.extractAllUrls(text)
        if (all.size > 1) {
            openBulk(all.joinToString("\n"))
            return
        }
        val url = Format.extractFirstUrl(text)
        if (url == null) {
            _message.tryEmit("Paylaşılan metinde bağlantı bulunamadı.")
            return
        }
        _urlInput.value = url
        startProbe(url)
    }

    fun startProbe(raw: String = _urlInput.value) {
        val url = Format.extractFirstUrl(raw) ?: raw.trim()
        if (!Format.isLikelyUrl(url)) {
            _message.tryEmit("Geçerli bir bağlantı girin (https://…)")
            return
        }
        if (url == _clipboardUrl.value) dismissClipboard()
        _urlInput.value = url
        probeJob?.cancel()
        YtDlp.cancelProbe()
        _probe.value = ProbeState.Loading(url)
        probeJob = viewModelScope.launch {
            // Takılan bağlantılar için zaman aşımı: yt-dlp sürecini öldürür, hata olarak döner
            val watchdog = launch {
                kotlinx.coroutines.delay(PROBE_TIMEOUT_MS)
                timedOut = true
                YtDlp.cancelProbe()
            }
            timedOut = false
            try {
                when (val r = YtDlp.probe(getApplication(), url)) {
                    is ProbeResult.Single -> {
                        _video.value = r.info
                        _playlist.value = null
                        prepareFor(r.info)
                        _probe.value = ProbeState.Ready(url)
                        _nav.emit(NavEvent.ToFormat)
                    }
                    is ProbeResult.Playlist -> {
                        _playlist.value = r.info
                        _video.value = null
                        _selectedItems.value = r.info.entries.map { it.index }.toSet()
                        _quality.value = defaultQuality()
                        _probe.value = ProbeState.Ready(url)
                        _nav.emit(NavEvent.ToPlaylist)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                val raw = YtDlp.rawError(t)
                Storage.noteSessionError(url, raw)
                KLog.e("Analiz", "${if (timedOut) "Zaman aşımı" else "Hata"}: $url · $raw")
                if (KLog.verbose) KLog.d("Analiz", (t.message ?: t.toString()).take(8000))
                _probe.value = if (timedOut) {
                    ProbeState.Error(url, "Zaman aşımı: site ${PROBE_TIMEOUT_MS / 1000} saniyede yanıt vermedi. Tekrar deneyin.", raw, null)
                } else {
                    ProbeState.Error(url, YtDlp.cleanError(t), raw, if (YtDlp.needsLogin(raw)) siteFor(url) else null)
                }
            } finally {
                watchdog.cancel()
            }
        }
    }

    @Volatile
    private var timedOut = false

    /** Hata veren bağlantının hangi giriş sitesine ait olduğu */
    fun siteFor(url: String): String? {
        val u = url.lowercase()
        return Storage.loginSites.firstOrNull { site -> site.domains.any { it in u } }?.id
            ?: if ("youtu.be" in u) "youtube" else null
    }

    fun cancelProbe() {
        probeJob?.cancel()
        YtDlp.cancelProbe()
        _probe.value = ProbeState.Idle
    }

    private fun defaultQuality(): QualityChoice = when (_mode.value) {
        QuickMode.AUDIO -> QualityChoice.Audio(Storage.settings.value.defaultAudioFormat)
        QuickMode.THUMB -> QualityChoice.ThumbnailOnly
        else -> QualityChoice.Video()
    }

    private fun prepareFor(info: VideoInfo) {
        val s = Storage.settings.value
        _quality.value = defaultQuality()
        _extras.value = ExtrasForm(
            clipEnabled = _mode.value == QuickMode.CLIP,
            clipStart = "00:00",
            clipEnd = info.duration?.let { Format.secondsToStamp(it) } ?: "end",
            subLangs = s.subtitleLangs,
            sponsorBlock = s.sponsorBlockRemove,
        )
    }

    fun setQuality(q: QualityChoice) { _quality.value = q }
    fun updateExtras(transform: (ExtrasForm) -> ExtrasForm) { _extras.update(transform) }

    fun pickChapter(start: Double, end: Double) {
        _extras.update {
            it.copy(clipEnabled = true, clipStart = Format.secondsToStamp(start), clipEnd = Format.secondsToStamp(end))
        }
    }

    fun toggleItem(index: Int) {
        _selectedItems.update { if (index in it) it - index else it + index }
    }

    fun selectAll(all: Boolean) {
        val pl = _playlist.value ?: return
        _selectedItems.value = if (all) pl.entries.map { it.index }.toSet() else emptySet()
    }

    /** Kesit alanlarını doğrular; hata varsa mesaj döner */
    fun clipError(): String? {
        val f = _extras.value
        if (!f.clipEnabled) return null
        return (Format.clipFrom(f.clipStart, f.clipEnd.ifBlank { "end" }) as? ClipResult.Error)?.message
    }

    // ---------- Canlı yayın: izle / listeye kaydet ----------

    val liveItems = LiveWatch.items

    /** Canlı yayını indirmeden, doğrudan oynatıcıda izler */
    fun watchLive() {
        val info = _video.value ?: return
        playLive(info)
    }

    private fun playLive(info: VideoInfo) {
        val item = PlayerQueue.liveItem(info)
        if (item == null) {
            _message.tryEmit(
                if (info.liveStatus == "is_upcoming") "Yayın henüz başlamadı. Listeye kaydedersen başlayınca haber veririm."
                else "Bu yayın için izleme akışı bulunamadı."
            )
            return
        }
        PlayerConnection.play(getApplication(), listOf(item))
        _probe.value = ProbeState.Idle
        openPlayer()
    }

    fun saveLive() {
        val info = _video.value ?: return
        LiveWatch.add(info)
        _message.tryEmit(
            if (info.liveStatus == "is_upcoming") "Canlı listene eklendi. Yayın başlayınca ve bitince bildirim gelecek."
            else "Canlı listene eklendi. Yayın bitince bildirim gelecek."
        )
    }

    /** Listeden: güncel akış adresini alıp izlemeye başlar */
    fun watchFromList(item: LiveItem) {
        _message.tryEmit("Yayın açılıyor…")
        viewModelScope.launch {
            try {
                val info = YtDlp.fetchSingle(getApplication(), item.url)
                if (info.liveStatus == "is_live") playLive(info)
                else {
                    LiveWatch.add(info) // durumu güncelle
                    _message.emit(if (info.liveStatus == "is_upcoming") "Yayın henüz başlamadı." else "Bu yayın sona ermiş.")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                _message.emit(YtDlp.cleanError(t))
            }
        }
    }

    /** Listeden: kayıt / indirme akışını başlatır (bitmişse normal video olarak indirilir) */
    fun downloadFromList(item: LiveItem) {
        _urlInput.value = item.url
        startProbe(item.url)
    }

    fun removeLive(item: LiveItem) = LiveWatch.remove(item.id)

    fun refreshLive() {
        if (LiveWatch.items.value.none { !it.isEnded }) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { LiveWatch.checkAll(getApplication()) }
    }

    /** Canlı yayını kaydetmeye başlar (şu andan itibaren; İndirmeler'den durdurulup kaydedilir) */
    fun startLiveRecording() {
        val info = _video.value ?: return
        val q = _quality.value as? QualityChoice.Video ?: QualityChoice.Video()
        DownloadQueue.enqueue(
            context = getApplication(),
            url = info.webpageUrl,
            title = info.title,
            thumbnail = info.thumbnail,
            platform = info.platform,
            quality = q,
            extras = Extras(
                liveLimitMin = _extras.value.liveLimitMin,
                liveUpcoming = info.liveStatus == "is_upcoming",
            ),
            isLive = true,
            channel = info.uploader,
            ytClient = info.ytClient,
        )
        finishFlow()
    }

    fun startDownload(skipExtras: Boolean = false) {
        val info = _video.value ?: return
        if (info.isLive) {
            startLiveRecording()
            return
        }
        val f = if (skipExtras) ExtrasForm(subLangs = Storage.settings.value.subtitleLangs) else _extras.value
        val clip = if (f.clipEnabled) {
            when (val r = Format.clipFrom(f.clipStart, f.clipEnd.ifBlank { "end" })) {
                is ClipResult.Ok -> r.clip
                is ClipResult.Error -> {
                    _message.tryEmit(r.message)
                    return
                }
            }
        } else null
        DownloadQueue.enqueue(
            context = getApplication(),
            url = info.webpageUrl,
            title = info.title,
            thumbnail = info.thumbnail,
            platform = info.platform,
            quality = _quality.value,
            extras = Extras(
                clip = clip,
                exactCut = f.exactCut,
                downloadSubs = f.downloadSubs,
                subLangs = f.subLangs,
                autoSubs = Storage.settings.value.autoSubtitles,
                embedSubs = false,
                saveThumbnail = f.saveThumbnail,
                sponsorBlock = f.sponsorBlock,
            ),
            // Bitmiş YouTube canlı yayınları da Canlı/<Kanal> klasörüne
            channel = if (info.liveStatus == "was_live" || info.liveStatus == "post_live") info.uploader.ifBlank { "Diğer" } else "",
            ytClient = info.ytClient,
            infoFile = info.infoFile,
        )
        finishFlow()
    }

    fun startPlaylistDownload() {
        val pl = _playlist.value ?: return
        val items = _selectedItems.value.sorted()
        if (items.isEmpty()) {
            _message.tryEmit("En az bir video seçin.")
            return
        }
        DownloadQueue.enqueue(
            context = getApplication(),
            url = pl.webpageUrl,
            title = pl.title,
            thumbnail = "",
            platform = Format.platformName(null, pl.webpageUrl),
            quality = _quality.value,
            extras = Extras(sponsorBlock = Storage.settings.value.sponsorBlockRemove),
            playlistItems = items.joinToString(","),
            ytClient = YtDlp.fastClientFor(pl.webpageUrl),
        )
        finishFlow()
    }

    /** Geçmişten "yeniden indir" */
    fun redownload(url: String) {
        _urlInput.value = url
        startProbe(url)
    }

    private fun finishFlow() {
        _probe.value = ProbeState.Idle
        _urlInput.value = ""
        _nav.tryEmit(NavEvent.ToDownloads)
    }

    // ---------- Uygulama güncellemesi ----------

    val appUpdate = AppUpdater.state

    init {
        viewModelScope.launch { AppUpdater.autoCheck(getApplication()) }
    }

    fun checkAppUpdate() {
        viewModelScope.launch {
            when (val r = AppUpdater.check(getApplication(), manual = true)) {
                AppUpdater.State.UpToDate -> _message.emit("KONSEY güncel (v${AppUpdater.currentVersion}).")
                is AppUpdater.State.Error -> _message.emit(r.message)
                else -> Unit
            }
        }
    }

    fun downloadAppUpdate(release: AppUpdater.Release) {
        viewModelScope.launch { AppUpdater.download(getApplication(), release) }
    }

    fun installAppUpdate(file: java.io.File) {
        if (!AppUpdater.install(getApplication(), file)) {
            _message.tryEmit("KONSEY'e \"bilinmeyen uygulamaları yükleme\" izni verip tekrar KUR'a basın.")
        }
    }

    // ---------- Oynatıcı ----------

    private fun openPlayer() { _nav.tryEmit(NavEvent.ToPlayer) }

    /** Tek bir indirmeyi çalar (İndirmeler / Geçmiş / Ana sayfa) */
    fun play(title: String, files: List<String>, uris: List<String>, thumbnail: String, platform: String = "") {
        viewModelScope.launch {
            val item = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                PlayerQueue.itemFor(getApplication(), 0L, title, platform, files, uris, thumbnail)
            }
            if (item == null) {
                _message.emit("Oynatılabilir dosya bulunamadı (silinmiş ya da taşınmış olabilir).")
            } else {
                PlayerConnection.play(getApplication(), listOf(item))
                openPlayer()
            }
        }
    }

    fun playEntry(entry: HistoryEntry) = play(entry.title, entry.files, entry.uris, entry.thumbnail, entry.platform)

    /** Kitaplık: listeyi sıra olarak kurup [start] kaydından başlatır */
    fun playAll(entries: List<HistoryEntry>, start: HistoryEntry? = null, shuffle: Boolean = false) {
        if (entries.isEmpty()) return
        viewModelScope.launch {
            val pairs = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                entries.mapNotNull { e -> PlayerQueue.itemFor(getApplication(), e)?.let { e.id to it } }
            }
            if (pairs.isEmpty()) {
                _message.emit("Oynatılabilir dosya bulunamadı.")
                return@launch
            }
            val startIndex = if (shuffle || start == null) {
                if (shuffle) pairs.indices.random() else 0
            } else pairs.indexOfFirst { it.first == start.id }.coerceAtLeast(0)
            PlayerConnection.play(getApplication(), pairs.map { it.second }, startIndex, shuffle)
            openPlayer()
        }
    }

    fun enqueue(entry: HistoryEntry) {
        viewModelScope.launch {
            val item = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                PlayerQueue.itemFor(getApplication(), entry)
            }
            if (item == null) _message.emit("Oynatılabilir dosya bulunamadı.")
            else {
                PlayerConnection.enqueue(getApplication(), item)
                _message.emit("Sıraya eklendi: ${entry.title}")
            }
        }
    }

    fun scanLibrary() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val n = Storage.scanLibrary(getApplication())
            if (n > 0) _message.emit("$n dosya Kitaplık'a eklendi.")
        }
    }

    fun deleteEntry(entry: HistoryEntry) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val n = Storage.deleteEntryFiles(getApplication(), entry)
            _message.emit(if (n > 0) "Silindi: ${entry.title}" else "Kayıt kaldırıldı (dosya bulunamadı).")
        }
    }

    // ---------- Motor ----------

    private val _engine = MutableStateFlow<String?>(null)
    val engine: StateFlow<String?> = _engine.asStateFlow()

    private val _updating = MutableStateFlow(false)
    val updating: StateFlow<Boolean> = _updating.asStateFlow()

    fun refreshEngineVersion() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _engine.value = YtDlp.version(getApplication())
        }
    }

    fun updateEngine() {
        if (_updating.value) return
        _updating.value = true
        viewModelScope.launch {
            val msg = try {
                YtDlp.update(getApplication(), Storage.settings.value.nightlyEngine)
            } catch (t: Throwable) {
                KLog.e("Motor", "Güncelleme başarısız", t)
                "Güncelleme başarısız: ${YtDlp.cleanError(t)}"
            }
            KLog.i("Motor", msg)
            _updating.value = false
            refreshEngineVersion()
            _message.emit(msg)
        }
    }

    fun toast(text: String) { _message.tryEmit(text) }
}
