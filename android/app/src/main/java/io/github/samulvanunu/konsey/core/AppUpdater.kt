package io.github.samulvanunu.konsey.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import io.github.samulvanunu.konsey.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Uygulamanın kendi güncellemesi: GitHub Releases'teki en yeni "mobile-v…" sürümünü bulur,
 * telefonun işlemci mimarisine uygun APK'yı indirir ve Android kurulum ekranını açar.
 */
object AppUpdater {

    private const val REPO = "SamulVanunu/konsey-cli"
    private const val CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000

    data class Release(
        val version: String,
        val tag: String,
        val apkUrl: String,
        val apkName: String,
        val sizeBytes: Long,
        val notes: String,
        val pageUrl: String,
    )

    sealed class State {
        data object Idle : State()
        data object Checking : State()
        data object UpToDate : State()
        data class Available(val release: Release) : State()
        data class Downloading(val release: Release, val percent: Int) : State()
        data class Ready(val release: Release, val file: File) : State()
        data class Error(val message: String) : State()
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    val currentVersion: String get() = BuildConfig.VERSION_NAME

    /** "1.0.2" / "mobile-v1.0.2" / "1.0.0-dev.6" → [1,0,2] */
    fun parseVersion(v: String): List<Int> =
        v.removePrefix("mobile-v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }

    fun isNewer(remote: String, local: String): Boolean {
        val a = parseVersion(remote)
        val b = parseVersion(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun http(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "KONSEY-Mobil/$currentVersion")
        }

    /** Otomatik kontrol: ayar açıksa ve son kontrolden 6 saat geçtiyse */
    suspend fun autoCheck(context: Context, intervalMs: Long = CHECK_INTERVAL_MS) {
        if (!Storage.settings.value.autoCheckAppUpdate) return
        val last = Storage.prefs().getLong("lastAppCheck", 0L)
        if (System.currentTimeMillis() - last < intervalMs) return
        check(context, manual = false)
    }

    suspend fun check(context: Context, manual: Boolean): State = withContext(Dispatchers.IO) {
        if (_state.value is State.Downloading) return@withContext _state.value
        _state.value = State.Checking
        val result = try {
            val conn = http("https://api.github.com/repos/$REPO/releases?per_page=50")
            val body = try {
                if (conn.responseCode != 200) error("GitHub yanıtı: HTTP ${conn.responseCode}")
                conn.inputStream.bufferedReader().readText()
            } finally {
                conn.disconnect()
            }
            Storage.prefs().edit().putLong("lastAppCheck", System.currentTimeMillis()).apply()
            val release = latestMobileRelease(JSONArray(body))
            when {
                release == null -> State.UpToDate
                !isNewer(release.version, currentVersion) -> State.UpToDate
                !manual && Storage.prefs().getString("skippedVersion", null) == release.version -> State.Idle
                else -> State.Available(release)
            }
        } catch (t: Throwable) {
            KLog.w("Güncelleme", "Sürüm denetimi başarısız: ${t.message ?: t}")
            if (manual) State.Error("Güncelleme kontrol edilemedi: ${t.message ?: t}") else State.Idle
        }
        _state.value = result
        result
    }

    /** GitHub listeyi sürüm sırasına göre vermez (ör. 1.0.9, 1.0.10'dan önce gelir): en yüksek sürümü seç */
    private fun latestMobileRelease(arr: JSONArray): Release? {
        var best: Release? = null
        for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            if (r.optBoolean("draft") || r.optBoolean("prerelease")) continue
            val tag = r.optString("tag_name")
            if (!tag.startsWith("mobile-v")) continue
            val assets = r.optJSONArray("assets") ?: continue
            val apks = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
                .filter { it.optString("name").endsWith(".apk") }
            if (apks.isEmpty()) continue
            // Telefonun desteklediği ilk mimari; yoksa universal
            val pick = Build.SUPPORTED_ABIS.firstNotNullOfOrNull { abi ->
                apks.firstOrNull { it.optString("name").endsWith("-$abi.apk") }
            } ?: apks.firstOrNull { it.optString("name").contains("universal") } ?: apks.first()
            val rel = Release(
                version = tag.removePrefix("mobile-v"),
                tag = tag,
                apkUrl = pick.optString("browser_download_url"),
                apkName = pick.optString("name"),
                sizeBytes = pick.optLong("size"),
                notes = r.optString("body").take(1500),
                pageUrl = r.optString("html_url"),
            )
            if (best == null || isNewer(rel.version, best.version)) best = rel
        }
        return best
    }

    fun skip(release: Release) {
        Storage.prefs().edit().putString("skippedVersion", release.version).apply()
        _state.value = State.Idle
    }

    fun dismissError() {
        if (_state.value is State.Error || _state.value is State.UpToDate) _state.value = State.Idle
    }

    /** APK'yı uygulamanın önbelleğine indirir; bitince kurulum ekranını açar */
    suspend fun download(context: Context, release: Release) = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, release.apkName)
        try {
            _state.value = State.Downloading(release, 0)
            val conn = http(release.apkUrl).apply {
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/octet-stream")
            }
            try {
                if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
                conn.inputStream.use { input ->
                    target.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        var lastPct = -1
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            val pct = if (total > 0) ((done * 100) / total).toInt() else 0
                            if (pct != lastPct) {
                                lastPct = pct
                                _state.value = State.Downloading(release, pct)
                            }
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
            _state.value = State.Ready(release, target)
            withContext(Dispatchers.Main) { install(context, target) }
        } catch (t: Throwable) {
            KLog.e("Güncelleme", "APK indirilemedi", t)
            target.delete()
            _state.value = State.Error("İndirme başarısız: ${t.message ?: t}")
        }
    }

    /** Android kurulum ekranını açar. "Bilinmeyen uygulamalar" izni yoksa önce o ayarı açar. */
    fun install(context: Context, file: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }
}
