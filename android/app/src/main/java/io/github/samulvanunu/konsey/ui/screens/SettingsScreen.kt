package io.github.samulvanunu.konsey.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.samulvanunu.konsey.BuildConfig
import io.github.samulvanunu.konsey.core.FilenameTemplates
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.Card
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.MonoLabel
import io.github.samulvanunu.konsey.ui.components.ToggleRow
import io.github.samulvanunu.konsey.ui.theme.K
import io.github.samulvanunu.konsey.ui.theme.KonseyFonts
import io.github.samulvanunu.konsey.ui.theme.Palettes

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val c = K.c
    val context = LocalContext.current
    val s by Storage.settings.collectAsStateWithLifecycle()
    val engine by vm.engine.collectAsStateWithLifecycle()
    val updating by vm.updating.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { vm.refreshEngineVersion() }

    val cookiePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            vm.toast(if (Storage.importCookies(context, uri)) "Çerez dosyası eklendi." else "Çerez dosyası okunamadı.")
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("AYARLAR", style = KType.title)

        // Tema
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MonoLabel("TEMA")
            Palettes.all.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { p ->
                        val sel = p.id == s.theme
                        Column(
                            Modifier
                                .weight(1f)
                                .height(68.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.surface)
                                .border(if (sel) 2.dp else 1.dp, if (sel) c.accentText else Color(0xFF23262D), RoundedCornerShape(12.dp))
                                .selectable(sel, role = Role.RadioButton) { Storage.updateSettings { it.copy(theme = p.id) } },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            0.5f to p.swatchA, 0.5f to p.swatchB,
                                            start = Offset.Zero, end = Offset(70f, 70f),
                                        )
                                    )
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(p.label, style = KType.body.copy(fontSize = 11.sp, color = if (sel) c.bright else c.text))
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        // İndirme
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MonoLabel("İNDİRME")
            Card(padding = 14.dp) {
                Column {
                    InfoRow("Video klasörü", "Download/${Storage.FOLDER}")
                    ToggleRow(
                        title = "Sesleri Music klasörüne kaydet",
                        subtitle = if (s.audioToMusic) "Music/${Storage.FOLDER}" else "Download/${Storage.FOLDER}",
                        checked = s.audioToMusic,
                        onCheckedChange = { on -> Storage.updateSettings { it.copy(audioToMusic = on) } },
                    )
                    ChoiceRow(
                        "Dosya adı şablonu",
                        FilenameTemplates.byId(s.filenameTemplateId).label,
                        FilenameTemplates.all.map { it.id to it.label },
                    ) { id -> Storage.updateSettings { it.copy(filenameTemplateId = id) } }
                    ChoiceRow(
                        "Varsayılan ses formatı",
                        s.defaultAudioFormat.uppercase(),
                        listOf("mp3", "m4a", "opus", "wav").map { it to it.uppercase() },
                    ) { f -> Storage.updateSettings { it.copy(defaultAudioFormat = f) } }
                    ChoiceRow(
                        "Altyazı dilleri",
                        s.subtitleLangs.uppercase(),
                        listOf("tr,en", "tr", "en", "tr,en,de", "tr,en,ar").map { it to it.uppercase() },
                    ) { l -> Storage.updateSettings { it.copy(subtitleLangs = l) } }
                    ChoiceRow(
                        "Çerez dosyası",
                        if (s.hasCookies) "Eklendi" else "Seçilmedi",
                        if (s.hasCookies) listOf("pick" to "Yenisini seç (cookies.txt)", "clear" to "Kaldır") else listOf("pick" to "cookies.txt seç"),
                        showDivider = false,
                    ) { a ->
                        if (a == "pick") cookiePicker.launch(arrayOf("text/plain", "application/octet-stream", "*/*"))
                        else Storage.clearCookies(context)
                    }
                }
            }
        }

        // Davranış
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MonoLabel("DAVRANIŞ")
            Card(padding = 14.dp) {
                Column {
                    ToggleRow("Panodaki bağlantıyı algıla", s.clipboardAutoDetect, { on -> Storage.updateSettings { it.copy(clipboardAutoDetect = on) } })
                    ToggleRow("Otomatik altyazıları da indir", s.autoSubtitles, { on -> Storage.updateSettings { it.copy(autoSubtitles = on) } })
                    ToggleRow("Metadata göm", s.embedMetadata, { on -> Storage.updateSettings { it.copy(embedMetadata = on) } })
                    ToggleRow("Ses dosyasına kapak göm", s.embedThumbnailOnAudio, { on -> Storage.updateSettings { it.copy(embedThumbnailOnAudio = on) } })
                    ToggleRow(
                        "SponsorBlock varsayılan açık", s.sponsorBlockRemove,
                        { on -> Storage.updateSettings { it.copy(sponsorBlockRemove = on) } },
                        showDivider = false,
                    )
                }
            }
        }

        // Motor
        Card(border = BorderStroke(1.dp, Color(0xFF23262D))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ÇEKİRDEK MOTOR", style = KType.section)
                    Text("yt-dlp ${engine ?: "…"} · ffmpeg ✓ · QuickJS ✓", style = KType.mono, modifier = Modifier.padding(top = 4.dp))
                }
                Row(
                    Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.accentSoft)
                        .border(1.dp, c.accent, RoundedCornerShape(10.dp))
                        .clickable(enabled = !updating, role = Role.Button) { vm.updateEngine() }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (updating) {
                        CircularProgressIndicator(Modifier.size(14.dp), color = c.bright, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (updating) "Güncelleniyor" else "Güncelle", style = KType.body)
                }
            }
        }

        // Hakkında
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/SamulVanunu/konsey-cli")))
                }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("KONSEY Mobil v${BuildConfig.VERSION_NAME}", style = KType.body.copy(fontFamily = KonseyFonts.display))
                Text("Açık kaynak · MIT · github.com/SamulVanunu/konsey-cli", style = KType.mono)
            }
            Icon(KIcons.Next, null, tint = c.faint, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun InfoRow(title: String, value: String) {
    val c = K.c
    Column {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = KType.body, modifier = Modifier.weight(1f))
            Text(value, style = KType.mono)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
    }
}

@Composable
private fun ChoiceRow(
    title: String,
    value: String,
    options: List<Pair<String, String>>,
    showDivider: Boolean = true,
    onPick: (String) -> Unit,
) {
    val c = K.c
    var open by remember { mutableStateOf(false) }
    Column {
        Box {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clickable(role = Role.Button) { open = true },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(title, style = KType.body, modifier = Modifier.weight(1f))
                Text(value, style = KType.mono)
                Icon(KIcons.Next, null, tint = c.faint, modifier = Modifier.size(16.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = c.surface) {
                options.forEach { (id, label) ->
                    DropdownMenuItem(
                        text = { Text(label, style = KType.body) },
                        onClick = { open = false; onPick(id) },
                    )
                }
            }
        }
        if (showDivider) Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
    }
}
