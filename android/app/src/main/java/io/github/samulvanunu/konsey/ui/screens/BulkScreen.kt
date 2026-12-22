package io.github.samulvanunu.konsey.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.samulvanunu.konsey.core.Format
import io.github.samulvanunu.konsey.core.QualityChoice
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.Card
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.MonoLabel
import io.github.samulvanunu.konsey.ui.components.OutlineButton
import io.github.samulvanunu.konsey.ui.components.Pill
import io.github.samulvanunu.konsey.ui.components.PrimaryButton
import io.github.samulvanunu.konsey.ui.components.ToggleRow
import io.github.samulvanunu.konsey.ui.components.TopBar
import io.github.samulvanunu.konsey.ui.theme.K

private val bulkQualities = listOf(
    "best" to "En yüksek",
    "1080" to "1080p",
    "720" to "720p",
    "mp3" to "MP3",
    "m4a" to "M4A",
)

/** Birden çok bağlantıyı tek seferde sıraya ekler */
@Composable
fun BulkScreen(vm: MainViewModel, onBack: () -> Unit) {
    val c = K.c
    val clipboard = LocalClipboardManager.current
    val settings by Storage.settings.collectAsStateWithLifecycle()
    val initial by vm.bulkText.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf(initial) }
    var quality by rememberSaveable { mutableStateOf("best") }
    var wifiOnly by rememberSaveable { mutableStateOf(settings.wifiOnly) }
    val urls = Format.extractAllUrls(text)

    Column(Modifier.fillMaxSize()) {
        TopBar("TOPLU İNDİR", onBack = onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row {
                MonoLabel("BAĞLANTILAR", modifier = Modifier.weight(1f))
                MonoLabel(if (urls.isEmpty()) "bağlantı yok" else "${urls.size} bağlantı bulundu", color = if (urls.isEmpty()) c.muted else c.success)
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.field)
                    .border(1.dp, c.border, RoundedCornerShape(12.dp))
                    .padding(14.dp),
            ) {
                if (text.isEmpty()) {
                    Text(
                        "Her satıra bir bağlantı yapıştır.\nYouTube, Instagram, TikTok, X, Facebook…\nMetin içindeki bağlantılar da bulunur.",
                        style = KType.body.copy(color = c.muted, lineHeight = 20.sp),
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = KType.mono.copy(fontSize = 13.sp, color = c.bright, lineHeight = 20.sp),
                    cursorBrush = SolidColor(c.accentText),
                    // URL klavyesi: normal klavye noktadan sonra boşluk ekleyip bağlantıyı bozuyordu
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlineButton(
                    "Panodan ekle",
                    onClick = {
                        val t = clipboard.getText()?.text.orEmpty()
                        if (t.isBlank()) vm.toast("Pano boş.") else text = (text.trimEnd() + "\n" + t).trim()
                    },
                    modifier = Modifier.weight(1f),
                    icon = KIcons.Link,
                )
                OutlineButton("Temizle", onClick = { text = "" }, modifier = Modifier.weight(1f), icon = KIcons.Close)
            }

            MonoLabel("FORMAT")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                bulkQualities.forEach { (id, label) -> Pill(label, quality == id, onClick = { quality = id }, height = 34.dp) }
            }

            Card(padding = 14.dp) {
                ToggleRow(
                    "Sadece Wi-Fi'de indir", wifiOnly, { wifiOnly = it },
                    subtitle = "Mobil veride sırada bekler, Wi-Fi gelince başlar",
                    showDivider = false,
                )
            }
            if (urls.isNotEmpty()) {
                Text(
                    "Hepsi sıraya eklenir ve tek tek indirilir; başlıklar indirme başlarken görünür.",
                    style = KType.bodyMuted,
                )
            }
        }
        Box(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp)) {
            PrimaryButton(
                if (urls.isEmpty()) "BAĞLANTI EKLE" else "${urls.size} BAĞLANTIYI İNDİR",
                onClick = {
                    val q = when (quality) {
                        "mp3", "m4a" -> QualityChoice.Audio(quality)
                        "best" -> QualityChoice.Video(null)
                        else -> QualityChoice.Video(quality.toInt())
                    }
                    vm.startBulk(urls, q, wifiOnly)
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = urls.isNotEmpty(),
                icon = KIcons.Download,
            )
        }
    }
}
