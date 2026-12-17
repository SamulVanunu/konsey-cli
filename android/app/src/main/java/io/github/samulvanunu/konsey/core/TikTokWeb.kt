package io.github.samulvanunu.konsey.core

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume

/**
 * TikTok yedek indiricisi.
 *
 * TikTok, yt-dlp'nin isteklerini tarayıcı parmak izinden tanıyıp engelleyebiliyor (403 / "Unable to extract").
 * Bu durumda sayfayı telefonun kendi tarayıcı motoruyla (görünmeyen bir WebView) açıp video adresini
 * sayfanın içinden alır ve aynı çerez + tarayıcı kimliğiyle indirir. Giriş gerektirmez.
 */
object TikTokWeb {

    data class Info(
        val id: String,
        val title: String,
        val author: String,
        val thumbnail: String,
        val playUrl: String,
        val altUrl: String,
        val width: Int,
        val height: Int,
        val duration: Double,
        val pageUrl: String,
    )

    fun isTikTok(url: String) = Storage.siteForUrl(url)?.id == "tiktok"

    /** Masaüstü Chrome kimliği (WebView'in Chrome sürümüyle): TikTok'un standart sayfası bununla gelir */
    private fun desktopUa(context: Context): String {
        val ver = runCatching {
            Regex("""Chrome/([\d.]+)""").find(WebSettings.getDefaultUserAgent(context))?.groupValues?.get(1)
        }.getOrNull() ?: "131.0.0.0"
        return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$ver Safari/537.36"
    }

    private const val JS = """(function(){try{
var e=document.getElementById('__UNIVERSAL_DATA_FOR_REHYDRATION__');
if(!e){return document.readyState==='complete'?'NODATA':'';}
var d=JSON.parse(e.textContent);var s=d.__DEFAULT_SCOPE__||{};var vd=s['webapp.video-detail'];
if(!vd){return 'NODETAIL';}
if(!vd.itemInfo){return 'STATUS:'+(vd.statusCode||'')+':'+(vd.statusMsg||'');}
var it=vd.itemInfo.itemStruct||{};var v=it.video||{};
var b=(v.bitrateInfo&&v.bitrateInfo[0]&&v.bitrateInfo[0].PlayAddr&&v.bitrateInfo[0].PlayAddr.UrlList)||[];
return JSON.stringify({id:it.id||'',desc:it.desc||'',author:(it.author||{}).uniqueId||'',
cover:v.cover||v.originCover||'',play:v.playAddr||b[0]||'',alt:v.downloadAddr||b[1]||'',
w:v.width||0,h:v.height||0,dur:v.duration||0});
}catch(x){return 'ERR:'+x;}})()"""

    /** Sayfayı görünmeyen tarayıcıda açıp video bilgisini çıkarır */
    suspend fun extract(context: Context, rawUrl: String): Info? {
        val url = runCatching { YtDlp.resolveShareLink(rawUrl) }.getOrDefault(rawUrl)
        KLog.i("TikTok", "Yedek yöntem: sayfa tarayıcıda açılıyor · $url")
        val result = withTimeoutOrNull(35_000) {
            withContext(Dispatchers.Main) { loadAndRead(context.applicationContext, url) }
        }
        if (result == null) {
            KLog.w("TikTok", "Yedek yöntem: zaman aşımı")
            return null
        }
        if (!result.startsWith("{")) {
            KLog.w("TikTok", "Yedek yöntem: video bilgisi bulunamadı ($result)")
            return null
        }
        return runCatching {
            val o = JSONObject(result)
            val play = o.optString("play")
            if (play.isBlank()) {
                KLog.w("TikTok", "Yedek yöntem: video adresi yok (fotoğraf gönderisi olabilir)")
                return null
            }
            val desc = o.optString("desc").replace(Regex("\\s+"), " ").trim()
            val author = o.optString("author")
            Info(
                id = o.optString("id"),
                title = desc.take(120).ifBlank { "TikTok @$author" },
                author = author,
                thumbnail = o.optString("cover"),
                playUrl = play,
                altUrl = o.optString("alt"),
                width = o.optInt("w"),
                height = o.optInt("h"),
                duration = o.optDouble("dur", 0.0),
                pageUrl = url,
            ).also { KLog.i("TikTok", "Yedek yöntem: bulundu · ${it.title.take(60)} · ${it.width}x${it.height}") }
        }.getOrNull()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun loadAndRead(context: Context, url: String): String = suspendCancellableCoroutine { cont ->
        val handler = Handler(Looper.getMainLooper())
        val web = WebView(context)
        var done = false
        fun finish(value: String) {
            if (done) return
            done = true
            handler.removeCallbacksAndMessages(null)
            runCatching {
                web.stopLoading()
                web.destroy()
            }
            if (cont.isActive) cont.resume(value)
        }
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.userAgentString = desktopUa(context)
        web.settings.blockNetworkImage = true
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            runCatching { androidx.webkit.WebSettingsCompat.setRequestedWithHeaderOriginAllowList(web.settings, emptySet()) }
        }
        web.webViewClient = WebViewClient()

        var tries = 0
        val poll = object : Runnable {
            override fun run() {
                if (done) return
                tries++
                web.evaluateJavascript(JS) { raw ->
                    // evaluateJavascript sonucu JSON dizgesi olarak gelir
                    val v = runCatching { org.json.JSONTokener(raw).nextValue() as? String }.getOrNull() ?: ""
                    when {
                        v.startsWith("{") -> finish(v)
                        v.startsWith("STATUS:") -> finish(v)
                        tries >= 28 -> finish(v.ifBlank { "BOŞ" })
                        else -> handler.postDelayed(this, 1000)
                    }
                }
            }
        }
        cont.invokeOnCancellation { handler.post { finish("İPTAL") } }
        web.loadUrl(url, mapOf("Referer" to "https://www.tiktok.com/"))
        handler.postDelayed(poll, 2000)
    }

