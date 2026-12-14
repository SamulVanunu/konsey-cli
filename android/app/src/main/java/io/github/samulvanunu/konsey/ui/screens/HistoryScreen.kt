package io.github.samulvanunu.konsey.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.samulvanunu.konsey.core.HistoryEntry
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.MediaRow
import io.github.samulvanunu.konsey.ui.components.MonoLabel
import io.github.samulvanunu.konsey.ui.components.Pill
import io.github.samulvanunu.konsey.ui.components.SquareIconButton
import io.github.samulvanunu.konsey.ui.theme.K
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(vm: MainViewModel) {
    val c = K.c
    val history by Storage.history.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("all") }
    var confirmClear by remember { mutableStateOf(false) }

    val visible = history.filter { it.inHistory }
    val filtered = visible.filter { h ->
        (filter == "all" || h.kind == filter) &&
            (query.isBlank() || h.title.contains(query, true) || h.platform.contains(query, true) || h.url.contains(query, true))
    }
    val groups = filtered.groupBy { dayLabel(it.timestamp) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 20.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("GEÇMİŞ", style = KType.title, modifier = Modifier.weight(1f))
            if (visible.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) { Text("Temizle", style = KType.body.copy(color = c.error)) }
            }
        }

        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.field)
                    .border(1.dp, c.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(KIcons.Search, null, tint = c.muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Başlık veya kanal ara", style = KType.body.copy(color = c.muted))
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = KType.body,
                        cursorBrush = SolidColor(c.accentText),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("all" to "Tümü", "video" to "Video", "audio" to "Ses", "clip" to "Kesit").forEach { (id, label) ->
                    Pill(label, filter == id, onClick = { filter = id })
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(if (visible.isEmpty()) "Henüz operasyon yok." else "Eşleşen kayıt yok.", style = KType.mono)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                groups.forEach { (day, entries) ->
                    item(key = "h_$day") { MonoLabel(day, modifier = Modifier.padding(top = 6.dp)) }
                    items(entries, key = { it.id }) { h ->
                        HistoryRow(h, onPlay = { vm.playEntry(h) }) { vm.redownload(h.url) }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = c.surface,
            title = { Text("Geçmiş temizlensin mi?", style = KType.section) },
            text = { Text("Sadece geçmiş listesi temizlenir. İndirilen videolar ve müzikler telefonda ve Kitaplık'ta kalır.", style = KType.body.copy(color = c.text)) },
            confirmButton = {
                TextButton(onClick = { Storage.clearHistory(); confirmClear = false }) {
                    Text("Temizle", style = KType.body.copy(color = c.error))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Vazgeç", style = KType.body.copy(color = c.text)) }
            },
        )
    }
}

@Composable
private fun HistoryRow(h: HistoryEntry, onPlay: () -> Unit, onRedownload: () -> Unit) {
    val c = K.c
    MediaRow(
        title = h.title,
        meta = if (h.ok) "${h.platform} · ${h.detail}" else "[HATA] ${h.error ?: ""}",
        metaColor = if (h.ok) c.muted else c.error,
        thumbnail = h.thumbnail.ifBlank { null },
        fallbackIcon = if (h.kind == "audio") KIcons.Music else KIcons.Video,
        onClick = if (h.ok && h.files.isNotEmpty()) onPlay else null,
        trailing = {
            SquareIconButton(
                KIcons.Retry, "Yeniden indir", onClick = onRedownload,
                background = androidx.compose.ui.graphics.Color.Transparent, borderColor = null,
            )
        },
    )
}

private fun dayLabel(ts: Long): String {
    val cal = Calendar.getInstance()
    val today = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    cal.timeInMillis = ts
    val day = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    return when (today - day) {
        0 -> "BUGÜN"
        1 -> "DÜN"
        else -> SimpleDateFormat("d MMMM yyyy", Locale("tr")).format(Date(ts)).uppercase(Locale("tr"))
    }
}
