package io.github.samulvanunu.konsey.core

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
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
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Yedek indirici (tüm siteler, YouTube hariç).
 *
 * yt-dlp bir sitede başarısız olursa sayfa telefonun kendi tarayıcı motoruyla, görünmeden açılır;
 * video adresi sayfanın içinden (meta etiketleri, <video>, sayfa verisi) ve ağ trafiğinden yakalanır,
 * aynı çerez ve tarayıcı kimliğiyle indirilir. TikTok için özel okuyucu kullanılır.
 */
object WebGrab {

    data class Media(
        val title: String,
        val author: String,
        val thumbnail: String,
        /** Denenecek adresler, en iyiden başlayarak */
        val urls: List<String>,
        val isHls: Boolean,
        val width: Int,
        val height: Int,
        val duration: Double,
        val pageUrl: String,
        val userAgent: String,
        val site: String,
    )

    /** YouTube'un akışları sayfadan yakalanamaz; orada yedek yöntem yok */
    fun eligible(url: String): Boolean {
        val h = runCatching { android.net.Uri.parse(url).host?.lowercase() }.getOrNull() ?: return false
        return !(h.endsWith("youtube.com") || h == "youtu.be" || h.endsWith("googlevideo.com"))
    }

    private fun mobileUa(context: Context): String =
        WebSettings.getDefaultUserAgent(context).replace("; wv", "").replace(Regex("""Version/[\d.]+\s*"""), "")

    suspend fun extract(context: Context, rawUrl: String): Media? {
        if (TikTokWeb.isTikTok(rawUrl)) {
            val t = TikTokWeb.extract(context, rawUrl) ?: return null
            return Media(
                t.title, t.author, t.thumbnail, listOf(t.playUrl, t.altUrl).filter { it.isNotBlank() }.distinct(),
                isHls = false, width = t.width, height = t.height, duration = t.duration,
                pageUrl = t.pageUrl, userAgent = TikTokWeb.desktopUa(context), site = "TikTok",
            )
        }
        val url = runCatching { YtDlp.resolveShareLink(rawUrl) }.getOrDefault(rawUrl)
        val site = Format.platformName(null, url)
        // Bağlantı zaten bir video dosyasıysa sayfa açmaya gerek yok
        val path = runCatching { android.net.Uri.parse(url).path.orEmpty() }.getOrDefault("")
        if (mediaUrl.containsMatchIn(path)) {
            val name = path.substringAfterLast('/').substringBeforeLast('.').ifBlank { "Video" }
            return Media(
                name, "", "", listOf(url), isHls = path.endsWith(".m3u8", true), width = 0, height = 0, duration = 0.0,
                pageUrl = url, userAgent = mobileUa(context), site = site,
            )
        }
        KLog.i("Yedek", "$site: sayfa tarayıcıda açılıyor · $url")
        val ua = mobileUa(context)
        val r = withTimeoutOrNull(40_000) {
            withContext(Dispatchers.Main) { sniff(context.applicationContext, url, ua) }
        }
        if (r == null || r.candidates.isEmpty()) {
            KLog.w("Yedek", "$site: sayfada video bulunamadı")
            return null
        }
        val ranked = r.candidates.sortedByDescending { it.second }.map { it.first }.distinct()
        val hls = ranked.first().contains(".m3u8")
        // Hata sayfasının başlığı ("429 Too Many Requests", "403 Forbidden"…) video adı olmasın
        val rawTitle = r.title.replace(Regex("\\s+"), " ").trim()
        val errorTitle = Regex("""^\d{3}\b|too many requests|forbidden|not found|access denied|just a moment""", RegexOption.IGNORE_CASE)
        val title = rawTitle.takeUnless { errorTitle.containsMatchIn(it) }.orEmpty().take(120).ifBlank { "$site videosu" }
        KLog.i("Yedek", "$site: ${ranked.size} video adresi bulundu · ilk: ${ranked.first().take(120)}")
        return Media(
            title, "", r.thumb, if (hls) ranked.take(1) else ranked.filterNot { it.contains(".m3u8") }.take(5),
            isHls = hls, width = 0, height = 0, duration = 0.0, pageUrl = url, userAgent = ua, site = site,
        )
    }

    private data class SniffResult(val title: String, val thumb: String, val candidates: List<Pair<String, Int>>)

