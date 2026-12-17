package io.github.samulvanunu.konsey.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.player.AudioFx
import io.github.samulvanunu.konsey.player.SleepTimer
import io.github.samulvanunu.konsey.ui.components.MonoLabel
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.Pill
import io.github.samulvanunu.konsey.ui.theme.K
import kotlinx.coroutines.delay

/** Uyku zamanlayıcısı ve/veya ses ayarları (ekolayzer, bas, ses yükseltme) */
@Composable
fun SoundDialog(showSleep: Boolean, showSound: Boolean, onDismiss: () -> Unit) {
    val c = K.c
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(if (showSleep && !showSound) "Uyku zamanlayıcısı" else if (!showSleep) "Ses ayarları" else "Uyku ve ses", style = KType.section) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (showSleep) SleepSection()
                if (showSound) SoundSection()
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tamam", style = KType.body.copy(color = c.accentText)) } },
    )
}

@Composable
fun SleepSection() {
    val c = K.c
    val st by SleepTimer.state.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(st) {
        while (st.endsAt > 0L) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        MonoLabel("UYKU ZAMANLAYICISI", modifier = Modifier.weight(1f))
        SleepTimer.label(st, now)?.let { MonoLabel(it, color = c.accentText) }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Kapalı", !st.active, onClick = { SleepTimer.cancel() }, height = 34.dp)
        SleepTimer.options.forEach { m -> Pill("$m dk", false, onClick = { SleepTimer.startMinutes(m) }, height = 34.dp) }
        Pill("Parça bitince", st.endOfItem, onClick = { SleepTimer.endOfItem() }, height = 34.dp)
    }
    Text("Süre dolunca ses yavaşça kısılır ve oynatma durur; ekran kapalıyken de çalışır.", style = KType.bodyMuted.copy(fontSize = 12.sp))
}

@Composable
fun SoundSection() {
    val c = K.c
    val s by Storage.settings.collectAsStateWithLifecycle()
    var bass by remember(s.bassStrength) { mutableStateOf(s.bassStrength.toFloat()) }
    var loud by remember(s.loudnessMb) { mutableStateOf(s.loudnessMb.toFloat()) }
    val sliderColors = SliderDefaults.colors(thumbColor = c.accentText, activeTrackColor = c.accent, inactiveTrackColor = c.border)

    MonoLabel("EKOLAYZER")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AudioFx.presets.forEach { (id, label) ->
            Pill(label, s.eqPreset == id, onClick = { Storage.updateSettings { it.copy(eqPreset = id) } }, height = 34.dp)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        MonoLabel("BAS GÜÇLENDİRME", modifier = Modifier.weight(1f))
        MonoLabel(if (bass <= 0f) "kapalı" else "%${(bass / 10).toInt()}", color = c.text)
    }
    Slider(
        value = bass, onValueChange = { bass = it }, valueRange = 0f..1000f,
        onValueChangeFinished = { Storage.updateSettings { it.copy(bassStrength = bass.toInt()) } },
        colors = sliderColors, modifier = Modifier.fillMaxWidth(),
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        MonoLabel("SES YÜKSELTME", modifier = Modifier.weight(1f))
        MonoLabel(if (loud <= 0f) "kapalı" else "+%.1f dB".format(loud / 100f), color = c.text)
    }
    Slider(
        value = loud, onValueChange = { loud = it }, valueRange = 0f..1500f,
        onValueChangeFinished = { Storage.updateSettings { it.copy(loudnessMb = loud.toInt()) } },
        colors = sliderColors, modifier = Modifier.fillMaxWidth(),
    )
    Text("Kısık kaydedilmiş videolar için ses yükseltme; yüksek değerlerde ses bozulabilir. Etki bazı cihazlarda desteklenmeyebilir.", style = KType.bodyMuted.copy(fontSize = 12.sp))
}
