package io.github.samulvanunu.konsey.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.samulvanunu.konsey.core.LiveItem
import io.github.samulvanunu.konsey.core.LiveWatch
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.core.YtDlp
import androidx.compose.ui.text.AnnotatedString
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.ProbeState
import io.github.samulvanunu.konsey.ui.QuickMode
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.MediaRow
import io.github.samulvanunu.konsey.ui.components.MonoLabel
import io.github.samulvanunu.konsey.ui.components.OutlineButton
import io.github.samulvanunu.konsey.ui.components.PrimaryButton
import io.github.samulvanunu.konsey.ui.components.SquareIconButton
import io.github.samulvanunu.konsey.ui.theme.K
import io.github.samulvanunu.konsey.ui.theme.KonseyFonts

@Composable
fun HomeScreen(vm: MainViewModel, onLogin: (String) -> Unit, onLive: () -> Unit = {}) {
    val c = K.c
    val context = androidx.compose.ui.platform.LocalContext.current
    val url by vm.urlInput.collectAsStateWithLifecycle()
    val clip by vm.clipboardUrl.collectAsStateWithLifecycle()
    val mode by vm.mode.collectAsStateWithLifecycle()
    val probe by vm.probe.collectAsStateWithLifecycle()
    val history by Storage.history.collectAsStateWithLifecycle()
    val liveItems by vm.liveItems.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refreshLive() }
    val clipboard = LocalClipboardManager.current
    // Motor durumu (ilk açılış / güncelleme) ekranda canlı görünsün diye bekleme sırasında saniyede bir yenile
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(probe) {
        tick = 0
        while (probe is ProbeState.Loading) {
            delay(1000)
            tick++
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Başlık
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("KONSEY", style = TextStyle(fontFamily = KonseyFonts.display, fontWeight = FontWeight.Bold, fontSize = 26.sp, letterSpacing = 6.sp, color = c.bright))
                Row {
                    Text("VADİ DOWNLOAD ", style = KType.mono.copy(fontSize = 10.sp, letterSpacing = 1.5.sp))
                    Text("//", style = KType.mono.copy(fontSize = 10.sp, color = c.accentText))
                    Text(" MOBİL", style = KType.mono.copy(fontSize = 10.sp, letterSpacing = 1.5.sp))
                }
            }
        }
        Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(2.dp)) {
            Box(Modifier.width(48.dp).fillMaxSize().background(c.accent))
            Box(Modifier.weight(1f).fillMaxSize().background(c.surface2))
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            UpdateCard(vm)

            // Bağlantı çekiliyor / hata / pano kartı
            when (val p = probe) {
                is ProbeState.Loading -> StatusCard(
                    border = c.border,
                    label = when {
                        !YtDlp.ready -> "MOTOR HAZIRLANIYOR (İLK AÇILIŞ)… $tick sn"
                        YtDlp.updating -> "MOTOR GÜNCELLENİYOR… $tick sn"
                        tick >= 20 && ("youtu" in p.url) -> "YOUTUBE DOĞRULAMASI ÇÖZÜLÜYOR… $tick sn\nİlk seferde 1–2 dk sürebilir, sonrakiler hızlı."
                        else -> "BAĞLANILIYOR… $tick sn"
                    },
                    labelColor = c.warn,
                    url = p.url,
                    loading = true,
                ) { OutlineButton("Vazgeç", onClick = vm::cancelProbe, modifier = Modifier.fillMaxWidth()) }
                is ProbeState.Error -> StatusCard(
                    border = c.accent,
                    label = "[HATA] ${p.message}",
                    labelColor = c.error,
                    url = p.url,
                    labelLines = 6,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (p.loginSite != null) {
                                val label = Storage.loginSites.firstOrNull { it.id == p.loginSite }?.label ?: "Hesap"
                                PrimaryButton("$label GİRİŞİ", onClick = { onLogin(p.loginSite) }, modifier = Modifier.weight(1f), height = 46.dp)
                                OutlineButton("Tekrar", onClick = { vm.startProbe(p.url) }, modifier = Modifier.width(88.dp))
                            } else {
                                PrimaryButton("TEKRAR DENE", onClick = { vm.startProbe(p.url) }, modifier = Modifier.weight(1f), height = 46.dp)
                                OutlineButton("Kapat", onClick = vm::cancelProbe, modifier = Modifier.width(88.dp))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            Text(
                                "Hata kaydını kopyala",
                                style = KType.mono.copy(color = c.muted),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) {
                                        clipboard.setText(AnnotatedString("KONSEY Mobil hata\nURL: ${p.url}\n${p.raw}"))
                                        vm.toast("Hata kaydı kopyalandı.")
                                    }
                                    .padding(vertical = 6.dp),
                            )
                            Text(
                                "Kaydı paylaş",
                                style = KType.mono.copy(color = c.accentText),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) {
                                        if (!io.github.samulvanunu.konsey.core.KLog.share(context, "main")) vm.toast("Kayıt paylaşılamadı.")
                                    }
                                    .padding(vertical = 6.dp),
                            )
                        }
                    }
                }
                else -> if (clip != null) StatusCard(
                    border = c.accent,
                    label = "[OK] PANODA BAĞLANTI BULUNDU",
                    labelColor = c.success,
                    url = clip!!.removePrefix("https://").removePrefix("www."),
                    icon = KIcons.Clipboard,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("OPERASYONU BAŞLAT", onClick = { vm.startProbe(clip!!) }, modifier = Modifier.weight(1f), height = 46.dp)
                        OutlineButton("Yoksay", onClick = vm::dismissClipboard, modifier = Modifier.width(88.dp))
                    }
                }
            }

            // Bağlantı alanı
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MonoLabel("BAĞLANTI", modifier = Modifier.weight(1f))
                    Text(
                        "Toplu indir →",
                        style = KType.mono.copy(color = c.accentText),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(role = Role.Button) { vm.openBulk() }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.field)
                            .border(1.dp, c.border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (url.isEmpty()) Text("YouTube, Instagram, TikTok, X…", style = KType.body.copy(color = c.muted))
                        BasicTextField(
                            value = url,
                            onValueChange = vm::setUrl,
                            singleLine = true,
                            textStyle = KType.body,
                            cursorBrush = SolidColor(c.accentText),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { vm.startProbe() }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    SquareIconButton(
                        icon = if (url.isBlank()) KIcons.Link else KIcons.Next,
                        contentDescription = if (url.isBlank()) "Panodan yapıştır" else "Başlat",
                        size = 48.dp,
                        background = if (url.isBlank()) c.surface else c.accent,
                        tint = if (url.isBlank()) c.text else c.onAccent,
                        borderColor = if (url.isBlank()) c.border else null,
                        onClick = {
                            if (url.isBlank()) {
                                val t = clipboard.getText()?.text
                                if (!t.isNullOrBlank()) vm.setUrl(t.trim()) else vm.toast("Pano boş.")
                            } else vm.startProbe()
                        },
                    )
                }
            }

            // Hızlı mod
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeTile("Video", KIcons.Video, mode == QuickMode.VIDEO, Modifier.weight(1f)) { vm.setMode(QuickMode.VIDEO) }
                ModeTile("Ses", KIcons.Music, mode == QuickMode.AUDIO, Modifier.weight(1f)) { vm.setMode(QuickMode.AUDIO) }
                ModeTile("Kesit", KIcons.Scissors, mode == QuickMode.CLIP, Modifier.weight(1f)) { vm.setMode(QuickMode.CLIP) }
                ModeTile("Kapak", KIcons.Image, mode == QuickMode.THUMB, Modifier.weight(1f)) { vm.setMode(QuickMode.THUMB) }
            }

            // Canlı listem
            if (liveItems.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("CANLI LİSTEM", style = KType.section.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
                        Text(
                            "Canlı ekranı →",
                            style = KType.mono.copy(color = c.accentText),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(role = Role.Button, onClick = onLive)
                                .padding(4.dp),
                        )
                        if (liveItems.any { it.isEnded }) {
                            Text(
                                "Bitenleri temizle",
                                style = KType.mono.copy(color = c.accentText),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(role = Role.Button) { LiveWatch.clearEnded() }
                                    .padding(4.dp),
                            )
                        }
                    }
                    liveItems.forEach { item -> LiveRow(item, vm) }
                }
            }

            // Son operasyonlar
            val recent = history.filter { it.inHistory }
            if (recent.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SON OPERASYONLAR", style = KType.section.copy(fontSize = 15.sp))
                    recent.take(3).forEach { h ->
                        MediaRow(
                            title = h.title,
                            meta = "${h.platform} · ${h.detail}",
                            thumbnail = h.thumbnail.ifBlank { null },
                            fallbackIcon = if (h.kind == "audio") KIcons.Music else KIcons.Video,
                            onClick = if (h.ok && h.files.isNotEmpty()) ({ vm.playEntry(h) }) else null,
                            trailing = {
                                Text(if (h.ok) "[OK]" else "[HATA]", style = KType.mono.copy(color = if (h.ok) c.success else c.error))
                            },
                        )
                    }
                }
            }

            Row {
                Text(
                    "İpucu: Herhangi bir uygulamada Paylaş → KONSEY seç, operasyon doğrudan başlasın.",
                    style = KType.mono.copy(lineHeight = 16.sp),
                )
            }
        }
    }
}

