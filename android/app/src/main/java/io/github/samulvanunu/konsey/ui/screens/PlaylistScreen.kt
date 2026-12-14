package io.github.samulvanunu.konsey.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.samulvanunu.konsey.core.Format
import io.github.samulvanunu.konsey.core.QualityChoice
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.Card
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.OutlineButton
import io.github.samulvanunu.konsey.ui.components.PrimaryButton
import io.github.samulvanunu.konsey.ui.components.TopBar
import io.github.samulvanunu.konsey.ui.theme.K
import java.util.Locale

private val playlistQualities = listOf(
    QualityChoice.Video(null),
    QualityChoice.Video(1080),
    QualityChoice.Video(720),
    QualityChoice.Video(480),
    QualityChoice.Audio("mp3"),
    QualityChoice.Audio("m4a"),
)

@Composable
fun PlaylistScreen(vm: MainViewModel, onBack: () -> Unit) {
    val c = K.c
    val pl by vm.playlist.collectAsStateWithLifecycle()
    val selected by vm.selectedItems.collectAsStateWithLifecycle()
    val quality by vm.quality.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    val p = pl
    if (p == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val allSelected = selected.size == p.entries.size

    Column(Modifier.fillMaxSize()) {
        TopBar("PLAYLIST SEÇ", onBack = onBack)

        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(padding = 12.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(c.chipBg),
                        contentAlignment = Alignment.Center,
                    ) { Icon(KIcons.Playlist, null, tint = c.error, modifier = Modifier.size(22.dp)) }
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = KType.body.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(p.uploader, "${p.entries.size} video").filter { it.isNotBlank() }.joinToString(" · "),
                            style = KType.mono, modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f)) {
                    Text("${selected.size}", style = KType.mono.copy(fontSize = 12.sp, color = c.accentText))
                    Text(" / ${p.entries.size} seçili", style = KType.mono.copy(fontSize = 12.sp, color = c.bright))
                }
                TextButton(onClick = { vm.selectAll(!allSelected) }) {
                    Text(if (allSelected) "Seçimi kaldır" else "Tümünü seç", style = KType.body.copy(color = c.accentText))
                }
            }
        }

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(p.entries, key = { it.index }) { e ->
                val on = e.index in selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) c.accentSoft else c.surface)
                        .border(1.dp, if (on) c.accent else Color(0xFF23262D), RoundedCornerShape(12.dp))
                        .toggleable(on, role = Role.Checkbox) { vm.toggleItem(e.index) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (on) c.accent else Color.Transparent)
                            .then(if (on) Modifier else Modifier.border(1.5.dp, c.faint, RoundedCornerShape(6.dp))),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Icon(KIcons.Check, null, tint = c.onAccent, modifier = Modifier.size(14.dp)) }
                    Text(String.format(Locale.US, "%02d", e.index), style = KType.mono, modifier = Modifier.width(22.dp))
                    Text(e.title, style = KType.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (e.duration != null) Text(Format.formatDuration(e.duration), style = KType.mono)
                }
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        Row(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box {
                OutlineButton(
                    text = when (val q = quality) {
                        is QualityChoice.Video -> (q.height?.let { "${it}p" } ?: "En yüksek") + " · MP4"
                        is QualityChoice.Audio -> q.format.uppercase()
                        QualityChoice.ThumbnailOnly -> "Kapak"
                    },
                    subText = "Değiştir",
                    onClick = { menu = true },
                    modifier = Modifier.width(124.dp),
                    height = 52.dp,
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.surface) {
                    playlistQualities.forEach { q ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    when (q) {
                                        is QualityChoice.Video -> q.height?.let { "${it}p · MP4" } ?: "En yüksek · MP4"
                                        is QualityChoice.Audio -> "Sadece ses · ${q.format.uppercase()}"
                                        QualityChoice.ThumbnailOnly -> "Kapak"
                                    },
                                    style = KType.body.copy(color = if (q == quality) c.accentText else c.bright),
                                )
                            },
                            onClick = { vm.setQuality(q); menu = false },
                        )
                    }
                }
            }
            PrimaryButton(
                "${selected.size} VİDEOYU İNDİR",
                onClick = vm::startPlaylistDownload,
                modifier = Modifier.weight(1f),
                enabled = selected.isNotEmpty(),
                height = 52.dp,
            )
        }
    }
}
