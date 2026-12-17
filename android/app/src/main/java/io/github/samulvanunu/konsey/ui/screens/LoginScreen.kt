package io.github.samulvanunu.konsey.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.TopBar
import io.github.samulvanunu.konsey.ui.theme.K
import io.github.samulvanunu.konsey.ui.theme.KonseyFonts

/**
 * Uygulama içi giriş: kullanıcı sitenin kendi giriş sayfasında oturum açar,
 * KAYDET'e basınca oturum çerezleri yt-dlp'nin okuduğu cookies.txt'ye yazılır.
 * Şifre hiçbir yere gönderilmez ya da kaydedilmez; yalnızca sitenin kendi çerezleri telefonda kalır.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(vm: MainViewModel, siteId: String, onBack: () -> Unit) {
    val c = K.c
    val context = LocalContext.current
    val site = Storage.loginSites.firstOrNull { it.id == siteId }
    if (site == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    var progress by remember { mutableIntStateOf(0) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    fun save() {
        webView?.settings?.userAgentString?.let { Storage.saveUserAgent(it) }
        val ok = Storage.saveWebViewCookies(context, site.id) > 0
        if (ok) {
            vm.toast("${site.label} oturumu kaydedildi. Bağlantıyı tekrar deneyin.")
            onBack()
        } else {
            // Oturum çerezi yok: kullanıcı henüz giriş yapmamış, ekranda kalsın
            vm.toast("${site.label} girişi algılanmadı. Önce sayfada giriş yapın, sonra KAYDET'e basın.")
        }
    }

    BackHandler {
        val w = webView
        if (w != null && w.canGoBack()) w.goBack() else onBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            CookieManager.getInstance().flush()
            webView?.destroy()
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("GİRİŞ: ${site.label.uppercase()}", onBack = onBack) {
            Text(
                "KAYDET",
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.accent)
                    .clickable(role = Role.Button) { save() }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                style = TextStyle(fontFamily = KonseyFonts.display, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.sp, color = c.onAccent),
            )
        }
        Text(
            "Giriş yaptıktan sonra KAYDET'e bas. Şifren KONSEY'e iletilmez; yalnızca sitenin oturum çerezi bu telefonda saklanır.",
            style = KType.mono.copy(lineHeight = 16.sp),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
        )
        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = c.accentText,
                trackColor = c.surface2,
            )
        } else {
            Box(Modifier.fillMaxWidth().height(2.dp).background(c.divider))
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    // WebView izlerini kaldır: "; wv" ve "Version/4.0" görünce TikTok/Google girişi boş sayfa gösteriyor
                    settings.userAgentString = settings.userAgentString.replace("; wv", "").replace(Regex("""Version/[\d.]+\s*"""), "")
                    settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    // WebView her isteğe uygulamanın adını (X-Requested-With) ekliyor; siteler bununla tanıyıp engelliyor
                    if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                        runCatching { androidx.webkit.WebSettingsCompat.setRequestedWithHeaderOriginAllowList(settings, emptySet()) }
                    }
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = WebViewClient()
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }
                    }
                    loadUrl(site.loginUrl)
                    webView = this
                }
            },
        )
    }
}
