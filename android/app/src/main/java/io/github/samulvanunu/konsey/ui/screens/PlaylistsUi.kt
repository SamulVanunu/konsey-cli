package io.github.samulvanunu.konsey.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.github.samulvanunu.konsey.core.HistoryEntry
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.core.UserPlaylist
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.OutlineButton
import io.github.samulvanunu.konsey.ui.components.PrimaryButton
import io.github.samulvanunu.konsey.ui.theme.K

/** Kitaplıktaki listenin kartı (ızgarada tam genişlik) */
@Composable
fun PlaylistCard(p: UserPlaylist, entries: List<HistoryEntry>, onOpen: () -> Unit) {
    val c = K.c
    val cover = entries.firstOrNull { it.thumbnail.isNotBlank() }?.thumbnail
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.surface)
            .border(1.dp, c.border, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(c.surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(KIcons.Queue, null, tint = c.muted, modifier = Modifier.size(22.dp))
            if (cover != null) AsyncImage(cover, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)) {
            Text(p.name, style = KType.body.copy(fontWeight = FontWeight.SemiBold, color = c.bright), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${entries.size} öğe", style = KType.mono.copy(fontSize = 11.sp))
        }
        Icon(KIcons.ChevronRight, null, tint = c.muted, modifier = Modifier.size(18.dp))
    }
}

/** Liste ayrıntısı: çal, karışık, sırala, çıkar, yeniden adlandır, sil */
@Composable
fun PlaylistDetail(vm: MainViewModel, playlistId: Long, onBack: () -> Unit) {
    val c = K.c
    val playlists by Storage.playlists.collectAsStateWithLifecycle()
    val history by Storage.history.collectAsStateWithLifecycle()
    val p = playlists.firstOrNull { it.id == playlistId }
    if (p == null) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onBack() }
        return
    }
    val byId = history.associateBy { it.id }
    val entries = p.entryIds.mapNotNull { byId[it] }
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) { Icon(KIcons.Back, "Geri", tint = c.bright, modifier = Modifier.size(20.dp)) }
                Column(Modifier.weight(1f).padding(start = 6.dp)) {
                    Text(p.name, style = KType.title.copy(fontSize = 20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("ÇALMA LİSTESİ · ${entries.size} öğe", style = KType.mono.copy(fontSize = 10.sp))
                }
                Box {
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { menu = true },
                        contentAlignment = Alignment.Center,
                    ) { Icon(KIcons.More, "Menü", tint = c.bright, modifier = Modifier.size(20.dp)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.surface) {
                        DropdownMenuItem(text = { Text("Yeniden adlandır", style = KType.body) }, onClick = { menu = false; rename = true })
                        DropdownMenuItem(text = { Text("Listeyi sil", style = KType.body.copy(color = c.error)) }, onClick = { menu = false; confirmDelete = true })
                    }
                }
            }
        }
        if (entries.isNotEmpty()) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    PrimaryButton("ÇAL", onClick = { vm.playAll(entries) }, modifier = Modifier.weight(1f), icon = KIcons.Play, height = 46.dp)
                    OutlineButton("Karışık", onClick = { vm.playAll(entries, shuffle = true) }, modifier = Modifier.weight(1f), icon = KIcons.Shuffle)
                }
            }
        } else {
            item {
                Text(
                    "Liste boş.\nKitaplıkta bir öğeye basılı tut → \"Listeye ekle\".",
                    style = KType.mono.copy(lineHeight = 18.sp),
                    modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                )
            }
        }
        itemsIndexed(entries, key = { _, e -> e.id }) { i, e ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface)
                    .clickable { vm.playAll(entries, start = e) }
                    .padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("${i + 1}".padStart(2, '0'), style = KType.mono.copy(fontSize = 11.sp, color = c.muted))
                Box(Modifier.size(48.dp, 34.dp).clip(RoundedCornerShape(6.dp)).background(c.surface2)) {
                    if (e.thumbnail.isNotBlank()) AsyncImage(e.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Column(Modifier.weight(1f)) {
                    Text(e.title, style = KType.body.copy(fontSize = 13.sp, color = c.bright), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(e.platform, style = KType.mono.copy(fontSize = 10.sp), maxLines = 1)
                }
                SmallIcon(KIcons.ChevronUp, "Yukarı", enabled = i > 0) { Storage.moveInPlaylist(p.id, e.id, -1) }
                SmallIcon(KIcons.ChevronDown, "Aşağı", enabled = i < entries.lastIndex) { Storage.moveInPlaylist(p.id, e.id, 1) }
                SmallIcon(KIcons.Close, "Listeden çıkar") { Storage.removeFromPlaylist(p.id, e.id) }
            }
        }
    }

    if (rename) {
        NameDialog("Yeniden adlandır", p.name, onDismiss = { rename = false }) {
            Storage.renamePlaylist(p.id, it)
            rename = false
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = c.surface,
            title = { Text("Liste silinsin mi?", style = KType.section) },
            text = { Text("\"${p.name}\" listesi silinir. Dosyalar telefonda kalır.", style = KType.body.copy(color = c.text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    Storage.deletePlaylist(p.id)
                    onBack()
                }) { Text("Sil", style = KType.body.copy(color = c.error)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç", style = KType.body.copy(color = c.text)) } },
        )
    }
}

@Composable
private fun SmallIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = K.c
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = if (enabled) c.text else c.border, modifier = Modifier.size(17.dp)) }
}

/** "Listeye ekle": var olan listeye ekle ya da yeni liste oluştur */
@Composable
fun AddToPlaylistDialog(vm: MainViewModel, entry: HistoryEntry, onDismiss: () -> Unit) {
    val c = K.c
    val playlists by Storage.playlists.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(playlists.isEmpty()) }
    if (creating) {
        NameDialog("Yeni liste", "", onDismiss = onDismiss) { name ->
            val p = Storage.createPlaylist(name, entry.id)
            vm.toast("\"${p.name}\" listesi oluşturuldu.")
            onDismiss()
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Listeye ekle", style = KType.section) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                playlists.forEach { p ->
                    val has = entry.id in p.entryIds
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !has) {
                                Storage.addToPlaylist(p.id, entry.id)
                                vm.toast("\"${p.name}\" listesine eklendi.")
                                onDismiss()
                            }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(KIcons.Queue, null, tint = c.muted, modifier = Modifier.size(18.dp))
                        Text(p.name, style = KType.body.copy(color = if (has) c.muted else c.bright), modifier = Modifier.weight(1f).padding(start = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (has) "ekli" else "${p.entryIds.size}", style = KType.mono.copy(fontSize = 10.sp))
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { creating = true }
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(KIcons.Plus, null, tint = c.accentText, modifier = Modifier.size(18.dp))
                    Text("Yeni liste oluştur", style = KType.body.copy(color = c.accentText), modifier = Modifier.padding(start = 10.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat", style = KType.body.copy(color = c.text)) } },
    )
}

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val c = K.c
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(title, style = KType.section) },
        text = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.field)
                    .border(1.dp, c.border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 14.dp),
            ) {
                if (name.isEmpty()) Text("Liste adı", style = KType.body.copy(color = c.muted))
                BasicTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    singleLine = true,
                    textStyle = KType.body.copy(color = c.bright),
                    cursorBrush = SolidColor(c.accentText),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) {
                Text("Kaydet", style = KType.body.copy(color = if (name.isNotBlank()) c.accentText else c.muted))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç", style = KType.body.copy(color = c.text)) } },
    )
}
