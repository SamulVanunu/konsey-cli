package io.github.samulvanunu.konsey.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import android.net.Uri
import io.github.samulvanunu.konsey.core.Share
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.github.samulvanunu.konsey.core.HistoryEntry
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.OutlineButton
import io.github.samulvanunu.konsey.ui.components.Pill
import io.github.samulvanunu.konsey.ui.components.PrimaryButton
import io.github.samulvanunu.konsey.ui.theme.K

private val mediaExt = setOf("ts", "mp4", "webm", "mkv", "mov", "m4v", "mp3", "m4a", "opus", "ogg", "wav", "flac", "aac")
private val audioExt = setOf("mp3", "m4a", "opus", "ogg", "wav", "flac", "aac")

private fun HistoryEntry.mainFile(): String? =
    files.firstOrNull { it.substringAfterLast('.', "").lowercase() in mediaExt }

private fun HistoryEntry.isAudioEntry(): Boolean =
    mainFile()?.substringAfterLast('.', "")?.lowercase() in audioExt

/** İndirilen tüm video ve müzikler: ızgara, filtre, sıralama, hepsini/karışık çal, sil */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(vm: MainViewModel, onLive: () -> Unit = {}) {
    val c = K.c
    val history by Storage.history.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf("all") }
    var sort by rememberSaveable { mutableStateOf("new") }
    var sortMenu by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Long?>(null) }
    var confirmDelete by remember { mutableStateOf<HistoryEntry?>(null) }
    var addToList by remember { mutableStateOf<HistoryEntry?>(null) }
    var openList by rememberSaveable { mutableStateOf<Long?>(null) }
    var newList by remember { mutableStateOf(false) }
    val playlists by Storage.playlists.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val opened = openList
    if (opened != null) {
        androidx.activity.compose.BackHandler { openList = null }
        PlaylistDetail(vm, opened, onBack = { openList = null })
        return
    }

    // Kaydı olmayan (örn. geçmiş temizlenince kaybolmuş) dosyaları klasörden bul
    LaunchedEffect(Unit) { vm.scanLibrary() }

    val library = history
        .filter { it.ok && it.mainFile() != null }
        .distinctBy { it.mainFile() }
    val shown = library
        .filter {
            when (filter) {
                "video" -> !it.isAudioEntry()
                "audio" -> it.isAudioEntry()
                "lists" -> false
                "live" -> it.live
                else -> true
            }
        }
        .let { list ->
            when (sort) {
                "old" -> list.sortedBy { it.timestamp }
                "az" -> list.sortedBy { it.title.lowercase() }
                else -> list.sortedByDescending { it.timestamp }
            }
        }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("KİTAPLIK", style = KType.title, modifier = Modifier.weight(1f))
                    Text("${library.size} öğe", style = KType.mono)
                }
                if (filter == "live") {
                    OutlineButton("Canlı ekranı: izleme listesi ve kanal klasörleri", onClick = onLive, modifier = Modifier.fillMaxWidth(), icon = KIcons.Folder)
                }
                if (shown.isNotEmpty() && filter != "lists") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("HEPSİNİ ÇAL", onClick = { vm.playAll(shown) }, modifier = Modifier.weight(1f), icon = KIcons.Play, height = 46.dp)
                        OutlineButton("Karışık", onClick = { vm.playAll(shown, shuffle = true) }, modifier = Modifier.weight(1f), icon = KIcons.Shuffle)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Pill("Tümü", filter == "all", onClick = { filter = "all" })
                        Pill("Video", filter == "video", onClick = { filter = "video" })
                        Pill("Müzik", filter == "audio", onClick = { filter = "audio" })
                        Pill("Canlı", filter == "live", onClick = { filter = "live" })
                        Pill("Listeler", filter == "lists", onClick = { filter = "lists" })
                    }
                    Box(contentAlignment = Alignment.CenterEnd) {
                        if (filter != "lists") TextButton(onClick = { sortMenu = true }) {
                            Text(
                                when (sort) {
                                    "old" -> "Eski ↓"
                                    "az" -> "A–Z ↓"
                                    else -> "Yeni ↓"
                                },
                                style = KType.mono.copy(color = c.accentText),
                            )
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }, containerColor = c.surface) {
                            listOf("new" to "En yeni", "old" to "En eski", "az" to "A–Z").forEach { (id, label) ->
                                DropdownMenuItem(
                                    text = { Text(label, style = KType.body.copy(color = if (sort == id) c.accentText else c.bright)) },
                                    onClick = {
                                        sort = id
                                        sortMenu = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (filter == "lists") {
            val byId = history.associateBy { it.id }
            items(playlists, key = { "pl" + it.id }, span = { GridItemSpan(maxLineSpan) }) { p ->
                PlaylistCard(p, p.entryIds.mapNotNull { byId[it] }, onOpen = { openList = p.id })
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (playlists.isEmpty()) {
                        Text(
                            "Henüz çalma listen yok.\nBir öğeye basılı tut → \"Listeye ekle\" ya da aşağıdan oluştur.",
                            style = KType.mono.copy(lineHeight = 18.sp),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp),
                        )
                    }
                    OutlineButton("Yeni liste", onClick = { newList = true }, modifier = Modifier.fillMaxWidth(), icon = KIcons.Plus)
                }
            }
        }

        if (shown.isEmpty() && filter != "lists") {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    if (library.isEmpty()) "Kitaplık boş.\nİndirdiğin videolar ve müzikler burada toplanır."
                    else "Bu filtrede öğe yok.",
                    style = KType.mono.copy(lineHeight = 18.sp),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                )
            }
        }

        items(shown, key = { it.id }) { e ->
            val audio = e.isAudioEntry()
            Box {
                Column(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .combinedClickable(
                            onClick = { vm.playAll(shown, start = e) },
                            onLongClick = { menuFor = e.id },
                        ),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(if (audio) 1f else 16f / 9f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.surface2),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (audio) KIcons.Music else KIcons.Video, null, tint = c.muted, modifier = Modifier.size(28.dp))
                        if (e.thumbnail.isNotBlank()) {
                            AsyncImage(
                                model = e.thumbnail,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                                .size(30.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(c.accent.copy(alpha = 0.9f)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(KIcons.Play, null, tint = c.onAccent, modifier = Modifier.size(16.dp)) }
                    }
                    Text(
                        e.title,
                        style = KType.body.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 17.sp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text("${e.platform} · ${if (audio) "Müzik" else "Video"}", style = KType.mono.copy(fontSize = 10.sp), maxLines = 1)
                }
                DropdownMenu(expanded = menuFor == e.id, onDismissRequest = { menuFor = null }, containerColor = c.surface) {
                    DropdownMenuItem(
                        text = { Text("Oynat", style = KType.body) },
                        onClick = {
                            menuFor = null
                            vm.playEntry(e)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Sıraya ekle", style = KType.body) },
                        onClick = {
                            menuFor = null
                            vm.enqueue(e)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Listeye ekle", style = KType.body) },
                        onClick = {
                            menuFor = null
                            addToList = e
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Paylaş", style = KType.body) },
                        onClick = {
                            menuFor = null
                            val i = e.files.indexOfFirst { it == e.mainFile() }
                            val uri = e.uris.getOrNull(i)
                            if (uri == null || !Share.share(context, Uri.parse(uri), e.mainFile()!!.substringAfterLast('/'), e.title)) {
                                vm.toast("Bu dosya paylaşılamadı.")
                            }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Telefondan sil", style = KType.body.copy(color = c.error)) },
                        onClick = {
                            menuFor = null
                            confirmDelete = e
                        },
                    )
                }
            }
        }
    }

    val del = confirmDelete
    if (del != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = c.surface,
            title = { Text("Silinsin mi?", style = KType.section) },
            text = { Text("\"${del.title}\" ve birlikte indirilen dosyaları telefondan kalıcı olarak silinecek.", style = KType.body.copy(color = c.text)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteEntry(del)
                    confirmDelete = null
                }) { Text("Sil", style = KType.body.copy(color = c.error)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Vazgeç", style = KType.body.copy(color = c.text)) }
            },
        )
    }

    addToList?.let { e -> AddToPlaylistDialog(vm, e, onDismiss = { addToList = null }) }
    if (newList) {
        NameDialog("Yeni liste", "", onDismiss = { newList = false }) {
            val p = Storage.createPlaylist(it)
            newList = false
            openList = p.id
        }
    }
}
