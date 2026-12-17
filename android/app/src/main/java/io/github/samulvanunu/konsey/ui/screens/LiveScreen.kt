package io.github.samulvanunu.konsey.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.github.samulvanunu.konsey.core.HistoryEntry
import io.github.samulvanunu.konsey.core.LiveWatch
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.MonoLabel
import io.github.samulvanunu.konsey.ui.components.TopBar
import io.github.samulvanunu.konsey.ui.theme.K
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Canlı yayınlar: izleme listesi + kanal kanal kaydedilen yayınlar */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiveScreen(vm: MainViewModel, onBack: () -> Unit) {
    val c = K.c
    val items by LiveWatch.items.collectAsStateWithLifecycle()
    val history by Storage.history.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<Long?>(null) }
    var addToList by remember { mutableStateOf<HistoryEntry?>(null) }
    var confirmDelete by remember { mutableStateOf<HistoryEntry?>(null) }

    LaunchedEffect(Unit) {
        vm.refreshLive()
        vm.scanLibrary()
    }

    val recordings = history
        .filter { it.ok && it.live && it.uris.isNotEmpty() }
        .distinctBy { it.files.firstOrNull() }
        .sortedByDescending { it.timestamp }
    val groups = recordings.groupBy { it.channel.ifBlank { "Diğer" } }.toList().sortedByDescending { (_, l) -> l.first().timestamp }
    val date = remember { SimpleDateFormat("d MMM yyyy HH:mm", Locale("tr")) }

    Column(Modifier.fillMaxSize()) {
        TopBar("CANLI", onBack = onBack)
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("İZLEME LİSTESİ", style = KType.section.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
                    if (items.any { it.isEnded }) {
                        Text(
                            "Bitenleri temizle",
                            style = KType.mono.copy(color = c.accentText),
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button) { LiveWatch.clearEnded() }.padding(4.dp),
                        )
                    }
                }
            }
            if (items.isEmpty()) {
                item {
                    Text(
                        "Liste boş. Bir YouTube canlı yayın bağlantısı açıp \"Listeye ekle\"ye bas; yayın başlayınca ve bitince bildirim gelir.",
                        style = KType.bodyMuted.copy(lineHeight = 17.sp),
                    )
                }
            }
            items(items, key = { "w" + it.id }) { LiveRow(it, vm) }

            item {
                Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("KAYITLAR", style = KType.section.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
                    Text("${recordings.size} kayıt", style = KType.mono)
                }
            }
            if (recordings.isEmpty()) {
                item {
                    Text(
                        "Henüz kaydedilmiş canlı yayın yok. Kayıtlar Download/KONSEY/Canlı/<Kanal adı> klasörüne kaydedilir.",
                        style = KType.bodyMuted.copy(lineHeight = 17.sp),
                    )
                }
            }
            groups.forEach { (channel, list) ->
                item(key = "g$channel") {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(KIcons.Folder, null, tint = c.accentText, modifier = Modifier.size(16.dp))
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(channel, style = KType.body.copy(fontWeight = FontWeight.SemiBold, color = c.bright), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MonoLabel("Canlı/${Storage.safeFolder(channel)} · ${list.size}")
                        }
                        Row(
                            Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { vm.playAll(list) }.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(KIcons.Play, null, tint = c.accentText, modifier = Modifier.size(14.dp))
                            Text("Hepsini çal", style = KType.mono.copy(color = c.accentText), modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
                items(list, key = { "r" + it.id }) { e ->
                    Box {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.surface)
                                .combinedClickable(onClick = { vm.playAll(list, start = e) }, onLongClick = { menuFor = e.id })
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(Modifier.size(72.dp, 44.dp).clip(RoundedCornerShape(8.dp)).background(c.surface2), contentAlignment = Alignment.Center) {
                                Icon(KIcons.Video, null, tint = c.muted, modifier = Modifier.size(18.dp))
                                if (e.thumbnail.isNotBlank()) AsyncImage(e.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                            Column(Modifier.weight(1f)) {
                                Text(e.title, style = KType.body.copy(fontSize = 13.sp, color = c.bright), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(date.format(Date(e.timestamp)), style = KType.mono.copy(fontSize = 10.sp), maxLines = 1)
                            }
                            Box(
                                Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { menuFor = e.id },
                                contentAlignment = Alignment.Center,
                            ) { Icon(KIcons.More, "Menü", tint = c.text, modifier = Modifier.size(18.dp)) }
                        }
                        DropdownMenu(expanded = menuFor == e.id, onDismissRequest = { menuFor = null }, containerColor = c.surface) {
                            DropdownMenuItem(text = { Text("Oynat", style = KType.body) }, onClick = { menuFor = null; vm.playEntry(e) })
                            DropdownMenuItem(text = { Text("Sıraya ekle", style = KType.body) }, onClick = { menuFor = null; vm.enqueue(e) })
                            DropdownMenuItem(text = { Text("Listeye ekle", style = KType.body) }, onClick = { menuFor = null; addToList = e })
                            DropdownMenuItem(text = { Text("Telefondan sil", style = KType.body.copy(color = c.error)) }, onClick = { menuFor = null; confirmDelete = e })
                        }
                    }
                }
            }
        }
    }

    addToList?.let { e -> AddToPlaylistDialog(vm, e, onDismiss = { addToList = null }) }
    confirmDelete?.let { del ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = c.surface,
            title = { Text("Silinsin mi?", style = KType.section) },
            text = { Text("\"${del.title}\" kaydı telefondan kalıcı olarak silinecek.", style = KType.body.copy(color = c.text)) },
            confirmButton = {
                TextButton(onClick = { vm.deleteEntry(del); confirmDelete = null }) { Text("Sil", style = KType.body.copy(color = c.error)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Vazgeç", style = KType.body.copy(color = c.text)) } },
        )
    }
}