    /**
     * Videoyu sayfanın çerezleri ve aynı tarayıcı kimliğiyle indirir.
     * @return indirilen dosya
     */
    fun download(
        context: Context,
        info: Info,
        outFile: File,
        isCanceled: () -> Boolean,
        onProgress: (percent: Float, speed: String, etaSec: Long) -> Unit,
    ): File {
        val ua = desktopUa(context)
        var lastError: Throwable? = null
        for (u in listOf(info.playUrl, info.altUrl).filter { it.isNotBlank() }.distinct()) {
            try {
                fetch(u, ua, outFile, isCanceled, onProgress)
                if (outFile.length() > 10_000) return outFile
                error("Dosya çok küçük (${outFile.length()} bayt)")
            } catch (t: Throwable) {
                lastError = t
                KLog.w("TikTok", "Yedek indirme denemesi başarısız: ${t.message}")
                outFile.delete()
                if (isCanceled()) throw t
            }
        }
        throw lastError ?: IllegalStateException("TikTok video adresi yok")
    }

    private fun fetch(
        url: String,
        ua: String,
        outFile: File,
        isCanceled: () -> Boolean,
        onProgress: (Float, String, Long) -> Unit,
    ) {
        var current = url
        var conn: HttpURLConnection? = null
        // Yönlendirmeleri elle izle (alan adı değişince çerezi yeniden ekle)
        for (hop in 0 until 6) {
            val c = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", ua)
                setRequestProperty("Referer", "https://www.tiktok.com/")
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Range", "bytes=0-")
                val cookies = listOfNotNull(
                    CookieManager.getInstance().getCookie(current),
                    CookieManager.getInstance().getCookie("https://www.tiktok.com"),
                ).joinToString("; ")
                if (cookies.isNotBlank()) setRequestProperty("Cookie", cookies)
            }
            val code = c.responseCode
            if (code in 300..399) {
                current = URL(URL(current), c.getHeaderField("Location") ?: error("Yönlendirme adresi yok")).toString()
                c.disconnect()
            } else {
                if (code !in 200..299) {
                    c.disconnect()
                    error("HTTP $code")
                }
                conn = c
                break
            }
        }
        val c = conn ?: error("Çok fazla yönlendirme")
        try {
            val total = c.contentLengthLong
            val start = System.currentTimeMillis()
            var read = 0L
            var lastReport = 0L
            c.inputStream.use { input ->
                outFile.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (isCanceled()) error("İptal edildi")
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        read += n
                        val now = System.currentTimeMillis()
                        if (now - lastReport > 500) {
                            lastReport = now
                            val secs = ((now - start) / 1000.0).coerceAtLeast(0.1)
                            val bps = read / secs
                            val pct = if (total > 0) read * 100f / total else -1f
                            val eta = if (total > 0 && bps > 0) ((total - read) / bps).toLong() else 0L
                            onProgress(pct, Format.formatBytes(bps.toLong()) + "/s", eta)
                        }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
    }
}
