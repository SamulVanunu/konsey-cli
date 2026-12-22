package io.github.samulvanunu.konsey.core

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.OutputStream

/**
 * src/config.mjs karşılığı: kalıcı ayarlar, geçmiş (history.json), çerez dosyası
 * ve indirilen dosyaların genel klasörlere (Download/KONSEY, Music/KONSEY) aktarılması.
 */
object Storage {

    const val FOLDER = "KONSEY"
    private const val PREFS = "konsey_config"
    private const val MAX_HISTORY = 1000

    private val _settings = MutableStateFlow(KonseySettings())
    val settings: StateFlow<KonseySettings> = _settings.asStateFlow()

    private val _history = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val history: StateFlow<List<HistoryEntry>> = _history.asStateFlow()

    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
        _settings.value = loadSettings()
        _history.value = loadHistory()
        _playlists.value = loadPlaylists()
    }

    // ---------- Ayarlar ----------

    internal fun prefs() = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun loadSettings(): KonseySettings {
        val p = prefs()
        val d = KonseySettings()
        return KonseySettings(
            theme = p.getString("theme", d.theme) ?: d.theme,
            filenameTemplateId = p.getString("filenameTemplateId", d.filenameTemplateId) ?: d.filenameTemplateId,
            defaultAudioFormat = p.getString("defaultAudioFormat", d.defaultAudioFormat) ?: d.defaultAudioFormat,
            audioToMusic = p.getBoolean("audioToMusic", d.audioToMusic),
            subtitleLangs = p.getString("subtitleLangs", d.subtitleLangs) ?: d.subtitleLangs,
            autoSubtitles = p.getBoolean("autoSubtitles", d.autoSubtitles),
            embedMetadata = p.getBoolean("embedMetadata", d.embedMetadata),
            embedThumbnailOnAudio = p.getBoolean("embedThumbnailOnAudio", d.embedThumbnailOnAudio),
            sponsorBlockRemove = p.getBoolean("sponsorBlockRemove", d.sponsorBlockRemove),
            clipboardAutoDetect = p.getBoolean("clipboardAutoDetect", d.clipboardAutoDetect),
            hasCookies = cookiesFile(appContext) != null,
            autoUpdateEngine = p.getBoolean("autoUpdateEngine", d.autoUpdateEngine),
            nightlyEngine = p.getBoolean("nightlyEngine", d.nightlyEngine),
            loggedInSites = p.getStringSet("loggedInSites", emptySet())?.toSet() ?: emptySet(),
            rejectedSites = p.getStringSet("rejectedSites", emptySet())?.toSet() ?: emptySet(),
            autoCheckAppUpdate = p.getBoolean("autoCheckAppUpdate", d.autoCheckAppUpdate),
            liveNotifications = p.getBoolean("liveNotifications", d.liveNotifications),
            appearance = p.getString("appearance", d.appearance) ?: d.appearance,
            wifiOnly = p.getBoolean("wifiOnly", d.wifiOnly),
            verboseLog = p.getBoolean("verboseLog", d.verboseLog),
            fastMode = p.getBoolean("fastMode", d.fastMode),
            fragments = p.getInt("fragments", d.fragments),
            parallelJobs = p.getInt("parallelJobs", d.parallelJobs),
            eqPreset = p.getString("eqPreset", d.eqPreset) ?: d.eqPreset,
            loudnessMb = p.getInt("loudnessMb", d.loudnessMb),
            bassStrength = p.getInt("bassStrength", d.bassStrength),
        )
    }

    fun updateSettings(transform: (KonseySettings) -> KonseySettings) {
        val s = transform(_settings.value)
        prefs().edit()
            .putString("theme", s.theme)
            .putString("filenameTemplateId", s.filenameTemplateId)
            .putString("defaultAudioFormat", s.defaultAudioFormat)
            .putBoolean("audioToMusic", s.audioToMusic)
            .putString("subtitleLangs", s.subtitleLangs)
            .putBoolean("autoSubtitles", s.autoSubtitles)
            .putBoolean("embedMetadata", s.embedMetadata)
            .putBoolean("embedThumbnailOnAudio", s.embedThumbnailOnAudio)
            .putBoolean("sponsorBlockRemove", s.sponsorBlockRemove)
            .putBoolean("clipboardAutoDetect", s.clipboardAutoDetect)
            .putBoolean("autoUpdateEngine", s.autoUpdateEngine)
            .putBoolean("nightlyEngine", s.nightlyEngine)
            .putStringSet("loggedInSites", s.loggedInSites)
            .putStringSet("rejectedSites", s.rejectedSites)
            .putBoolean("autoCheckAppUpdate", s.autoCheckAppUpdate)
            .putBoolean("liveNotifications", s.liveNotifications)
            .putString("appearance", s.appearance)
            .putBoolean("wifiOnly", s.wifiOnly)
            .putBoolean("verboseLog", s.verboseLog)
            .putBoolean("fastMode", s.fastMode)
            .putInt("fragments", s.fragments)
            .putInt("parallelJobs", s.parallelJobs)
            .putString("eqPreset", s.eqPreset)
            .putInt("loudnessMb", s.loudnessMb)
            .putInt("bassStrength", s.bassStrength)
            .apply()
        _settings.value = s
    }

    /** Arka plan denetiminin (WatchWorker) en son çalıştığı an — Xiaomi vb. teşhisi için */
    fun markWorkerRun() { prefs().edit().putLong("lastWorkerRun", System.currentTimeMillis()).apply() }
    fun lastWorkerRun(): Long = prefs().getLong("lastWorkerRun", 0L)

    // ---------- Çalma listeleri ----------

    private val _playlists = MutableStateFlow<List<UserPlaylist>>(emptyList())
    val playlists: StateFlow<List<UserPlaylist>> = _playlists.asStateFlow()

    private fun playlistsFile() = File(appContext.filesDir, "playlists.json")

    private fun loadPlaylists(): List<UserPlaylist> = runCatching {
        val f = playlistsFile()
        if (!f.exists()) return emptyList()
        val arr = JSONArray(f.readText())
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val ids = o.optJSONArray("entries") ?: JSONArray()
            UserPlaylist(
                id = o.optLong("id"),
                name = o.optString("name"),
                entryIds = (0 until ids.length()).map { ids.optLong(it) },
                createdAt = o.optLong("createdAt"),
            )
        }
    }.getOrDefault(emptyList())

    @Synchronized
    private fun savePlaylists(list: List<UserPlaylist>) {
        _playlists.value = list
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("name", it.name)
                    .put("entries", JSONArray(it.entryIds)).put("createdAt", it.createdAt)
            )
        }
        runCatching { playlistsFile().writeText(arr.toString()) }
    }

    fun createPlaylist(name: String, firstEntry: Long? = null): UserPlaylist {
        val p = UserPlaylist(System.currentTimeMillis(), name.trim().ifBlank { "Yeni liste" }, listOfNotNull(firstEntry), System.currentTimeMillis())
        savePlaylists(_playlists.value + p)
        return p
    }

    fun addToPlaylist(playlistId: Long, entryId: Long) = savePlaylists(_playlists.value.map {
        if (it.id == playlistId && entryId !in it.entryIds) it.copy(entryIds = it.entryIds + entryId) else it
    })

    fun removeFromPlaylist(playlistId: Long, entryId: Long) = savePlaylists(_playlists.value.map {
        if (it.id == playlistId) it.copy(entryIds = it.entryIds - entryId) else it
    })

    fun moveInPlaylist(playlistId: Long, entryId: Long, delta: Int) = savePlaylists(_playlists.value.map { p ->
        if (p.id != playlistId) return@map p
        val i = p.entryIds.indexOf(entryId)
        val j = (i + delta).coerceIn(0, p.entryIds.lastIndex)
        if (i < 0 || i == j) p else p.copy(entryIds = p.entryIds.toMutableList().apply { add(j, removeAt(i)) })
    })

    fun renamePlaylist(playlistId: Long, name: String) = savePlaylists(_playlists.value.map {
        if (it.id == playlistId) it.copy(name = name.trim().ifBlank { it.name }) else it
    })

    fun deletePlaylist(playlistId: Long) = savePlaylists(_playlists.value.filterNot { it.id == playlistId })

    fun lastEngineUpdate(): Long = prefs().getLong("lastEngineUpdate", 0L)
    fun markEngineUpdated() { prefs().edit().putLong("lastEngineUpdate", System.currentTimeMillis()).apply() }

    // ---------- Çerezler (yaş kısıtlı / üye içerikleri) ----------

    /** Uygulama içi giriş ekranındaki siteler: kimlik, ad, giriş adresi, çerez alan adları */
    data class LoginSite(
        val id: String,
        val label: String,
        val loginUrl: String,
        val domains: List<String>,
        /** Gerçekten giriş yapıldığını gösteren oturum çerezleri */
        val sessionCookies: List<String>,
        /** Çerezlerle birlikte giriş yapılan tarayıcının kimliği (User-Agent) gönderilsin mi */
        val sendUserAgent: Boolean = true,
    )

    val loginSites = listOf(
        LoginSite("instagram", "Instagram", "https://www.instagram.com/accounts/login/", listOf("instagram.com"), listOf("sessionid")),
        LoginSite("tiktok", "TikTok", "https://www.tiktok.com/login/phone-or-email/email", listOf("tiktok.com"), listOf("sessionid", "sessionid_ss", "sid_tt")),
        LoginSite("reddit", "Reddit", "https://www.reddit.com/login/", listOf("reddit.com"), listOf("reddit_session")),
        LoginSite("x", "X (Twitter)", "https://x.com/i/flow/login", listOf("x.com", "twitter.com"), listOf("auth_token")),
        LoginSite(
            "youtube", "YouTube", "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fm.youtube.com",
            listOf("youtube.com", "google.com"), listOf("SAPISID", "__Secure-3PSID", "LOGIN_INFO"), sendUserAgent = false,
        ),
        LoginSite("facebook", "Facebook", "https://m.facebook.com/login/", listOf("facebook.com"), listOf("c_user")),
    )

    /**
     * WebView'de yapılan girişlerin çerezlerini yt-dlp'nin okuduğu Netscape formatında
     * cookies.txt dosyasına yazar. Elle eklenmiş cookies.txt satırları korunur.
     */
    /** Bağlantının ait olduğu giriş sitesi */
    fun siteForUrl(url: String): LoginSite? {
        val host = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull() ?: return null
        val h = if (host == "youtu.be") "youtube.com" else host
        return loginSites.firstOrNull { site -> site.domains.any { h == it || h.endsWith(".$it") } }
    }

    /** Sitenin oturum çerezi WebView'de gerçekten var mı */
    private fun webViewHasSession(site: LoginSite): Boolean = runCatching {
        val cm = android.webkit.CookieManager.getInstance()
        site.domains.any { domain ->
            val raw = cm.getCookie("https://www.$domain") ?: cm.getCookie("https://$domain") ?: ""
            val names = raw.split(";").map { it.substringBefore('=').trim() }
            site.sessionCookies.any { it in names }
        }
    }.getOrDefault(false)

    /** cookies.txt'deki bir satır: (alan adı, ad, değer, bitiş) */
    private data class CookieLine(val raw: String, val domain: String, val name: String, val value: String, val expiry: Long)

    private fun readCookieLines(): List<CookieLine> = runCatching {
        val f = File(appContext.filesDir, "cookies.txt")
        if (!f.exists()) return emptyList()
        f.readLines().mapNotNull { line ->
            if (line.isBlank() || (line.startsWith("#") && !line.startsWith("#HttpOnly_"))) return@mapNotNull null
            val p = line.split('\t')
            if (p.size < 7) return@mapNotNull null
            CookieLine(line, p[0].removePrefix("#HttpOnly_").trimStart('.').lowercase(), p[5], p[6], p[4].toLongOrNull() ?: 0L)
        }
    }.getOrDefault(emptyList())

    private fun CookieLine.belongsTo(site: LoginSite) = site.domains.any { domain == it || domain.endsWith(".$it") }
    private fun CookieLine.alive() = expiry == 0L || expiry > System.currentTimeMillis() / 1000

    /** Kayıtlı cookies.txt'de bu sitenin geçerli oturum çerezi var mı (yt-dlp bunu kullanır) */
    private fun fileHasSession(site: LoginSite, lines: List<CookieLine> = readCookieLines()): Boolean =
        lines.any { it.belongsTo(site) && it.name in site.sessionCookies && it.alive() && it.value.isNotBlank() }

    /** Giriş yapılmış mı: WebView'de ya da kayıtlı çerez dosyasında oturum varsa evet */
    fun hasSession(site: LoginSite): Boolean = webViewHasSession(site) || fileHasSession(site)

    /**
     * Güncelleme, MIUI temizleyici vb. WebView çerezlerini silmiş olabilir:
     * cookies.txt'de oturumu duran siteleri WebView'e geri yükler (giriş ekranı da açık gelsin diye).
     */
    private fun restoreWebViewFromFile(lines: List<CookieLine>) {
        val cm = runCatching { android.webkit.CookieManager.getInstance() }.getOrNull() ?: return
        var restored = 0
        loginSites.filter { !webViewHasSession(it) && fileHasSession(it, lines) }.forEach { site ->
            lines.filter { it.belongsTo(site) && it.alive() }.forEach { c ->
                val exp = if (c.expiry > 0) "; Max-Age=${c.expiry - System.currentTimeMillis() / 1000}" else ""
                runCatching { cm.setCookie("https://${c.domain}", "${c.name}=${c.value}; Domain=.${c.domain}; Path=/; Secure$exp") }
            }
            restored++
            KLog.i("Hesap", "${site.label} oturumu kayıtlı çerez dosyasından geri yüklendi")
        }
        if (restored > 0) runCatching { cm.flush() }
    }

    /** Gerçekten oturumu olan siteler (Ayarlar'daki "Bağlı" durumu) */
    fun refreshLoginStatus() {
        val lines = readCookieLines()
        restoreWebViewFromFile(lines)
        val connected = loginSites.filter { webViewHasSession(it) || fileHasSession(it, lines) }.map { it.id }.toSet()
        if (connected != _settings.value.loggedInSites) {
            KLog.i("Hesap", "Bağlı hesaplar: ${connected.ifEmpty { setOf("yok") }.joinToString()}")
            updateSettings { it.copy(loggedInSites = connected) }
        }
    }

    /** Site oturumu reddettiyse Ayarlar'da "Bağlı" yerine yeniden giriş istenir */
    fun noteSessionError(url: String, error: String) {
        val site = siteForUrl(url)?.id ?: return
        val s = _settings.value
        if (site !in s.loggedInSites || site in s.rejectedSites || !YtDlp.sessionRejected(error)) return
        KLog.w("Hesap", "$site oturumu kabul edilmedi, yeniden giriş gerekli")
        updateSettings { it.copy(rejectedSites = it.rejectedSites + site) }
    }

    /** Giriş yapılan WebView'in kimliği: TikTok çerezleri yalnızca bununla birlikte kabul ediyor */
    fun saveUserAgent(ua: String) { prefs().edit().putString("webviewUserAgent", ua).apply() }
    fun userAgent(): String? = prefs().getString("webviewUserAgent", null)

    fun saveWebViewCookies(context: Context, markSite: String? = null, dropSite: String? = null): Int {
        val cm = android.webkit.CookieManager.getInstance()
        cm.flush()
        val target = File(context.filesDir, "cookies.txt")
        val allDomains = loginSites.flatMap { it.domains }
        // Daha önce elle eklenmiş, giriş sitelerine ait olmayan satırları koru
        val kept = if (target.exists()) target.readLines().filter { line ->
            line.isNotBlank() && !line.startsWith("#") &&
                allDomains.none { d -> line.substringBefore('\t').trimStart('.').endsWith(d) }
        } else emptyList()
        // WebView'de oturumu kaybolmuş ama dosyada duran sitelerin satırlarını da koru (çıkış yapılan hariç)
        val old = readCookieLines()
        val keptSites = loginSites.filter { it.id != dropSite && !webViewHasSession(it) && fileHasSession(it, old) }
        val keptSiteLines = old.filter { c -> keptSites.any { c.belongsTo(it) } }.map { it.raw }
        val keptDomains = keptSites.flatMap { it.domains }.toSet()

        val expiry = System.currentTimeMillis() / 1000 + 180L * 24 * 3600
        val lines = mutableListOf<String>()
        loginSites.forEach { site ->
            site.domains.forEach { domain ->
                if (domain in keptDomains) return@forEach
                val raw = cm.getCookie("https://www.$domain") ?: cm.getCookie("https://$domain")
                raw?.split(";")?.map { it.trim() }?.filter { it.contains('=') }?.forEach { pair ->
                    val name = pair.substringBefore('=').trim()
                    val value = pair.substringAfter('=').trim()
                    if (name.isNotEmpty()) {
                        lines += listOf(".$domain", "TRUE", "/", "TRUE", expiry.toString(), name, value).joinToString("\t")
                    }
                }
            }
        }
        val content = buildString {
            appendLine("# Netscape HTTP Cookie File")
            appendLine("# KONSEY Mobil tarafından oluşturuldu")
            (kept + keptSiteLines + lines).distinct().forEach { appendLine(it) }
        }
        target.writeText(content)
        val connected = loginSites.filter { hasSession(it) }.map { it.id }.toSet()
        updateSettings {
            it.copy(hasCookies = cookiesFile(context) != null, loggedInSites = connected, rejectedSites = it.rejectedSites - setOfNotNull(markSite, dropSite))
        }
        KLog.i("Hesap", "Çerezler kaydedildi · bağlı: ${connected.ifEmpty { setOf("yok") }.joinToString()}")
        // Dönüş: bu sitenin oturumu bulunduysa 1, bulunamadıysa 0
        val site = loginSites.firstOrNull { it.id == markSite }
        return if (site == null) lines.size else if (site.id in connected) 1 else 0
    }

    /** Bir sitenin oturumunu kapatır: WebView çerezlerini siler ve cookies.txt'yi yeniden yazar */
    fun logoutSite(context: Context, siteId: String) {
        val site = loginSites.firstOrNull { it.id == siteId } ?: return
        val cm = android.webkit.CookieManager.getInstance()
        site.domains.forEach { domain ->
            val raw = cm.getCookie("https://www.$domain") ?: cm.getCookie("https://$domain") ?: return@forEach
            raw.split(";").map { it.substringBefore('=').trim() }.filter { it.isNotEmpty() }.forEach { name ->
                cm.setCookie("https://$domain", "$name=; Max-Age=0; Domain=.$domain; Path=/")
                cm.setCookie("https://www.$domain", "$name=; Max-Age=0; Path=/")
            }
        }
        cm.flush()
        updateSettings { it.copy(loggedInSites = it.loggedInSites - siteId) }
        saveWebViewCookies(context, dropSite = siteId)
        KLog.i("Hesap", "${site.label} oturumu kapatıldı")
    }

    fun cookiesFile(context: Context): File? =
        File(context.filesDir, "cookies.txt").takeIf { it.exists() && it.length() > 0 }

    fun importCookies(context: Context, uri: Uri): Boolean {
        val target = File(context.filesDir, "cookies.txt")
        val ok = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { input.copyTo(it) }
            } != null
        }.getOrDefault(false)
        _settings.value = _settings.value.copy(hasCookies = cookiesFile(context) != null)
        return ok
    }

    fun clearCookies(context: Context) {
        File(context.filesDir, "cookies.txt").delete()
        android.webkit.CookieManager.getInstance().removeAllCookies(null)
        updateSettings { it.copy(hasCookies = false, loggedInSites = emptySet(), rejectedSites = emptySet()) }
    }

    // ---------- Geçmiş ----------

    private fun historyFile() = File(appContext.filesDir, "history.json")

    private fun loadHistory(): List<HistoryEntry> = runCatching {
        val f = historyFile()
        if (!f.exists()) return emptyList()
        val arr = JSONArray(f.readText())
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val files = o.optJSONArray("files")
            HistoryEntry(
                id = o.optLong("id"),
                url = o.optString("url"),
                title = o.optString("title"),
                platform = o.optString("platform"),
                detail = o.optString("detail"),
                kind = o.optString("kind"),
                ok = o.optBoolean("ok", true),
                error = if (o.isNull("error")) null else o.optString("error"),
                timestamp = o.optLong("timestamp"),
                files = if (files == null) emptyList() else (0 until files.length()).map { files.optString(it) },
                uris = o.optJSONArray("uris")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
                thumbnail = o.optString("thumbnail", ""),
                inHistory = o.optBoolean("inHistory", true),
                live = o.optBoolean("live", false),
                channel = o.optString("channel", ""),
            )
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun appendHistory(entry: HistoryEntry) {
        val list = (listOf(entry) + _history.value).take(MAX_HISTORY)
        _history.value = list
        saveHistory(list)
    }

    @Synchronized
    fun removeHistory(id: Long) {
        val list = _history.value.filterNot { it.id == id }
        _history.value = list
        saveHistory(list)
    }

    /** Kitaplıktan silme: kaydın dosyalarını telefondan siler ve kaydı kaldırır */
    fun deleteEntryFiles(context: Context, entry: HistoryEntry): Int {
        var n = 0
        entry.uris.forEach { u ->
            runCatching {
                val uri = Uri.parse(u)
                if (uri.scheme == "file") {
                    if (File(uri.path ?: "").delete()) n++
                } else if (context.contentResolver.delete(uri, null, null) > 0) n++
            }
        }
        removeHistory(entry.id)
        return n
    }

    // ---------- Kaldığın yerden devam ----------

    private const val RESUME_KEY = "resumePositions"
    private const val MAX_RESUME = 300

    fun resumePosition(mediaId: String): Long = runCatching {
        JSONObject(prefs().getString(RESUME_KEY, "{}") ?: "{}").optLong(mediaId, 0L)
    }.getOrDefault(0L)

    @Synchronized
    fun saveResumePosition(mediaId: String, positionMs: Long, durationMs: Long) {
        if (mediaId.isBlank() || mediaId.startsWith("http")) return // canlı akışlar için konum tutulmaz
        runCatching {
            val o = JSONObject(prefs().getString(RESUME_KEY, "{}") ?: "{}")
            // Başlarda ya da sona çok yakınsa kaydetme (bitti sayılır)
            if (positionMs < 5_000 || (durationMs > 0 && durationMs - positionMs < 8_000)) o.remove(mediaId)
            else o.put(mediaId, positionMs)
            while (o.length() > MAX_RESUME) o.remove(o.keys().next())
            prefs().edit().putString(RESUME_KEY, o.toString()).apply()
        }
    }

    @Synchronized
    fun clearHistory() {
        // Sadece geçmiş listesi temizlenir: başarılı indirmeler Kitaplık'ta kalır
        val list = _history.value.filter { it.ok && it.files.isNotEmpty() }.map { it.copy(inHistory = false) }
        _history.value = list
        saveHistory(list)
    }

    /**
     * Download/KONSEY ve Music/KONSEY'deki, kaydı olmayan video/müzikleri Kitaplık'a ekler
     * (örneğin eski sürümde geçmiş temizlenince kaybolanlar). IO iş parçacığında çağrılmalı.
     */
    fun scanLibrary(context: Context): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
        val known = _history.value.flatMap { it.uris }.mapNotNull { Uri.parse(it).lastPathSegment }.toSet()
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val found = mutableListOf<HistoryEntry>()
        runCatching {
            context.contentResolver.query(
                collection,
                arrayOf(
                    MediaStore.MediaColumns._ID,
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    MediaStore.MediaColumns.MIME_TYPE,
                    MediaStore.MediaColumns.DATE_ADDED,
                ),
                "(${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?) AND " +
                    "(${MediaStore.MediaColumns.MIME_TYPE} LIKE 'video/%' OR ${MediaStore.MediaColumns.MIME_TYPE} LIKE 'audio/%')",
                arrayOf("${Environment.DIRECTORY_DOWNLOADS}/$FOLDER/%", "${Environment.DIRECTORY_MUSIC}/$FOLDER/%"),
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    if (id.toString() in known) continue
                    val name = c.getString(1) ?: continue
                    val rel = c.getString(2)?.trimEnd('/') ?: ""
                    val mime = c.getString(3) ?: ""
                    val added = c.getLong(4) * 1000
                    found += HistoryEntry(
                        id = added + (id % 1000),
                        url = "",
                        title = name.substringBeforeLast('.'),
                        platform = "Dosya",
                        detail = name.substringAfterLast('.', "").uppercase(),
                        kind = if (mime.startsWith("audio/")) "audio" else "video",
                        ok = true,
                        error = null,
                        timestamp = added,
                        files = listOf("$rel/$name"),
                        uris = listOf(android.content.ContentUris.withAppendedId(collection, id).toString()),
                        inHistory = false,
                        live = "/$LIVE_FOLDER/" in "$rel/",
                        channel = if ("/$LIVE_FOLDER/" in "$rel/") "$rel/".substringAfter("/$LIVE_FOLDER/").substringBefore('/') else "",
                    )
                }
            }
        }
        if (found.isNotEmpty()) {
            synchronized(this) {
                val list = (_history.value + found).sortedByDescending { it.timestamp }.take(MAX_HISTORY)
                _history.value = list
                saveHistory(list)
            }
        }
        return found.size
    }

    private fun saveHistory(list: List<HistoryEntry>) {
        val arr = JSONArray()
        list.forEach { h ->
            arr.put(
                JSONObject()
                    .put("id", h.id)
                    .put("url", h.url)
                    .put("title", h.title)
                    .put("platform", h.platform)
                    .put("detail", h.detail)
                    .put("kind", h.kind)
                    .put("ok", h.ok)
                    .put("error", h.error ?: JSONObject.NULL)
                    .put("timestamp", h.timestamp)
                    .put("files", JSONArray(h.files))
                    .put("uris", JSONArray(h.uris))
                    .put("thumbnail", h.thumbnail)
                    .put("inHistory", h.inHistory)
                    .put("live", h.live)
                    .put("channel", h.channel)
            )
        }
        runCatching { historyFile().writeText(arr.toString()) }
    }

    // ---------- Dosyaları genel klasöre aktarma ----------

    private val audioExt = setOf("mp3", "m4a", "opus", "wav", "ogg", "flac", "aac")

    fun jobDir(context: Context, jobId: String) = File(File(context.cacheDir, "jobs"), jobId)

    /**
     * yt-dlp önce uygulamanın kendi önbellek klasörüne indirir (yarım dosyalar görünmesin diye),
     * sonra bitmiş dosyalar Download/KONSEY (ses ise Music/KONSEY) altına kopyalanır.
     * Kopyalanamayan dosyalar silinmez, sonuçta "failed" olarak döner.
     */
    const val LIVE_FOLDER = "Canlı"

    private val unsafeChars = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

    /** Klasör adı olarak güvenli kanal adı */
    fun safeFolder(name: String): String =
        name.replace(unsafeChars, " ").replace(Regex("\\s+"), " ").trim().trim('.').take(60).trim().ifBlank { "Diğer" }

    /** Canlı kayıtların alt klasörü: Canlı/<Kanal> */
    fun liveSubFolder(channel: String) = "$LIVE_FOLDER/${safeFolder(channel)}"

    fun exportJobFiles(context: Context, srcDir: File, subFolder: String = ""): FileExporter.Result {
        val settings = _settings.value
        return FileExporter.export(srcDir) { file ->
            val rel = file.relativeTo(srcDir).parent.orEmpty()
            val isAudio = file.extension.lowercase() in audioExt
            val base = if (isAudio && settings.audioToMusic) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_DOWNLOADS
            val relDir = listOf(base, FOLDER, subFolder, rel).filter { it.isNotEmpty() }.joinToString("/")
            "$relDir/${file.name}" to copyToPublic(context, file, relDir, isAudio)
        }
    }

    private fun mimeOf(f: File): String = when (f.extension.lowercase()) {
        "mp4" -> "video/mp4"
        "ts" -> "video/mp2t"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "opus", "ogg" -> "audio/ogg"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "srt" -> "application/x-subrip"
        "vtt" -> "text/vtt"
        else -> "application/octet-stream"
    }

    /** Dosyayı genel klasöre kopyalar ve içerik adresini döndürür; olmazsa yarım kopyayı silip hata fırlatır */
    private fun copyToPublic(context: Context, file: File, relDir: String, isAudio: Boolean): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (isAudio && relDir.startsWith(Environment.DIRECTORY_MUSIC)) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(file))
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$relDir/")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(collection, values) ?: throw IOException("Dosya kaydı oluşturulamadı")
            try {
                val out = resolver.openOutputStream(uri) ?: throw IOException("Dosya yazmaya açılamadı")
                copyFully(file, out)
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
            return uri.toString()
        }
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStorageDirectory(), relDir).apply { mkdirs() }
        val target = File(dir, file.name)
        // Önce geçici ada yaz: yarıda kalırsa aynı adlı eski dosya bozulmasın
        val tmp = File(dir, ".konsey-${System.nanoTime()}.tmp")
        try {
            copyFully(file, tmp.outputStream())
            if (!tmp.renameTo(target)) throw IOException("Dosya adı değiştirilemedi")
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
        MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), null, null)
        return Uri.fromFile(target).toString()
    }

    private fun copyFully(src: File, out: OutputStream) {
        val n = out.use { o -> src.inputStream().use { it.copyTo(o, 256 * 1024) } }
        if (n != src.length()) throw IOException("Eksik kopya: $n / ${src.length()} bayt")
    }

    // ---------- Oynatıcı ----------

    private val playableExt = setOf("mp4", "webm", "mkv", "mov", "m4v", "mp3", "m4a", "opus", "ogg", "wav", "flac", "aac")

    data class Playable(val uri: Uri, val name: String, val isAudio: Boolean)

    /** İndirilen dosyalar arasından oynatılabilir ilkini bulur (eski kayıtlar için MediaStore'da arar) */
    fun findPlayable(context: Context, files: List<String>, uris: List<String>): Playable? {
        files.forEachIndexed { i, rel ->
            val name = rel.substringAfterLast('/')
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext !in playableExt) return@forEachIndexed
            val uri = uris.getOrNull(i)?.takeIf { it.isNotBlank() }?.let(Uri::parse) ?: resolveRelative(context, rel)
            if (uri != null) return Playable(uri, name, ext in audioExt)
        }
        return null
    }

    private fun resolveRelative(context: Context, rel: String): Uri? = runCatching {
        val dir = rel.substringBeforeLast('/') + "/"
        val name = rel.substringAfterLast('/')
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
            context.contentResolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=?",
                arrayOf(dir, name),
                null,
            )?.use { c -> if (c.moveToFirst()) android.content.ContentUris.withAppendedId(collection, c.getLong(0)) else null }
        } else {
            @Suppress("DEPRECATION")
            File(Environment.getExternalStorageDirectory(), rel).takeIf { it.exists() }?.let { Uri.fromFile(it) }
        }
    }.getOrNull()
}
