package io.github.samulvanunu.konsey.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.samulvanunu.konsey.core.AppUpdater
import io.github.samulvanunu.konsey.core.Format
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.Card
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KProgressBar
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.OutlineButton
import io.github.samulvanunu.konsey.ui.components.PrimaryButton
import io.github.samulvanunu.konsey.ui.theme.K

/** Ana ekranın üstünde çıkan "yeni sürüm var" kartı */
@Composable
fun UpdateCard(vm: MainViewModel) {
    val c = K.c
    val state by vm.appUpdate.collectAsStateWithLifecycle()
    when (val s = state) {
        is AppUpdater.State.Available -> Card(border = BorderStroke(1.dp, c.accent), padding = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("[YENİ] KONSEY Mobil ${s.release.version}", style = KType.mono.copy(color = c.success))
                Text(
                    "Şu an v${AppUpdater.currentVersion} kullanıyorsun. " +
                        "${s.release.apkName.substringAfter(s.release.version + "-").removeSuffix(".apk")} için " +
                        Format.formatBytes(s.release.sizeBytes).removePrefix("~"),
                    style = KType.bodyMuted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton(
                        "GÜNCELLE",
                        onClick = { vm.downloadAppUpdate(s.release) },
                        modifier = Modifier.weight(1f),
                        icon = KIcons.Download,
                        height = 46.dp,
                    )
                    OutlineButton("Sonra", onClick = { AppUpdater.skip(s.release) }, modifier = Modifier.width(88.dp))
                }
            }
        }
        is AppUpdater.State.Downloading -> Card(border = BorderStroke(1.dp, c.border), padding = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("GÜNCELLEME İNDİRİLİYOR · ${s.percent}%", style = KType.mono.copy(color = c.warn))
                KProgressBar(s.percent.toFloat(), indeterminate = s.percent <= 0)
            }
        }
        is AppUpdater.State.Ready -> Card(border = BorderStroke(1.dp, c.accent), padding = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("[OK] v${s.release.version} İNDİRİLDİ", style = KType.mono.copy(color = c.success))
                PrimaryButton(
                    "KUR",
                    onClick = { vm.installAppUpdate(s.file) },
                    modifier = Modifier.fillMaxWidth(),
                    height = 46.dp,
                )
            }
        }
        else -> Unit
    }
}
