package io.github.samulvanunu.konsey.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.OutlineButton
import io.github.samulvanunu.konsey.ui.components.TopBar
import io.github.samulvanunu.konsey.ui.theme.K

/** İndirilen video/sesleri uygulama içinde oynatır (Media3 ExoPlayer) */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
fun PlayerScreen(vm: MainViewModel, onBack: () -> Unit) {
    val c = K.c
    val context = LocalContext.current
    val item by vm.player.collectAsStateWithLifecycle()
    val media = item
    if (media == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val exo = remember(media.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(media.uri))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(exo) { onDispose { exo.release() } }

    fun share() {
        runCatching {
            val type = context.contentResolver.getType(media.uri) ?: if (media.isAudio) "audio/*" else "video/*"
            val send = Intent(Intent.ACTION_SEND).apply {
                this.type = type
                putExtra(Intent.EXTRA_STREAM, media.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "Paylaş"))
        }.onFailure { vm.toast("Bu dosya paylaşılamadı.") }
    }

    fun openWith() {
        runCatching {
            val type = context.contentResolver.getType(media.uri) ?: if (media.isAudio) "audio/*" else "video/*"
            val view = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(media.uri, type)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(view, "Birlikte aç"))
        }.onFailure { vm.toast("Bu dosyayı açabilecek uygulama bulunamadı.") }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(if (media.isAudio) "DİNLE" else "İZLE", onBack = onBack) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { share() },
                contentAlignment = Alignment.Center,
            ) { Icon(KIcons.Share, "Paylaş", tint = c.text, modifier = Modifier.size(20.dp)) }
        }

        if (media.isAudio) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(c.surface2),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(KIcons.Music, null, tint = c.accentText, modifier = Modifier.size(72.dp))
                    if (media.thumbnail.isNotBlank()) {
                        AsyncImage(
                            model = media.thumbnail,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text(
                    media.title,
                    style = KType.section.copy(fontSize = 18.sp, lineHeight = 24.sp),
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exo
                        artworkDisplayMode = PlayerView.ARTWORK_DISPLAY_MODE_OFF
                        controllerShowTimeoutMs = 0
                        controllerHideOnTouch = false
                        setShowNextButton(false)
                        setShowPreviousButton(false)
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        showController()
                    }
                },
            )
        } else {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exo
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            setShowNextButton(false)
                            setShowPreviousButton(false)
                        }
                    },
                )
            }
            Text(
                media.title,
                style = KType.body,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp),
            )
        }

        Row(
            Modifier
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlineButton("Paylaş", onClick = { share() }, modifier = Modifier.weight(1f), icon = KIcons.Share)
            Spacer(Modifier.width(0.dp))
            OutlineButton("Birlikte aç", onClick = { openWith() }, modifier = Modifier.weight(1f), icon = KIcons.Next)
        }
    }
}