    // Sayfa verisindeki video anahtarları (Facebook, Instagram, X, genel)
    private const val JS = """(function(){try{
var o={title:'',thumb:'',urls:[]};
function m(p){var e=document.querySelector('meta[property="'+p+'"],meta[name="'+p+'"]');return e?(e.getAttribute('content')||''):'';}
function add(u,s){if(u&&typeof u==='string'&&u.indexOf('http')===0)o.urls.push([u,s]);}
o.title=m('og:title')||m('twitter:title')||document.title||'';
o.thumb=m('og:image')||m('twitter:image')||'';
add(m('og:video:secure_url'),80);add(m('og:video:url'),80);add(m('og:video'),80);add(m('twitter:player:stream'),75);
var vs=document.querySelectorAll('video');
for(var i=0;i<vs.length;i++){var v=vs[i];add(v.currentSrc||v.src,60);var ss=v.querySelectorAll('source');for(var j=0;j<ss.length;j++)add(ss[j].src,60);try{v.muted=true;var p=v.play();if(p&&p.catch)p.catch(function(){});}catch(e){}}
var h=document.documentElement.innerHTML;
var keys=[['browser_native_hd_url',100],['playable_url_quality_hd',98],['hd_src',96],['hd_src_no_ratelimit',96],['browser_native_sd_url',72],['playable_url',70],['sd_src',68],['video_url',85],['contentUrl',65]];
for(var k=0;k<keys.length;k++){var re=new RegExp('"'+keys[k][0]+'"\\s*:\\s*"(https?:[^"]+)"','g');var x,n=0;while((x=re.exec(h))&&n<3){n++;try{add(JSON.parse('"'+x[1]+'"'),keys[k][1]);}catch(e){}}}
var sp=document.querySelectorAll('shreddit-player,shreddit-player-2,[packaged-media-json]');
for(var a=0;a<sp.length;a++){add(sp[a].getAttribute('src'),88);var pj=sp[a].getAttribute('packaged-media-json');
if(pj){try{var pm=JSON.parse(pj);var pr=(pm.playbackMp4s&&pm.playbackMp4s.permutations)||[];var bestU='',bestH=0;
for(var b=0;b<pr.length;b++){var src=pr[b].source||{};var dh=(src.dimensions||{}).height||0;if(src.url&&dh>=bestH){bestH=dh;bestU=src.url;}}
add(bestU,78);}catch(e){}}}
var rd=/https:\/\/v\.redd\.it\/[A-Za-z0-9]+\/HLSPlaylist\.m3u8[^"'\s<>]*/g;var z,q=0;while((z=rd.exec(h))&&q<2){q++;add(z[0].replace(/&amp;/g,'&'),86);}
var hk=/"hls_url"\s*:\s*"(https?:[^"]+)"/g;var w,r=0;while((w=hk.exec(h))&&r<2){r++;try{add(JSON.parse('"'+w[1]+'"'),86);}catch(e){}}
var vv=/"video_versions"\s*:\s*\[\s*\{[^\]]*?"url"\s*:\s*"(https?:[^"]+)"/g;var y,c=0;while((y=vv.exec(h))&&c<2){c++;try{add(JSON.parse('"'+y[1]+'"'),90);}catch(e){}}
return JSON.stringify(o);
}catch(x){return '';}})()"""

    private val mediaUrl = Regex("""\.(mp4|m3u8|webm|mov)(\?|$)""", RegexOption.IGNORE_CASE)

    /** Parça / tek kanallı akışlar: tek başına indirilince sessiz ya da yarım olur */
    private fun isFragment(u: String): Boolean {
        val l = u.lowercase()
        return "bytestart=" in l || ".m4s" in l || "/dash_audio" in l || "dash_audio" in l ||
            "audio" in l.substringBefore('?').substringAfterLast('/') || "/range/" in l || "init.mp4" in l
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun sniff(context: Context, url: String, ua: String): SniffResult = suspendCancellableCoroutine { cont ->
        val handler = Handler(Looper.getMainLooper())
        val web = WebView(context)
        val net = ConcurrentHashMap<String, Int>()
        val found = LinkedHashMap<String, Int>()
        var title = ""
        var thumb = ""
        var done = false
        val started = System.currentTimeMillis()

        fun finish() {
            if (done) return
            done = true
            handler.removeCallbacksAndMessages(null)
            runCatching { web.stopLoading(); web.destroy() }
            net.forEach { (u, s) -> if (!found.containsKey(u)) found[u] = s }
            val list = found.filterKeys { !isFragment(it) }.toList()
            if (cont.isActive) cont.resume(SniffResult(title, thumb, list))
        }

        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.settings.userAgentString = ua
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            runCatching { androidx.webkit.WebSettingsCompat.setRequestedWithHeaderOriginAllowList(web.settings, emptySet()) }
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val u = request?.url?.toString() ?: return null
                val l = u.lowercase()
                when {
                    ".m3u8" in l -> net.putIfAbsent(u, 45)
                    mediaUrl.containsMatchIn(l) -> net.putIfAbsent(u, 55)
                    "video.twimg.com" in l && "/vid/" in l -> net.putIfAbsent(u, 58)
                }
                return null
            }
        }