@Composable
private fun StatusCard(
    border: Color,
    label: String,
    labelColor: Color,
    url: String,
    icon: ImageVector? = null,
    loading: Boolean = false,
    labelLines: Int = 3,
    actions: @Composable () -> Unit,
) {
    val c = K.c
    io.github.samulvanunu.konsey.ui.components.Card(border = BorderStroke(1.dp, border), padding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(14.dp), color = labelColor, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                } else if (icon != null) {
                    Icon(icon, null, tint = labelColor, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(label, style = KType.mono.copy(color = labelColor, letterSpacing = 0.5.sp), maxLines = labelLines, overflow = TextOverflow.Ellipsis)
            }
            Text(url, style = KType.mono.copy(fontSize = 13.sp, color = c.bright, lineHeight = 18.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            actions()
        }
    }
}

@Composable
private fun ModeTile(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = K.c
    Column(
        modifier
            .height(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) c.accentSoft else c.surface)
            .border(1.dp, if (selected) c.accent else c.surface2, RoundedCornerShape(12.dp))
            .clickable(role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = if (selected) c.bright else c.text, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, style = KType.body.copy(fontSize = 12.sp, color = if (selected) c.bright else c.text))
    }
}

@Composable
fun LiveRow(item: LiveItem, vm: MainViewModel) {
    val c = K.c
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface)
            .then(if (item.isOn) Modifier.border(1.dp, c.accent, RoundedCornerShape(12.dp)) else Modifier)
            .clickable { if (item.isOn) vm.watchFromList(item) else vm.downloadFromList(item) }
            .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        io.github.samulvanunu.konsey.ui.components.Thumb(item.thumbnail, 64.dp, 40.dp, fallbackIcon = KIcons.Video)
        Column(Modifier.weight(1f)) {
            Text(item.title, style = KType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    item.isOn -> "● CANLI"
                    item.isUpcoming -> "◷ YAKINDA"
                    else -> "BİTTİ · indirilebilir"
                } + if (item.channel.isNotBlank()) " · ${item.channel}" else "",
                style = KType.mono.copy(color = if (item.isOn) c.error else if (item.isUpcoming) c.warn else c.muted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        if (!item.isUpcoming) {
            SquareIconButton(
                KIcons.Download, if (item.isOn) "Kaydet" else "İndir",
                onClick = { vm.downloadFromList(item) },
                background = Color.Transparent, borderColor = null,
            )
        }
        SquareIconButton(
            KIcons.Close, "Listeden çıkar",
            onClick = { vm.removeLive(item) },
            background = Color.Transparent, borderColor = null, tint = c.muted,
        )
    }
}
