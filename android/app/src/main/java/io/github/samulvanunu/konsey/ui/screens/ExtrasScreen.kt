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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.samulvanunu.konsey.core.Format
import io.github.samulvanunu.konsey.core.QualityChoice
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.Card
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KSwitch
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.MonoLabel
import io.github.samulvanunu.konsey.ui.components.Pill
import io.github.samulvanunu.konsey.ui.components.PrimaryButton
import io.github.samulvanunu.konsey.ui.components.Tag
import io.github.samulvanunu.konsey.ui.components.ToggleRow
import io.github.samulvanunu.konsey.ui.components.TopBar
import io.github.samulvanunu.konsey.ui.theme.K

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtrasScreen(vm: MainViewModel, onBack: () -> Unit) {
    val c = K.c
    val info by vm.video.collectAsStateWithLifecycle()
    val form by vm.extras.collectAsStateWithLifecycle()
    val quality by vm.quality.collectAsStateWithLifecycle()
    val v = info
    if (v == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val duration = v.duration ?: 0.0
    val isThumb = quality == QualityChoice.ThumbnailOnly
    val clipErr = vm.clipError()

    Column(Modifier.fillMaxSize()) {
        TopBar("KESİT VE EKSTRALAR", onBack = onBack) { Text("2 / 2", style = KType.mono) }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!isThumb) {
                Card {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("KESİT OPERASYONU", style = KType.section, modifier = Modifier.weight(1f))
                            KSwitch(form.clipEnabled, { on -> vm.updateExtras { it.copy(clipEnabled = on) } })
                        }
                        if (form.clipEnabled) {
                            if (duration > 0) {
                                val s = (Format.parseTimestampToSeconds(form.clipStart) ?: 0.0).coerceIn(0.0, duration)
                                val e = (Format.parseTimestampToSeconds(form.clipEnd)?.takeIf { !it.isInfinite() } ?: duration).coerceIn(s, duration)
                                RangeSlider(
                                    value = s.toFloat()..e.toFloat(),
                                    onValueChange = { r ->
                                        vm.updateExtras {
                                            it.copy(
                                                clipStart = Format.secondsToStamp(r.start.toDouble()),
                                                clipEnd = Format.secondsToStamp(r.endInclusive.toDouble()),
                                            )
                                        }
                                    },
                                    valueRange = 0f..duration.toFloat(),
                                    colors = SliderDefaults.colors(
                                        thumbColor = c.bright,
                                        activeTrackColor = c.accent,
                                        inactiveTrackColor = c.border,
                                    ),
                                )
                                Row {
                                    Text("00:00", style = KType.mono.copy(fontSize = 9.sp, color = c.faint), modifier = Modifier.weight(1f))
                                    Text(Format.formatDuration(duration), style = KType.mono.copy(fontSize = 9.sp, color = c.faint))
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TimeField("BAŞLANGIÇ", form.clipStart, Modifier.weight(1f)) { t -> vm.updateExtras { it.copy(clipStart = t) } }
                                TimeField("BİTİŞ", form.clipEnd, Modifier.weight(1f)) { t -> vm.updateExtras { it.copy(clipEnd = t) } }
                            }
                            if (clipErr != null) Text(clipErr, style = KType.mono.copy(color = c.error))
                            if (v.chapters.isNotEmpty()) {
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    MonoLabel("BÖLÜMLER")
                                    v.chapters.forEach { ch ->
                                        val selected = form.clipStart == Format.secondsToStamp(ch.start) &&
                                            form.clipEnd == Format.secondsToStamp(ch.end)
                                        Pill(ch.title.take(28), selected, onClick = { vm.pickChapter(ch.start, ch.end) }, height = 32.dp)
                                    }
                                }
                            }
                            ToggleRow(
                                title = "Hassas kesim",
                                subtitle = "Yavaş ama kare hassasiyetinde",
                                checked = form.exactCut,
                                onCheckedChange = { on -> vm.updateExtras { it.copy(exactCut = on) } },
                                showDivider = false,
                            )
                        }
                    }
                }
            }

            Card(padding = 14.dp) {
                Column {
                    if (!isThumb) {
                        ToggleRow(
                            title = "Altyazı indir",
                            subtitle = if (!v.hasSubtitles) "Bu videoda altyazı görünmüyor" else null,
                            checked = form.downloadSubs,
                            onCheckedChange = { on -> vm.updateExtras { it.copy(downloadSubs = on) } },
                            extra = if (form.downloadSubs) {
                                {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        form.subLangs.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { Tag(it.uppercase()) }
                                    }
                                }
                            } else null,
                        )
                        ToggleRow(
                            title = "Kapak görselini ayrıca kaydet",
                            checked = form.saveThumbnail,
                            onCheckedChange = { on -> vm.updateExtras { it.copy(saveThumbnail = on) } },
                        )
                        ToggleRow(
                            title = "SponsorBlock",
                            subtitle = "Sponsor ve tanıtım kısımlarını çıkar",
                            checked = form.sponsorBlock,
                            onCheckedChange = { on -> vm.updateExtras { it.copy(sponsorBlock = on) } },
                            showDivider = false,
                        )
                    } else {
                        Text("Sadece kapak görseli indirilecek; ek seçenek yok.", style = KType.bodyMuted)
                    }
                }
            }
        }

        // Alt çubuk
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val summary = buildList {
                add(
                    when (val q = quality) {
                        is QualityChoice.Video -> q.height?.let { "${it}p" } ?: "En yüksek"
                        is QualityChoice.Audio -> q.format.uppercase()
                        QualityChoice.ThumbnailOnly -> "Kapak PNG"
                    }
                )
                if (form.clipEnabled && !isThumb) add("${form.clipStart} → ${form.clipEnd.ifBlank { "Son" }}")
                if (form.downloadSubs && !isThumb) add("Altyazı ${form.subLangs.uppercase()}")
                if (form.sponsorBlock && !isThumb) add("SponsorBlock")
            }.joinToString(" · ")
            Text("┌ $summary", style = KType.mono, maxLines = 1)
            PrimaryButton(
                "OPERASYONU BAŞLAT",
                onClick = { vm.startDownload() },
                modifier = Modifier.fillMaxWidth(),
                icon = KIcons.Download,
                enabled = clipErr == null,
                height = 52.dp,
            )
        }
    }
}

@Composable
private fun TimeField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    val c = K.c
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        MonoLabel(label)
        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.field)
                .border(1.dp, c.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = value,
                onValueChange = { t -> onChange(t.filter { it.isDigit() || it == ':' || it == '.' || it.isLetter() }.take(10)) },
                singleLine = true,
                textStyle = KType.mono.copy(fontSize = 16.sp, color = c.bright),
                cursorBrush = SolidColor(c.accentText),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