        val poll = object : Runnable {
            override fun run() {
                if (done) return
                web.evaluateJavascript(JS) { raw ->
                    val v = runCatching { org.json.JSONTokener(raw).nextValue() as? String }.getOrNull() ?: ""
                    if (v.startsWith("{")) runCatching {
                        val o = JSONObject(v)
                        if (title.isBlank()) title = o.optString("title")
                        if (thumb.isBlank()) thumb = o.optString("thumb")
                        val arr = o.optJSONArray("urls")
                        if (arr != null) for (i in 0 until arr.length()) {
                            val p = arr.optJSONArray(i) ?: continue
                            val u = p.optString(0)
                            if (u.isNotBlank() && !u.startsWith("blob:")) found[u] = maxOf(found[u] ?: 0, p.optInt(1))
                        }
                    }
                    val elapsed = System.currentTimeMillis() - started
                    val best = (found.filterKeys { !isFragment(it) }.values + net.filterKeys { !isFragment(it) }.values).maxOrNull() ?: 0
                    when {
                        best >= 70 && elapsed > 4_000 -> finish()
                        best > 0 && elapsed > 12_000 -> finish()
                        elapsed > 25_000 -> finish()
                        else -> handler.postDelayed(this, 1000)
                    }
                }
            }
        }
        cont.invokeOnCancellation { handler.post { finish() } }
        web.loadUrl(url)
        handler.postDelayed(poll, 2500)
    }

    /** Bulunan video için format ekranının beklediği bilgi */
    fun toVideoInfo(m: Media): VideoInfo {
        val short = if (m.width > 0 && m.height > 0) minOf(m.width, m.height) else 0
        return VideoInfo(
            id = m.pageUrl.hashCode().toString(),
            title = m.title,
            uploader = m.author,
            duration = m.duration.takeIf { it > 0 },
            extractor = m.site,
            webpageUrl = m.pageUrl,
            thumbnail = m.thumbnail,
            resolutions = if (short > 0) listOf(
                Resolution(short, m.width, m.height, m.height > m.width, 30.0, 0L)
            ) else emptyList(),
            bestAudioSize = 0L,
            hasSubtitles = false,
            subLangs = emptyList(),
            chapters = emptyList(),
        )
    }

    /** Düz video dosyasını (mp4) çerez + aynı tarayıcı kimliğiyle indirir */
    fun downloadFile(
        m: Media,
        outFile: File,
        isCanceled: () -> Boolean,
        onProgress: (percent: Float, speed: String, etaSec: Long) -> Unit,
    ): File {
        var lastError: Throwable? = null
        for (u in m.urls) {
            try {
                fetch(u, m.userAgent, m.pageUrl, outFile, isCanceled, onProgress)
                if (outFile.length() > 10_000) return outFile
                error("Dosya çok küçük (${outFile.length()} bayt)")
            } catch (t: Throwable) {
                lastError = t
                KLog.w("Yedek", "İndirme denemesi başarısız: ${t.message} · ${u.take(100)}")
                outFile.delete()
                if (isCanceled()) throw t
            }
        }
        throw lastError ?: IllegalStateException("Video adresi yok")
    }

    private fun fetch(
        url: String,
        ua: String,
        referer: String,
        outFile: File,
        isCanceled: () -> Boolean,
        onProgress: (Float, String, Long) -> Unit,
    ) {
        var current = url
        var conn: HttpURLConnection? = null
        for (hop in 0 until 6) {
            val c = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", ua)
                setRequestProperty("Referer", referer)
                setRequestProperty("Accept", "*/*")
                val cookies = listOfNotNull(
                    CookieManager.getInstance().getCookie(current),
                    CookieManager.getInstance().getCookie(referer),
                ).joinToString("; ")
                if (cookies.isNotBlank()) setRequestProperty("Cookie", cookies)
            }
            val code = c.responseCode
            if (code in 300..399) {
                current = URL(URL(current), c.getHeaderField("Location") ?: error("Yönlendirme adresi yok")).toString()
                c.disconnect()
                continue
            }
            if (code !in 200..299) {
                c.disconnect()
                error("HTTP $code")
            }
            val type = c.contentType.orEmpty()
            if (type.startsWith("text/") || type.contains("json")) {
                c.disconnect()
                error("Video değil ($type)")
            }
            conn = c
            break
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
