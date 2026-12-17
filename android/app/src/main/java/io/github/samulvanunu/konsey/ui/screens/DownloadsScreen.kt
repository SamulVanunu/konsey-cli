package io.github.samulvanunu.konsey.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.samulvanunu.konsey.core.DownloadJob
import io.github.samulvanunu.konsey.core.JobStatus
import io.github.samulvanunu.konsey.core.QualityChoice
import io.github.samulvanunu.konsey.download.DownloadQueue
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.Card
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KProgressBar
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.MediaRow
import io.github.samulvanunu.konsey.ui.components.MonoLabel
import io.github.samulvanunu.konsey.ui.components.OutlineButton
import io.github.samulvanunu.konsey.ui.components.Thumb
import io.github.samulvanunu.konsey.ui.theme.K
import java.util.Locale

@Composable
fun DownloadsScreen(vm: MainViewModel) {
    val c = K.c
    val context = LocalContext.current
    val jobs by DownloadQueue.jobs.collectAsStateWithLifecycle()
    val active = jobs.filter { it.status == JobStatus.QUEUED || it.status == JobStatus.RUNNING || it.status == JobStatus.PROCESSING }
    val finished = jobs.filter { it.status == JobStatus.DONE || it.status == JobStatus.FAILED }.reversed()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("İNDİRMELER", style = KType.title)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface)
                    .padding(4.dp)
            ) {
                listOf("Aktif · ${active.size}", "Tamamlanan · ${finished.size}").forEachIndexed { i, label ->
                    val sel = tab == i
                    Box(
                        Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sel) c.chipBg else Color.Transparent)
                            .selectable(sel, role = Role.Tab) { tab = i },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, style = KType.body.copy(color = if (sel) c.bright else c.muted, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal))
                    }
                }
            }
        }

        val list = if (tab == 0) active else finished
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (tab == 0) "Aktif operasyon yok.\nAna sayfadan bir bağlantı başlatın." else "Bu oturumda tamamlanan operasyon yok.\nTüm kayıtlar Geçmiş sekmesinde.",
                    style = KType.mono.copy(lineHeight = 18.sp),
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(list, key = { it.id }) { job ->
                    if (tab == 0) ActiveJobCard(job) else {
                        val ok = job.status == JobStatus.DONE
                        MediaRow(
                            title = job.title,
                            meta = if (ok) "[OK] ${job.detail}" else "[HATA] ${job.error ?: ""}",
                            metaColor = if (ok) c.success else c.error,
                            thumbnail = job.thumbnail,
                            fallbackIcon = if (job.quality is QualityChoice.Audio) KIcons.Music else KIcons.Video,
                            onClick = if (ok) ({ vm.play(job.title, job.files, job.uris, job.thumbnail, job.platform) }) else null,
                            trailing = if (!ok) {
                                {
                                    Row {
                                        io.github.samulvanunu.konsey.ui.components.SquareIconButton(
                                            KIcons.Share, "Kaydı paylaş",
                                            onClick = {
                                                if (!io.github.samulvanunu.konsey.core.KLog.share(context, "job", job.id)) vm.toast("Bu işin kaydı bulunamadı.")
                                            },
                                            background = Color.Transparent, borderColor = null,
                                        )
                                        io.github.samulvanunu.konsey.ui.components.SquareIconButton(
                                            KIcons.Retry, "Tekrar dene", onClick = { DownloadQueue.retry(context, job.id) },
                                            background = Color.Transparent, borderColor = null,
                                        )
                                    }
                                }
                            } else null,
                        )
                    }
                }
                if (tab == 1) {
                    item {
                        MonoLabel(
                            "Dosyalar: Download/KONSEY · Canlı: Download/KONSEY/Canlı/<Kanal> · Sesler: Music/KONSEY",
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveJobCard(job: DownloadJob) {
    val c = K.c
    val running = job.status == JobStatus.RUNNING
    val queued = job.status == JobStatus.QUEUED
    Card(border = if (running) BorderStroke(1.dp, c.border) else null) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Thumb(job.thumbnail, 72.dp, 44.dp, fallbackIcon = if (job.quality is QualityChoice.Audio) KIcons.Music else KIcons.Video)
                Column(Modifier.weight(1f)) {
                    Text(job.title, style = KType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            queued -> "SIRADA · ${job.detail}"
                            job.stage.isNotEmpty() -> job.stage
                            else -> job.detail
                        },
                        style = KType.mono.copy(color = if (job.stage.isNotEmpty() || queued) c.warn else c.muted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            if (job.isLive) {
                if (!queued) {
                    KProgressBar(0f, indeterminate = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("● CANLI KAYIT", style = KType.mono.copy(color = c.error, fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
                        Text(listOf(job.liveElapsed, job.liveSize).filter { it.isNotBlank() }.joinToString("  ·  "), style = KType.mono.copy(color = c.bright))
                    }
                    if (job.extras.liveLimitMin > 0) {
                        Text("Süre sınırı: ${job.extras.liveLimitMin} dk", style = KType.mono)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!queued) {
                        io.github.samulvanunu.konsey.ui.components.PrimaryButton(
                            if (job.stopRequested) "KAYDEDİLİYOR…" else "DURDUR VE KAYDET",
                            onClick = { DownloadQueue.stopLive(job.id) },
                            modifier = Modifier.weight(1f),
                            enabled = !job.stopRequested,
                            height = 44.dp,
                        )
                    }
                    OutlineButton(
                        if (queued) "Sıradan çıkar" else "İptal",
                        onClick = { DownloadQueue.cancel(job.id) },
                        modifier = if (queued) Modifier.fillMaxWidth() else Modifier.weight(0.6f),
                        color = c.error,
                        height = 44.dp,
                    )
                }
            } else {
            if (!queued) {
                val indeterminate = job.status == JobStatus.PROCESSING || (running && job.percent <= 0f)
                KProgressBar(job.percent, indeterminate = indeterminate)
                if (!indeterminate) {
                    Row {
                        Text(String.format(Locale.US, "%.1f%%", job.percent), style = KType.mono.copy(color = c.bright), modifier = Modifier.weight(1f))
                        Text(job.speed, style = KType.mono.copy(color = c.text), modifier = Modifier.weight(1f))
                        Text(if (job.eta.isNotEmpty()) "Kalan ${job.eta}" else "", style = KType.mono.copy(color = c.text))
                    }
                }
            }
            OutlineButton(
                if (queued) "Sıradan çıkar" else "İptal",
                onClick = { DownloadQueue.cancel(job.id) },
                modifier = Modifier.fillMaxWidth(),
                color = c.error,
                icon = KIcons.Close,
                height = 44.dp,
            )
            }
        }
    }
}
