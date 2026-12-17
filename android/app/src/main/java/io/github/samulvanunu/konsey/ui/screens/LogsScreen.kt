package io.github.samulvanunu.konsey.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.samulvanunu.konsey.core.KLog
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.Card
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.MonoLabel
import io.github.samulvanunu.konsey.ui.components.OutlineButton
import io.github.samulvanunu.konsey.ui.components.Pill
import io.github.samulvanunu.konsey.ui.components.ToggleRow
import io.github.samulvanunu.konsey.ui.components.TopBar
import io.github.samulvanunu.konsey.ui.theme.K
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Ayarlar → Kayıtlar: sorun olunca paylaşmak için uygulama kaydı */
@Composable
fun LogsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val c = K.c
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val s by Storage.settings.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf("all") }
    var reload by remember { mutableIntStateOf(0) }
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        lines = withContext(Dispatchers.IO) { KLog.readMain(1500) }
    }

    // Çok satırlı kayıtları (yığın izi) bir önceki satıra bağla
    val entries = remember(lines) {
        val out = ArrayList<String>()
        val start = Regex("""^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2} [IWED]/""")
        lines.forEach { l -> if (start.containsMatchIn(l) || out.isEmpty()) out += l else out[out.lastIndex] = out.last() + "\n" + l }
        out.reversed()
    }
    val shown = if (filter == "err") entries.filter { it.contains(" E/") || it.contains(" W/") } else entries

    Column(Modifier.fillMaxSize()) {
        TopBar("KAYITLAR", onBack = onBack)
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Bir sorun olursa \"Paylaş\" ile kaydı gönder; hatanın nedeni buradan bulunur. " +
                            "Kayıt yalnızca telefonda durur, şifre ya da çerez içermez.",
                        style = KType.bodyMuted.copy(lineHeight = 17.sp),
                    )
                    Card(padding = 14.dp) {
                        ToggleRow(
                            "Ayrıntılı mod", s.verboseLog,
                            { v -> Storage.updateSettings { it.copy(verboseLog = v) } },
                            subtitle = "yt-dlp'nin tüm çıktısını yazar (ilerleme satırları dahil). Sorunu yeniden denerken aç, sonra kapat.",
                            showDivider = false,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlineButton("Paylaş", onClick = { if (!KLog.share(context, "main")) vm.toast("Kayıt paylaşılamadı.") }, modifier = Modifier.weight(1f), icon = KIcons.Share)
                        OutlineButton(
                            "Kopyala",
                            onClick = {
                                clipboard.setText(AnnotatedString(KLog.versionLine() + "\n" + lines.takeLast(300).joinToString("\n")))
                                vm.toast("Son 300 satır kopyalandı.")
                            },
                            modifier = Modifier.weight(1f),
                            icon = KIcons.Clipboard,
                        )
                        OutlineButton("Temizle", onClick = { confirmClear = true }, modifier = Modifier.weight(1f), icon = KIcons.Trash)
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Tümü", filter == "all", onClick = { filter = "all" }, height = 32.dp)
                        Pill("Uyarı / Hata", filter == "err", onClick = { filter = "err" }, height = 32.dp)
                        Pill("Yenile", false, onClick = { reload++ }, height = 32.dp)
                    }
                    MonoLabel(KLog.versionLine())
                    if (shown.isEmpty()) Text("Kayıt yok.", style = KType.mono, modifier = Modifier.padding(top = 20.dp))
                }
            }
            itemsIndexed(shown) { _, e ->
                val color = when {
                    " E/" in e -> c.error
                    " W/" in e -> c.warn
                    " D/" in e -> c.muted
                    else -> c.text
                }
                SelectionContainer {
                    Text(
                        e,
                        style = KType.mono.copy(fontSize = 11.sp, lineHeight = 15.sp, color = color),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(c.surface)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = c.surface,
            title = { Text("Kayıtlar silinsin mi?", style = KType.section) },
            text = { Text("Genel kayıt ve iş kayıtları silinir.", style = KType.body.copy(color = c.text)) },
            confirmButton = {
                TextButton(onClick = {
                    KLog.clearAll()
                    confirmClear = false
                    lines = emptyList()
                }) { Text("Sil", style = KType.body.copy(color = c.error)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Vazgeç", style = KType.body.copy(color = c.text)) } },
        )
    }
}

/** Önceki açılışta çökme olduysa bir kez sorar */
@Composable
fun CrashReportDialog() {
    val c = K.c
    val context = LocalContext.current
    var report by remember { mutableStateOf(KLog.pendingCrash()) }
    val r = report ?: return
    val first = r.lineSequence().drop(4).firstOrNull { it.isNotBlank() }.orEmpty().take(300)
    AlertDialog(
        onDismissRequest = { KLog.dismissCrash(); report = null },
        containerColor = c.surface,
        title = { Text("KONSEY beklenmedik şekilde kapandı", style = KType.section) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Son açılışta uygulama çöktü. Kaydı paylaşırsan nedeni bulunup düzeltilebilir.", style = KType.body.copy(color = c.text))
                if (first.isNotBlank()) Text(first, style = KType.mono.copy(fontSize = 11.sp, color = c.error))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                KLog.share(context, "crash")
                KLog.dismissCrash()
                report = null
            }) { Text("Kaydı paylaş", style = KType.body.copy(color = c.accentText)) }
        },
        dismissButton = {
            TextButton(onClick = { KLog.dismissCrash(); report = null }) { Text("Kapat", style = KType.body.copy(color = c.text)) }
        },
    )
}
