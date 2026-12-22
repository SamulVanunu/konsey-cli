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
import io.github.samulvanunu.konsey.core.AppIcons
import io.github.samulvanunu.konsey.core.BackgroundHelp
import io.github.samulvanunu.konsey.download.WatchWorker
import io.github.samulvanunu.konsey.core.AppUpdater
import io.github.samulvanunu.konsey.core.FilenameTemplates
import io.github.samulvanunu.konsey.core.Storage
import io.github.samulvanunu.konsey.ui.MainViewModel
import io.github.samulvanunu.konsey.ui.components.Card
import io.github.samulvanunu.konsey.ui.components.KIcons
import io.github.samulvanunu.konsey.ui.components.KType
import io.github.samulvanunu.konsey.ui.components.MonoLabel
import io.github.samulvanunu.konsey.ui.components.Pill
import io.github.samulvanunu.konsey.ui.components.ToggleRow
import io.github.samulvanunu.konsey.ui.theme.K
import io.github.samulvanunu.konsey.ui.theme.KonseyFonts
import io.github.samulvanunu.konsey.ui.theme.Palettes

@Composable
fun SettingsScreen(vm: MainViewModel, onLogin: (String) -> Unit, onLogs: () -> Unit = {}) {
    val c = K.c
    val context = LocalContext.current
    val s by Storage.settings.collectAsStateWithLifecycle()
    val engine by vm.engine.collectAsStateWithLifecycle()
    val updating by vm.updating.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        vm.refreshEngineVersion()
        Storage.refreshLoginStatus() // "Bağlı" durumu gerçek oturum çerezine göre
    }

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
            MonoLabel("GÖRÜNÜM")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("dark" to "Koyu", "light" to "Açık", "system" to "Sistem").forEach { (id, label) ->
                    io.github.samulvanunu.konsey.ui.components.Pill(
                        label, s.appearance == id,
                        onClick = { Storage.updateSettings { it.copy(appearance = id) } },
                    )
                }
            }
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
                                .border(if (sel) 2.dp else 1.dp, if (sel) c.accentText else c.surface2, RoundedCornerShape(12.dp))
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

        // Uygulama ikonu
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MonoLabel("UYGULAMA İKONU")
            var currentIcon by remember { mutableStateOf(AppIcons.current(context)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppIcons.all.forEach { icon ->
                    val sel = icon.id == currentIcon
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .selectable(sel, role = Role.RadioButton) {
                                if (!sel) {
                                    AppIcons.set(context, icon.id)
                                    currentIcon = icon.id
                                    vm.toast("İkon değişti. Ana ekranda görünmesi birkaç saniye sürebilir.")
                                }
                            }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (icon.id == "d") Brush.linearGradient(listOf(Color(0xFFC8191C), Color(0xFF5E0707)))
                                    else androidx.compose.ui.graphics.SolidColor(Color(0xFF0A0A0C))
                                )
                                .border(if (sel) 2.dp else 1.dp, if (sel) c.accentText else c.surface2, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(icon.fg),
                                contentDescription = icon.label,
                                modifier = Modifier.size(if (icon.id == "classic") 62.dp else 78.dp),
                            )
                        }
                        Text(icon.label, style = KType.body.copy(fontSize = 10.sp, color = if (sel) c.bright else c.muted), maxLines = 1)
                    }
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
                        "Hızlı indirme (çoklu bağlantı)", s.fastMode,
                        { on -> Storage.updateSettings { it.copy(fastMode = on) } },
                        subtitle = if (s.fastMode) "Dosya parçalara bölünür, 16 bağlantıyla aynı anda indirilir (aria2c). Sorun çıkarsa kendiliğinden normal indiriciye geçer."
                        else "Normal indirici: parçalı videolarda ${s.fragments} parça aynı anda",
                    )
                    Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Aynı anda indirme", style = KType.body.copy(color = c.bright))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 2, 3).forEach { n ->
                                Pill("$n", s.parallelJobs == n, onClick = { Storage.updateSettings { it.copy(parallelJobs = n) } }, height = 32.dp)
                            }
                        }
                        Text("Toplu indirmede birden çok video aynı anda iner. Yavaş internette 1 seç.", style = KType.bodyMuted)
                    }
                    ToggleRow(
                        "Sadece Wi-Fi'de indir", s.wifiOnly,
                        { on -> Storage.updateSettings { it.copy(wifiOnly = on) } },
                        subtitle = "Mobil veride indirmeler Wi-Fi gelene kadar bekler",
                    )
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
                        "Çerez dosyası (gelişmiş)",
                        if (s.hasCookies) "Eklendi" else "Seçilmedi",
                        if (s.hasCookies) listOf("pick" to "cookies.txt ekle", "clear" to "Tüm oturumları ve çerezleri sil") else listOf("pick" to "cookies.txt seç"),
                        showDivider = false,
                    ) { a ->
                        if (a == "pick") cookiePicker.launch(arrayOf("text/plain", "application/octet-stream", "*/*"))
                        else Storage.clearCookies(context)
                    }
                }
            }
        }

        // Hesaplar (uygulama içi giriş)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MonoLabel("HESAPLAR")
            Text(
                "Instagram, TikTok gibi siteler giriş istediğinde buradan bir kez oturum açın. Şifreniz KONSEY'e iletilmez.",
                style = KType.bodyMuted,
            )
            Card(padding = 14.dp) {
                Column {
                    Storage.loginSites.forEachIndexed { i, site ->
                        val connected = site.id in s.loggedInSites
                        if (connected) {
                            ChoiceRow(
                                site.label,
                                if (site.id in s.rejectedSites) "Yeniden giriş gerekli" else "Bağlı ✓",
                                listOf("relogin" to "Yeniden giriş yap", "logout" to "Çıkış yap"),
                                showDivider = i < Storage.loginSites.lastIndex,
                            ) { a ->
                                if (a == "relogin") onLogin(site.id)
                                else {
                                    Storage.logoutSite(context, site.id)
                                    vm.toast("${site.label} oturumu kapatıldı.")
                                }
                            }
                        } else {
                            ActionRow(site.label, "Giriş yapılmadı", showDivider = i < Storage.loginSites.lastIndex) { onLogin(site.id) }
                        }
                    }
                }
            }
        }

        // Davranış
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MonoLabel("DAVRANIŞ")
            Card(padding = 14.dp) {
                Column {
                    ToggleRow(
                        "Canlı yayın bildirimleri", s.liveNotifications,
                        { on -> Storage.updateSettings { it.copy(liveNotifications = on) } },
                        subtitle = "Canlı listendeki yayın başlayınca / bitince",
                    )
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

        // Motor ayarları
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MonoLabel("ÇEKİRDEK MOTOR")
            Card(padding = 14.dp) {
                Column {
                    ToggleRow(
                        "Otomatik güncelle", s.autoUpdateEngine,
                        { on -> Storage.updateSettings { it.copy(autoUpdateEngine = on) } },
                        subtitle = "Açılışta günde en fazla bir kez",
                    )
                    ToggleRow(
                        "Nightly kanalı", s.nightlyEngine,
                        { on -> Storage.updateSettings { it.copy(nightlyEngine = on) } },
                        subtitle = "Site değişikliklerine (TikTok vb.) daha hızlı düzeltme",
                        showDivider = false,
                    )
                }
            }
        }

        // Motor
        Card(border = BorderStroke(1.dp, c.surface2)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("MOTOR SÜRÜMÜ", style = KType.section)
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

        // Arka plan: bildirimlerin gelmesi için teşhis ve ayarlar
        var bgTick by remember { mutableStateOf(0) }
        val ignoringBattery = remember(bgTick) { BackgroundHelp.isIgnoringBattery(context) }
        val lastRun = remember(bgTick) { Storage.lastWorkerRun() }
        androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
            bgTick++
            onPauseOrDispose { }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MonoLabel("ARKA PLAN")
            Text(
                "Güncelleme ve canlı yayın bildirimleri arka plan denetimiyle gelir (yaklaşık 15 dk'da bir). " +
                    "Aşağıdaki satır uzun süre güncellenmiyorsa telefon bu denetimi durduruyordur.",
                style = KType.bodyMuted.copy(lineHeight = 17.sp),
            )
            Card(padding = 14.dp) {
                Column {
                    ActionRow("Son arka plan denetimi", BackgroundHelp.ago(lastRun), showDivider = true) {
                        WatchWorker.runNow(context)
                        vm.toast("Denetim başlatıldı; birkaç saniye sonra yeniden bak.")
                    }
                    ActionRow(
                        "Pil kısıtlaması",
                        if (ignoringBattery) "Kısıtlama yok ✓" else "Kaldır",
                        showDivider = true,
                    ) { if (!ignoringBattery) BackgroundHelp.requestIgnoreBattery(context) else BackgroundHelp.openAppDetails(context) }
                    if (BackgroundHelp.isXiaomi) {
                        ActionRow("Otomatik başlatma (Xiaomi)", "Aç", showDivider = true) { BackgroundHelp.openAutostart(context) }
                    }
                    ActionRow("Kayıtlar (sorun giderme)", "Aç", showDivider = true) { onLogs() }
                    ActionRow("Bildirim testi", "Gönder", showDivider = false) {
                        if (!BackgroundHelp.testNotification(context)) vm.toast("Bildirimler kapalı görünüyor. Uygulama bilgilerinden açın.")
                    }
                }
            }
        }

        // Ses (ekolayzer)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MonoLabel("SES")
            Card(padding = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { SoundSection() }
            }
        }

        // Uygulama güncellemesi
        val appUpdate by vm.appUpdate.collectAsStateWithLifecycle()
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MonoLabel("UYGULAMA")
            Card(padding = 14.dp) {
                Column {
                    ToggleRow(
                        "Güncellemeleri otomatik denetle", s.autoCheckAppUpdate,
                        { on -> Storage.updateSettings { it.copy(autoCheckAppUpdate = on) } },
                        subtitle = "Yeni sürüm çıkınca bildirim gönderir ve ana ekranda haber verir",
                    )
                    ActionRow(
                        "Sürüm v${AppUpdater.currentVersion}",
                        when (appUpdate) {
                            AppUpdater.State.Checking -> "Denetleniyor…"
                            is AppUpdater.State.Available -> "Yeni sürüm var"
                            is AppUpdater.State.Downloading -> "İndiriliyor…"
                            else -> "Şimdi denetle"
                        },
                        showDivider = false,
                    ) { vm.checkAppUpdate() }
                }
            }
            UpdateCard(vm)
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
private fun ActionRow(title: String, action: String, showDivider: Boolean, onClick: () -> Unit) {
    val c = K.c
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clickable(role = Role.Button, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = KType.body, modifier = Modifier.weight(1f))
            Text(action, style = KType.mono.copy(color = c.accentText))
            Icon(KIcons.Next, null, tint = c.faint, modifier = Modifier.size(16.dp))
        }
        if (showDivider) Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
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
