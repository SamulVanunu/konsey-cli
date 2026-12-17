package io.github.samulvanunu.konsey

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import io.github.samulvanunu.konsey.player.PipState
import io.github.samulvanunu.konsey.widget.KonseyWidget
import io.github.samulvanunu.konsey.player.PlayerConnection
import io.github.samulvanunu.konsey.player.PlayerQueue
import io.github.samulvanunu.konsey.ui.KonseyNav
import io.github.samulvanunu.konsey.ui.MainViewModel
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    /** Bildirime dokunulunca açılacak ekran ("downloads" / "player") */
    val openRoute = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNeededPermissions()
        if (savedInstanceState == null) handleIntent(intent)
        setContent { KonseyNav(vm, openRoute) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            vm.onShared(intent.getStringExtra(Intent.EXTRA_TEXT))
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_DOWNLOADS, false)) openRoute.value = "downloads"
        if (intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)) openRoute.value = "player"
        intent.getStringExtra(EXTRA_OPEN_ROUTE)?.let { openRoute.value = it }
        // Widget: "Panodan indir" — pano yalnızca pencere odaktayken okunabilir
        if (intent.action == KonseyWidget.ACTION_PASTE) pasteOnFocus = true
    }

    // ---------- Oynatıcı bağlantısı ve PiP ----------

    override fun onStart() {
        super.onStart()
        PlayerConnection.connect(this)
    }

    override fun onStop() {
        super.onStop()
        if (!isInPictureInPictureModeCompat()) PlayerConnection.release()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (PipState.eligible) enterPip()
    }

    fun enterPip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder().setAspectRatio(PipState.aspect).build()
            )
        }
    }

    private fun isInPictureInPictureModeCompat(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PipState.inPip.value = isInPictureInPictureMode
        if (!isInPictureInPictureMode) {
            // PiP penceresi kapatıldıysa (uygulamaya geri dönülmediyse) videoyu durdur; sesler arka planda sürer
            val c = PlayerConnection.controller.value
            window.decorView.postDelayed({
                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                    c != null && !PlayerQueue.isAudio(c.currentMediaItem)
                ) {
                    runCatching { c.pause() }
                }
            }, 400)
        }
    }

    private var pasteOnFocus = false

    // Android 10+ panoyu yalnızca uygulama odaktayken okutur
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val text = runCatching { cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() }.getOrNull()
        if (pasteOnFocus) {
            pasteOnFocus = false
            vm.pasteAndGo(text)
        } else {
            vm.onClipboardText(text)
        }
    }

    private fun requestNeededPermissions() {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT <= 28) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (perms.isNotEmpty()) requestPermissions(perms.toTypedArray(), 1)
    }

    companion object {
        const val EXTRA_OPEN_DOWNLOADS = "open_downloads"
        const val EXTRA_OPEN_PLAYER = "open_player"
        const val EXTRA_OPEN_ROUTE = "open_route"
    }
}
