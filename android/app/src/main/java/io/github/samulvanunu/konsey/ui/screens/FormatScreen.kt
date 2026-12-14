package io.github.samulvanunu.konsey.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.samulvanunu.konsey.core.Format
import io.github.samulvanunu.konsey.core.QualityChoice
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.MonoLabel
import io.github.samulvanunu.konsey.ui.components.OutlineButton
import io.github.samulvanunu.konsey.ui.components.Pill
import io.github.samulvanunu.konsey.ui.components.PrimaryButton
import io.github.samulvanunu.konsey.ui.components.RadioRow
import io.github.samulvanunu.konsey.ui.components.Thumb
import io.github.samulvanunu.konsey.ui.components.TopBar
import io.github.samulvanunu.konsey.ui.theme.K
import io.github.samulvanunu.konsey.ui.theme.KonseyFonts

@Composable
fun FormatScreen(vm: MainViewModel, onBack: () -> Unit, onNext: () -> Unit) {
    val c = K.c
    val info by vm.video.collectAsStateWithLifecycle()
    val quality by vm.quality.collectAsStateWithLifecycle()
    val v = info
    if (v == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("FORMAT SEÇ", onBack = onBack) { Text("1 / 2", style = KType.mono) }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Video kartı
            io.github.samulvanunu.konsey.ui.components.Card(padding = 12.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box {
                        Thumb(v.thumbnail, 112.dp, 64.dp, fallbackIcon = KIcons.Play)
                        Text(
                            Format.formatDuration(v.duration),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(c.bg)
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                            style = KType.mono.copy(fontSize = 10.sp, color = c.bright),
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(v.title, style = KType.body.copy(fontWeight = FontWeight.SemiBold, lineHeight = 18.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(listOf(v.uploader, v.platform).filter { it.isNotBlank() }.joinToString(" · "), style = KType.mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (v.isLive) {
                            Text(
                                if (v.liveStatus == "is_upcoming") "◷ YAKINDA CANLI" else "● CANLI YAYIN",
                                style = KType.mono.copy(color = c.error, fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                }
            }

            // Video kaliteleri
            MonoLabel("VİDEO")
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RadioRow(selected = quality == QualityChoice.Video(null), onClick = { vm.setQuality(QualityChoice.Video(null)) }) {
                    Text("En yüksek kalite", style = KType.body, modifier = Modifier.weight(1f))
                    Text(
                        v.resolutions.firstOrNull()?.let { "${it.height}p" } ?: "OTOMATİK",
                        style = KType.mono.copy(color = c.text),
                    )
                }
                v.resolutions.take(6).forEach { r ->
                    val q = QualityChoice.Video(r.height)
                    RadioRow(selected = quality == q, onClick = { vm.setQuality(q) }) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Text("${r.height}p" + if (r.fps > 30) " ${r.fps.toInt()}fps" else "", style = KType.body)
                            Spacer(Modifier.width(6.dp))
                            Text(Format.resolutionBadge(r.height), style = KType.mono.copy(color = c.accentText))
                        }
                        Text(
                            listOf(Format.formatBytes(r.estBytes), "MP4").filter { it.isNotBlank() }.joinToString(" · "),
                            style = KType.mono,
                        )
                    }
                }
            }

            // Ses
            if (v.isLive) {
                MonoLabel("KAYIT SÜRESİ")
                val limit by vm.extras.collectAsStateWithLifecycle()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Sınırsız", 15 to "15 dk", 30 to "30 dk", 60 to "1 saat").forEach { (m, label) ->
                        Pill(label, limit.liveLimitMin == m, onClick = { vm.updateExtras { it.copy(liveLimitMin = m) } })
                    }
                }
                io.github.samulvanunu.konsey.ui.components.Card(padding = 14.dp) {
                    Text(
                        if (v.liveStatus == "is_upcoming")
                            "Yayın henüz başlamadı. KONSEY bekler ve yayın başlayınca kaydı kendiliğinden başlatır."
                        else
                            "İzle: yayını indirmeden oynatıcıda aç. Listeye ekle: yayın bitince (ya da başlayınca) bildirim al. Kaydet: şu andan itibaren telefona kaydet; İndirmeler'den istediğin an \"Durdur ve kaydet\" diyebilirsin.",
                        style = KType.bodyMuted.copy(lineHeight = 18.sp),
                    )
                }
            } else {
            MonoLabel("SADECE SES")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("mp3" to "320k", "m4a" to "AAC", "opus" to "Verimli", "wav" to "Kayıpsız").forEach { (fmt, hint) ->
                    val q = QualityChoice.Audio(fmt)
                    val sel = quality == q
                    Column(
                        Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) c.accentSoft else c.surface)
                            .border(1.dp, if (sel) c.accent else c.surface2, RoundedCornerShape(12.dp))
                            .selectable(sel, role = Role.RadioButton) { vm.setQuality(q) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(fmt.uppercase(), style = TextStyle(fontFamily = KonseyFonts.display, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = c.bright))
                        Text(hint, style = KType.bodyMuted.copy(fontSize = 10.sp))
                    }
                }
            }

            // Sadece kapak
            val thumbSel = quality == QualityChoice.ThumbnailOnly
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (thumbSel) c.accentSoft else Color.Transparent)
                    .border(1.dp, if (thumbSel) c.accent else c.border, RoundedCornerShape(12.dp))
                    .selectable(thumbSel, role = Role.RadioButton) { vm.setQuality(QualityChoice.ThumbnailOnly) }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(KIcons.Image, null, tint = c.text, modifier = Modifier.size(18.dp))
                Text("Sadece kapak görseli (PNG)", style = KType.body.copy(color = c.text))
            }
            }
        }

        // Alt çubuk
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        Row(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (v.isLive) {
                val saved by vm.liveItems.collectAsStateWithLifecycle()
                val inList = saved.any { it.id == v.id.ifBlank { v.webpageUrl } }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (v.liveStatus != "is_upcoming") {
                            OutlineButton("İzle", onClick = { vm.watchLive() }, modifier = Modifier.weight(1f), icon = KIcons.Play, height = 48.dp)
                        }
                        OutlineButton(
                            if (inList) "Listede ✓" else "Listeye ekle",
                            onClick = { vm.saveLive() },
                            modifier = Modifier.weight(1f),
                            icon = if (inList) null else KIcons.Plus,
                            height = 48.dp,
                        )
                    }
                    PrimaryButton(
                        if (v.liveStatus == "is_upcoming") "BEKLE VE KAYDET" else "● KAYDI BAŞLAT",
                        onClick = { vm.startLiveRecording() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                OutlineButton("Hemen indir", onClick = { vm.startDownload(skipExtras = true) }, modifier = Modifier.width(112.dp), height = 50.dp)
                PrimaryButton("EKSTRALAR", onClick = onNext, modifier = Modifier.weight(1f), trailingIcon = KIcons.Next)
            }
        }
    }
}
