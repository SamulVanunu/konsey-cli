import { ansi, THEMES, createPainter, renderBanner } from './themes.mjs';
import {
  CONFIG_PATH,
  FILENAME_TEMPLATES,
  DIRECTORY_PRESETS,
  BROWSER_COOKIE_SOURCES,
  loadConfig,
  appendHistory,
  expandTilde,
} from './config.mjs';
import {
  isLikelyUrl,
  extractUrlsFromText,
  readUrlsFromBatchFile,
  readClipboardUrl,
} from './clipboard.mjs';
import { createUI } from './ui.mjs';
import {
  checkSystemTools,
  updateYtdlpBinary,
  formatDuration,
  parseClipRange,
  probeUrl,
  fetchSingleVideoInfo,
  buildQualityChoices,
  buildResolutionFormatSelector,
  buildDownloadArgs,
  executeDownload,
} from './ytdlp.mjs';
import { openSettingsMenu, openHistoryMenu } from './menus.mjs';

export function parseCliArgs(argv) {
  const flags = {
    urls: [],
    audioOnly: false,
    audioFormat: null,
    qualityHeight: null,
    clip: null,
    outputDir: null,
    templateId: null,
    cookiesBrowser: null,
    cookiesFile: null,
    subs: false,
    subLangs: null,
    thumbnail: false,
    batchFile: null,
    playlistItems: null,
    theme: null,
    openConfig: false,
    openHistory: false,
    updateYtdlp: false,
    quickBest: false,
    help: false,
    version: false,
  };

  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (a === '-h' || a === '--help') flags.help = true;
    else if (a === '-v' || a === '--version') flags.version = true;
    else if (a === '-u' || a === '--update') flags.updateYtdlp = true;
    else if (a === '--items' || a === '--playlist-items') {
      flags.playlistItems = argv[++i] || null;
    }
    else if (a === '-a' || a === '--audio') {
      flags.audioOnly = true;
      if (argv[i + 1] && /^(mp3|m4a|opus|wav|flac)$/i.test(argv[i + 1])) {
        flags.audioFormat = argv[++i].toLowerCase();
      }
    } else if (a === '-q' || a === '--quality') {
      const val = argv[++i] || '';
      const num = Number.parseInt(val.replace(/p$/i, ''), 10);
      if (!Number.isNaN(num)) flags.qualityHeight = num;
    } else if (a === '-c' || a === '--clip') {
      flags.clip = argv[++i] || null;
    } else if (a === '-o' || a === '--dir' || a === '--output') {
      flags.outputDir = argv[++i] || null;
    } else if (a === '-t' || a === '--template') {
      flags.templateId = argv[++i] || null;
    } else if (a === '--cookies') {
      flags.cookiesBrowser = argv[++i] || null;
    } else if (a === '--cookies-file') {
      flags.cookiesFile = argv[++i] || null;
    } else if (a === '-s' || a === '--subs') {
      flags.subs = true;
      if (argv[i + 1] && !argv[i + 1].startsWith('-')) {
        flags.subLangs = argv[++i];
      }
    } else if (a === '--thumb' || a === '--thumbnail') {
      flags.thumbnail = true;
    } else if (a === '-b' || a === '--batch') {
      flags.batchFile = argv[++i] || null;
    } else if (a === '--theme') {
      flags.theme = argv[++i] || null;
    } else if (a === '--config' || a === '--settings') {
      flags.openConfig = true;
    } else if (a === '--history') {
      flags.openHistory = true;
    } else if (a === '-y' || a === '--yes' || a === '--best') {
      flags.quickBest = true;
    } else if (!a.startsWith('-')) {
      // Tasarım paftasındaki "$ konsey download <url>" alt komut desteğini sağla
      if ((a === 'download' || a === 'dl' || a === 'indir') && flags.urls.length === 0) {
        continue;
      }
      if (a === 'config' || a === 'ayarlar') {
        flags.openConfig = true;
        continue;
      }
      if (a === 'history' || a === 'gecmis') {
        flags.openHistory = true;
        continue;
      }
      flags.urls.push(a);
    }
  }

  return flags;
}

function printHelp(painter) {
  const p = painter;
  console.log(`
${p.bold(p.primary('KONSEY — VADİ DOWNLOAD'))} ${p.secondary('// CLI OPERASYONU')}

${p.bold('KULLANIM:')}
  ${p.primary('konsey')}                          İnteraktif Konsey menüsünü açar (panodaki linki yakalar)
  ${p.primary('konsey download <url>')}           Hedef bağlantıda indirme operasyonunu başlatır
  ${p.primary('konsey <url>')}                    Doğrudan bağlantı analizi / çözünürlük / kesit seçimi
  ${p.primary('kv <url>')}                        Hızlı Vadi kısayol komutuyla çalıştırır

${p.bold('OPERASYON BAYRAKLARI (FLAGS):')}
  ${p.secondary('-y, --best')}                     Soru sormadan en yüksek kalitede anında indirir
  ${p.secondary('-a, --audio [mp3|m4a|wav]')}      Doğrudan ses olarak indirir (varsayılan: mp3)
  ${p.secondary('-q, --quality <1080|720|480>')}   Belirtilen çözünürlükte indirir (dikey Shorts uyumlu)
  ${p.secondary('-c, --clip <01:20-02:45>')}       Sadece belirtilen zaman aralığını (kesiti) kırparak indirir
  ${p.secondary('-o, --dir <klasör>')}             Hedef indirme klasörünü belirler (örn. ~/Videos)
  ${p.secondary('-t, --template <şablon>')}        Şablon: clean | channel_folder | dated | channel_dated | playlist_indexed
  ${p.secondary('-s, --subs [tr,en]')}             Altyazıları (ve otomatik çeviriyi) SRT olarak indirir
  ${p.secondary('--thumb')}                        Yüksek çözünürlüklü kapak görselini (PNG) kaydeder
  ${p.secondary('--cookies <firefox|chrome|..>')}  Tarayıcı çerezlerini kullanır (üye girişi / yaş sınırı için)
  ${p.secondary('--items <1,3,5-8>')}              Playlist içinde sadece belirtilen sıradaki videoları indirir
  ${p.secondary('-b, --batch <links.txt>')}        Metin dosyasındaki tüm URL’leri sırayla indirir
  ${p.secondary('--theme <tema>')}                 Tema: ${Object.keys(THEMES).join(' | ')}
  ${p.secondary('--history')}                      Operasyon (indirme) geçmişini açar
  ${p.secondary('--config')}                       Kalıcı Konsey ayarları & tema özelleştirme menüsünü açar
  ${p.secondary('-u, --update')}                   yt-dlp çekirdek motorunu en güncel sürüme yükseltir
  ${p.secondary('-h, --help')}                     Bu yardım ekranını gösterir

${p.bold('ÖRNEKLER:')}
  ${p.muted('konsey download https://www.youtube.com/watch?v=UqRJeqQxE8w')}
  ${p.muted('kv https://www.youtube.com/watch?v=UqRJeqQxE8w --clip 00:30-01:15 -q 1080')}
  ${p.muted('konsey https://x.com/user/status/123456 -y -o ~/Videos')}
  ${p.muted('kv https://www.youtube.com/shorts/wfjV9t7Pp64 -a mp3')}
`);
}

async function configureExtrasInteractive(videoInfo, config, ui, initialExtras = {}) {
  let clipInfo = initialExtras.clipInfo || null;
  let outputDir = initialExtras.outputDir || config.downloadDir;
  let templateId = initialExtras.templateId || config.filenameTemplateId;
  const extras = {
    downloadSubs: Boolean(initialExtras.downloadSubs),
    subLangs: initialExtras.subLangs || config.subtitleLangs,
    embedSubs: false,
    saveThumbnail: Boolean(initialExtras.saveThumbnail),
    cookiesFromBrowser: initialExtras.cookiesFromBrowser || config.cookiesFromBrowser,
    cookiesFilePath: initialExtras.cookiesFilePath || config.cookiesFilePath,
    sponsorBlock: config.sponsorBlockRemove,
  };

  const customizeMode = await ui.select({
    message: 'İndirme Seçenekleri',
    options: [
      {
        value: 'start_now',
        label: '🚀 Hemen İndir',
        hint: `${outputDir} • Şablon: ${templateId}${clipInfo ? ` • Kesit: ${clipInfo.display}` : ''}`,
      },
      {
        value: 'clip',
        label: '✂️  Zaman Aralığı Kırp (Kesit İndir)',
        hint: clipInfo ? clipInfo.display : 'Örn: sadece 01:20 - 02:45 arası',
      },
      {
        value: 'customize_all',
        label: '🛠️  Gelişmiş Özelleştirme (Klasör, Şablon, Altyazı, Kapak, Çerez)',
        hint: 'Bu indirme için özel ayar seç',
      },
    ],
  });

  if (customizeMode === 'clip' || customizeMode === 'customize_all') {
    if (customizeMode === 'clip' || (await ui.confirm({ message: 'Zaman aralığı (kesit) kırpmak ister misiniz?', initialValue: Boolean(clipInfo) }))) {
      // Eğer videoda bölümler (chapters) varsa isterse bölümden seçsin, isterse manuel yazsın
      let selectedChapterClip = null;
      if (videoInfo?.chapters?.length > 0) {
        const chPick = await ui.select({
          message: 'Videoda bölümler (chapters) bulundu. Nasıl kesit belirlemek istersiniz?',
          options: [
            { value: '__manual__', label: '⌨️  Manuel Zaman Aralığı Yaz (örn. 01:20-02:45)' },
            ...videoInfo.chapters.map((ch) => {
              const st = formatDuration(ch.start_time);
              const en = formatDuration(ch.end_time);
              return {
                value: `${st}-${en}`,
                label: `📑 ${ch.title || 'Bölüm'}`,
                hint: `${st} → ${en}`,
              };
            }),
          ],
        });
        if (chPick !== '__manual__') {
          selectedChapterClip = parseClipRange(chPick);
        }
      }

      if (selectedChapterClip) {
        clipInfo = selectedChapterClip;
      } else {
        const rawRange = await ui.text({
          message: 'Zaman aralığını girin (Başlangıç-Bitiş)',
          placeholder: '01:20-02:45 veya 00:45-end',
          defaultValue: '',
          validate: (val) => {
            if (!val) return null;
            const parsed = parseClipRange(val);
            return parsed?.error || null;
          },
        });
        if (rawRange) {
          clipInfo = parseClipRange(rawRange);
        }
      }
    }
  }

  if (customizeMode === 'customize_all') {
    const selectedAddons = await ui.multiselect({
      message: 'Bu indirmeye eklenecek ekstra özellikleri seçin (Boşluk ile işaretle)',
      initialValues: [
        extras.downloadSubs && 'subs',
        extras.saveThumbnail && 'thumb',
        extras.sponsorBlock && 'sponsorblock',
      ].filter(Boolean),
      options: [
        {
          value: 'subs',
          label: `💬 Altyazı / Otomatik Çeviri İndir (.srt — ${extras.subLangs})`,
          hint: videoInfo?.hasSubtitles ? 'Altyazı mevcut' : 'Varsa indirir',
        },
        {
          value: 'embed_subs',
          label: '🎞️  Altyazıyı MP4 Videonun İçine Göm (Soft-sub)',
        },
        {
          value: 'thumb',
          label: '🖼️  Kapak Görselini (Thumbnail) Ayrıca PNG Olarak Kaydet',
        },
        {
          value: 'sponsorblock',
          label: '⏭️  SponsorBlock ile Sponsorlu Bölümleri Atla',
        },
        {
          value: 'change_dir',
          label: `📁 İndirme Klasörünü Değiştir (Şu an: ${outputDir})`,
        },
        {
          value: 'change_tpl',
          label: `🏷️  Dosya Adı / Klasörleme Şablonunu Değiştir (Şu an: ${templateId})`,
        },
        {
          value: 'change_cookies',
          label: `🍪 Tarayıcı Çerezi Seç (Şu an: ${extras.cookiesFromBrowser})`,
        },
      ],
    });

    extras.downloadSubs = selectedAddons.includes('subs') || selectedAddons.includes('embed_subs');
    extras.embedSubs = selectedAddons.includes('embed_subs');
    extras.saveThumbnail = selectedAddons.includes('thumb');
    extras.sponsorBlock = selectedAddons.includes('sponsorblock');

    if (extras.downloadSubs) {
      extras.subLangs = await ui.text({
        message: 'İndirilecek altyazı dil kodları',
        defaultValue: extras.subLangs || 'tr,en',
      });
    }

    if (selectedAddons.includes('change_dir')) {
      const dirPick = await ui.select({
        message: 'Hedef klasörü seçin',
        options: [
          ...DIRECTORY_PRESETS.map((d) => ({ value: d.path, label: d.label })),
          { value: '__custom__', label: '✏️  Özel Klasör Yolu Yaz...' },
        ],
      });
      outputDir =
        dirPick === '__custom__'
          ? expandTilde(await ui.text({ message: 'Klasör yolu', defaultValue: outputDir }))
          : dirPick;
    }

    if (selectedAddons.includes('change_tpl')) {
      templateId = await ui.select({
        message: 'Dosya adı ve klasörleme şablonu',
        options: Object.values(FILENAME_TEMPLATES).map((t) => ({
          value: t.id,
          label: t.label,
        })),
      });
    }

    if (selectedAddons.includes('change_cookies')) {
      extras.cookiesFromBrowser = await ui.select({
        message: 'Hangi tarayıcının oturum çerezleri kullanılsın?',
        options: BROWSER_COOKIE_SOURCES.map((b) => ({
          value: b.id,
          label: b.label,
        })),
      });
    }
  }

  return { clipInfo, outputDir, templateId, extras };
}

async function runDownloadJob({
  url,
  title,
  uploader,
  config,
  ui,
  painter,
  qualityChoice,
  outputDir,
  templateId,
  clipInfo,
  extras,
  playlistItems = null,
}) {
  const { args, resolvedDir } = buildDownloadArgs({
    url,
    config,
    qualityChoice,
    outputDir,
    templateId,
    clipInfo,
    extras,
    playlistItems,
  });

  let stageLabel = clipInfo ? `Kesit (${clipInfo.display})` : qualityChoice.label;
  process.stdout.write(`${painter.muted('│')}\n`);
  if (process.stdout.isTTY) {
    process.stdout.write(`${painter.muted('│')}  ${painter.secondary('⏳')} ${painter.muted(`${stageLabel} başlatılıyor...`)}`);
  }

  const { savedFiles, warnings } = await executeDownload(args, {
    onProgress: (prog) => {
      ui.renderProgressBar({
        ...prog,
        label: stageLabel,
      });
    },
    onStage: (st) => {
      stageLabel = st;
    },
  });

  if (process.stdout.isTTY) {
    process.stdout.write(ansi.clearLine);
  }

  if (warnings && warnings.length > 0) {
    for (const w of warnings) {
      ui.logWarn(painter.muted(`Kısmi uyarı: ${w.replace(/^ERROR:\s*/, '')}`));
    }
  }

  const finalFile = savedFiles[savedFiles.length - 1] || resolvedDir;
  ui.logSuccess(`${painter.bold('Operasyon tamamlandı:')} ${painter.primary(finalFile)}`);

  appendHistory(
    {
      title,
      uploader,
      url,
      mode: qualityChoice.mode,
      quality: qualityChoice.label,
      clipRange: clipInfo?.display || null,
      outputDir: resolvedDir,
      filePath: finalFile,
    },
    config.maxHistoryItems
  );

  return finalFile;
}

async function handleSingleOrPlaylistUrl(url, config, flags, ui, painter) {
  const runtimeCookieOverrides = {
    cookiesFromBrowser: flags.cookiesBrowser || config.cookiesFromBrowser,
    cookiesFilePath: flags.cookiesFile || config.cookiesFilePath,
  };

  let clipInfo = null;
  if (flags.clip) {
    clipInfo = parseClipRange(flags.clip);
    if (clipInfo?.error) {
      ui.logError(clipInfo.error);
      return;
    }
  }

  const sp = ui.spinner('Medya bilgileri ve mevcut kaliteler çözümleniyor...');
  sp.start();

  let probed;
  try {
    probed = await probeUrl(url, config, runtimeCookieOverrides);
    sp.stop(
      probed.isPlaylist
        ? `Playlist bulundu: ${painter.bold(probed.title)} (${probed.entries.length} video)`
        : `${painter.bold(probed.title)} ${painter.muted(`• ${probed.uploader || probed.extractor} • ${formatDuration(probed.duration)}`)}`
    );
  } catch (err) {
    sp.stop('Medya bilgileri alınamadı', false);
    ui.logError(err.message);
    if (runtimeCookieOverrides.cookiesFromBrowser === 'none' && !runtimeCookieOverrides.cookiesFilePath) {
      ui.logInfo(
        `İpucu: Üye girişi veya yaş sınırı gerektiren bir içerikse ${painter.accent('--cookies firefox')} (veya chrome/brave) bayrağını kullanabilir ya da Ayarlar'dan çerez açabilirsiniz.`
      );
    }
    return;
  }

  // PLAYLIST AKIŞI
  if (probed.isPlaylist) {
    const fastPlaylist =
      flags.quickBest || flags.audioOnly || Boolean(flags.qualityHeight) || Boolean(flags.playlistItems) || !process.stdin.isTTY;

    let playlistItemsSpec = flags.playlistItems;
    let itemCountLabel = `${probed.entries.length} öğe`;

    if (!fastPlaylist) {
      const plAction = await ui.select({
        message: `Bu bağlantı bir oynatma listesi (${probed.entries.length} öğe). Ne yapmak istersiniz?`,
        options: [
          { value: 'pick', label: '☑️  Listeden İstediğim Videoları Seçerek İndir' },
          { value: 'all', label: `📥 Tüm Listeyi İndir (${probed.entries.length} video)` },
          { value: 'first', label: '1️⃣  Sadece İlk / Aktif Videoyu İndir' },
        ],
      });

      if (plAction === 'first') {
        const firstUrl = probed.entries[0]?.url || url;
        return handleSingleVideo(firstUrl, null, config, flags, ui, painter, runtimeCookieOverrides, clipInfo);
      }

      let selectedIndices = probed.entries.map((e) => e.index);
      if (plAction === 'pick') {
        selectedIndices = await ui.multiselect({
          message: 'İndirilecek videoları seçin',
          required: true,
          maxVisible: 12,
          initialValues: [],
          options: probed.entries.map((e) => ({
            value: e.index,
            label: `${String(e.index).padStart(2, '0')}. ${e.title}`,
            hint: e.duration ? formatDuration(e.duration) : '',
          })),
        });
      }
      playlistItemsSpec = selectedIndices.join(',');
      itemCountLabel = `${selectedIndices.length} öğe`;
    } else if (playlistItemsSpec) {
      itemCountLabel = `Seçili: ${playlistItemsSpec}`;
    } else {
      playlistItemsSpec = probed.entries.map((e) => e.index).join(',');
    }

    let plQuality;
    if (flags.audioOnly) {
      const fmt = flags.audioFormat || config.defaultAudioFormat || 'mp3';
      plQuality = { mode: 'audio', audioFormat: fmt, label: `Sadece Ses (${fmt.toUpperCase()})` };
    } else if (flags.qualityHeight) {
      plQuality = {
        mode: 'video',
        height: flags.qualityHeight,
        formatSelector: buildResolutionFormatSelector(flags.qualityHeight),
        label: `${flags.qualityHeight}p`,
      };
    } else if (fastPlaylist) {
      plQuality = { mode: 'video', formatSelector: 'bestvideo+bestaudio/best', label: 'En Yüksek Kalite (MP4)' };
    } else {
      plQuality = await ui.select({
        message: `Seçilen videolar (${itemCountLabel}) hangi formatta indirilsin?`,
        options: [
          {
            value: { mode: 'video', formatSelector: 'bestvideo+bestaudio/best', label: 'En Yüksek Kalite (MP4)' },
            label: '🎬 En Yüksek Kalite (MP4)',
          },
          {
            value: {
              mode: 'video',
              height: 1080,
              formatSelector: buildResolutionFormatSelector(1080),
              label: '1080p Full HD (MP4)',
            },
            label: '📺 1080p Full HD (MP4)',
          },
          {
            value: {
              mode: 'video',
              height: 720,
              formatSelector: buildResolutionFormatSelector(720),
              label: '720p HD (MP4)',
            },
            label: '📺 720p HD (MP4)',
          },
          {
            value: { mode: 'audio', audioFormat: 'mp3', label: 'Sadece Ses (MP3)' },
            label: '🎵 Sadece Ses — MP3',
          },
        ],
      });
    }

    const defaultTpl =
      flags.templateId ||
      (config.filenameTemplateId === 'clean' ? 'playlist_indexed' : config.filenameTemplateId);

    await runDownloadJob({
      url,
      title: `${probed.title} (${itemCountLabel})`,
      uploader: probed.uploader,
      config,
      ui,
      painter,
      qualityChoice: plQuality,
      outputDir: flags.outputDir || config.downloadDir,
      templateId: defaultTpl,
      clipInfo,
      extras: {
        ...runtimeCookieOverrides,
        downloadSubs: flags.subs,
        subLangs: flags.subLangs || config.subtitleLangs,
        saveThumbnail: flags.thumbnail,
        allowPlaylist: true,
      },
      playlistItems: playlistItemsSpec,
    });
    return;
  }

  // TEKİL VİDEO AKIŞI
  return handleSingleVideo(url, probed, config, flags, ui, painter, runtimeCookieOverrides, clipInfo);
}

async function handleSingleVideo(url, preloadedInfo, config, flags, ui, painter, runtimeCookieOverrides, clipInfo) {
  let info = preloadedInfo;
  if (!info) {
    const sp = ui.spinner('Video formatları çözümleniyor...');
    sp.start();
    info = await fetchSingleVideoInfo(url, config, runtimeCookieOverrides);
    sp.stop(`${painter.bold(info.title)} ${painter.muted(`• ${formatDuration(info.duration)}`)}`);
  }

  const fastNonInteractive =
    flags.quickBest || flags.audioOnly || Boolean(flags.qualityHeight);

  let qualityChoice;
  if (flags.audioOnly) {
    const fmt = flags.audioFormat || config.defaultAudioFormat || 'mp3';
    qualityChoice = { mode: 'audio', audioFormat: fmt, label: `Sadece Ses (${fmt.toUpperCase()})` };
  } else if (flags.qualityHeight) {
    qualityChoice = {
      mode: 'video',
      height: flags.qualityHeight,
      formatSelector: buildResolutionFormatSelector(flags.qualityHeight),
      label: `${flags.qualityHeight}p`,
    };
  } else if (flags.quickBest) {
    qualityChoice = {
      mode: 'video',
      formatSelector: 'bestvideo+bestaudio/best',
      label: 'En Yüksek Kalite',
    };
  } else {
    const choices = buildQualityChoices(info);
    qualityChoice = await ui.select({
      message: 'Çözünürlük veya Ses Formatı Seçin',
      maxVisible: 10,
      options: choices,
    });
  }

  let jobOptions = {
    clipInfo,
    outputDir:
      flags.outputDir ||
      (qualityChoice.mode === 'audio' && config.separateAudioDir ? config.audioDir : config.downloadDir),
    templateId: flags.templateId || config.filenameTemplateId,
    extras: {
      ...runtimeCookieOverrides,
      downloadSubs: flags.subs,
      subLangs: flags.subLangs || config.subtitleLangs,
      saveThumbnail: flags.thumbnail,
      sponsorBlock: config.sponsorBlockRemove,
    },
  };

  if (!fastNonInteractive && qualityChoice.mode !== 'thumbnail_only') {
    jobOptions = await configureExtrasInteractive(info, config, ui, {
      ...jobOptions.extras,
      clipInfo: jobOptions.clipInfo,
      outputDir: jobOptions.outputDir,
      templateId: jobOptions.templateId,
    });
  }

  await runDownloadJob({
    url,
    title: info.title,
    uploader: info.uploader,
    config,
    ui,
    painter,
    qualityChoice,
    outputDir: jobOptions.outputDir,
    templateId: jobOptions.templateId,
    clipInfo: jobOptions.clipInfo,
    extras: jobOptions.extras,
  });
}

async function handleBatchMode(urls, config, flags, ui, painter) {
  if (!urls.length) {
    ui.logWarn('İndirilecek geçerli bir URL bulunamadı.');
    return;
  }

  ui.logInfo(`Toplam ${painter.bold(String(urls.length))} bağlantı sıraya alındı.`);

  let batchQuality;
  if (flags.audioOnly) {
    const fmt = flags.audioFormat || 'mp3';
    batchQuality = { mode: 'audio', audioFormat: fmt, label: `Ses (${fmt.toUpperCase()})` };
  } else if (flags.quickBest || flags.qualityHeight) {
    const h = flags.qualityHeight;
    batchQuality = h
      ? {
          mode: 'video',
          height: h,
          formatSelector: buildResolutionFormatSelector(h),
          label: `${h}p`,
        }
      : { mode: 'video', formatSelector: 'bestvideo+bestaudio/best', label: 'En Yüksek Kalite' };
  } else {
    batchQuality = await ui.select({
      message: `Toplu indirme (${urls.length} link) için ortak kalite seçin`,
      options: [
        {
          value: { mode: 'video', formatSelector: 'bestvideo+bestaudio/best', label: 'En Yüksek Kalite (MP4)' },
          label: '🎬 En Yüksek Kalite (MP4)',
        },
        {
          value: {
            mode: 'video',
            height: 1080,
            formatSelector: buildResolutionFormatSelector(1080),
            label: '1080p Full HD',
          },
          label: '📺 1080p Full HD (MP4)',
        },
        {
          value: {
            mode: 'video',
            height: 720,
            formatSelector: buildResolutionFormatSelector(720),
            label: '720p HD',
          },
          label: '📺 720p HD (MP4)',
        },
        {
          value: { mode: 'audio', audioFormat: 'mp3', label: 'Sadece Ses (MP3)' },
          label: '🎵 Sadece Ses — MP3',
        },
      ],
    });
  }

  let okCount = 0;
  for (let i = 0; i < urls.length; i++) {
    const u = urls[i];
    ui.note(`Toplu İndirme [${i + 1}/${urls.length}]`, u);
    try {
      await runDownloadJob({
        url: u,
        title: `Toplu Öğe #${i + 1}`,
        uploader: '',
        config,
        ui,
        painter,
        qualityChoice: batchQuality,
        outputDir: flags.outputDir || config.downloadDir,
        templateId: flags.templateId || config.filenameTemplateId,
        clipInfo: null,
        extras: {
          cookiesFromBrowser: flags.cookiesBrowser || config.cookiesFromBrowser,
          cookiesFilePath: flags.cookiesFile || config.cookiesFilePath,
          downloadSubs: flags.subs,
          subLangs: flags.subLangs || config.subtitleLangs,
          saveThumbnail: flags.thumbnail,
        },
      });
      okCount++;
    } catch (err) {
      ui.logError(`Hata (${u}): ${err.message}`);
    }
  }

  ui.logInfo(`Toplu işlem özeti: ${painter.bold(`${okCount}/${urls.length}`)} başarılı.`);
}

export async function main(argv) {
  let config = loadConfig();
  const flags = parseCliArgs(argv);

  if (flags.theme && THEMES[flags.theme]) {
    config = { ...config, theme: flags.theme };
  }

  let painter = createPainter(config.theme);

  if (flags.version) {
    console.log('konsey v1.0.0-release // Vadi Download');
    return;
  }

  if (flags.help) {
    console.log(renderBanner(config));
    printHelp(painter);
    return;
  }

  const tools = checkSystemTools();
  if (!tools.ytdlp) {
    console.error(painter.error('[HATA] Sistemde `yt-dlp` bulunamadı. Lütfen `pipx install yt-dlp` veya paket yöneticinizle kurun.'));
    process.exit(1);
  }

  console.log('\n' + renderBanner(config) + '\n');
  let ui = createUI(painter);
  ui.intro(
    `Konsey ağına bağlanıldı. Operasyon başlatıldı... ${painter.muted(`(yt-dlp ${tools.ytdlp}${tools.ffmpeg ? ' • ffmpeg aktif' : ''})`)}`
  );

  if (!tools.ffmpeg) {
    ui.logWarn('ffmpeg bulunamadı: yüksek çözünürlük birleştirme ve zaman kırpma işlemleri kısıtlı çalışabilir.');
  }

  if (flags.updateYtdlp) {
    const sp = ui.spinner('yt-dlp en güncel sürüme yükseltiliyor...');
    sp.start();
    try {
      await updateYtdlpBinary();
      const updated = checkSystemTools();
      sp.stop(`yt-dlp güncellendi: ${painter.bold(updated.ytdlp || 'güncel')}`);
    } catch (err) {
      sp.stop('yt-dlp güncellenemedi', false);
      ui.logError(err.message);
    }
    ui.outro('Tamamlandı.');
    return;
  }

  // Doğrudan --config veya --history ile açıldıysa
  if (flags.openConfig) {
    config = await openSettingsMenu(config, ui, painter);
    ui.outro('Görüşmek üzere!');
    return;
  }

  if (flags.openHistory) {
    const pickedUrl = await openHistoryMenu(ui, painter);
    if (pickedUrl) {
      await handleSingleOrPlaylistUrl(pickedUrl, config, flags, ui, painter);
    }
    ui.outro('İşlem tamamlandı.');
    return;
  }

  // --batch <dosya> verildi ise
  if (flags.batchFile) {
    const batchUrls = readUrlsFromBatchFile(expandTilde(flags.batchFile));
    await handleBatchMode(batchUrls, config, flags, ui, painter);
    ui.outro('Toplu indirme tamamlandı!');
    return;
  }

  // Komut satırından 1 veya daha fazla URL verildiyse
  if (flags.urls.length > 1) {
    await handleBatchMode(flags.urls, config, flags, ui, painter);
    ui.outro('Toplu indirme tamamlandı!');
    return;
  }

  if (flags.urls.length === 1) {
    await handleSingleOrPlaylistUrl(flags.urls[0], config, flags, ui, painter);
    ui.outro('Operasyon başarıyla sonlandırıldı.');
    return;
  }

  // İNTERAKTİF ANA DÖNGÜ (Argümansız çalıştırıldığında)
  while (true) {
    const clipUrl = config.clipboardAutoDetect ? readClipboardUrl() : null;
    const mainOptions = [];

    if (clipUrl) {
      const shortClip = clipUrl.length > 56 ? clipUrl.slice(0, 53) + '...' : clipUrl;
      mainOptions.push({
        value: 'paste_clipboard',
        label: `📋 Panodaki Bağlantıyı İndir`,
        hint: shortClip,
      });
    }

    mainOptions.push(
      { value: 'enter_url', label: '🔗 Video / Ses / Playlist Bağlantısı Yapıştır' },
      { value: 'batch', label: '📚 Toplu İndirme (Çoklu Link veya .txt Dosyası)' },
      { value: 'history', label: '🕘 İndirme Geçmişi (Görüntüle / Tekrar İndir)' },
      {
        value: 'settings',
        label: '🎨 Ayarlar & Özelleştirme (Tema, Klasör, Şablon, Çerezler)',
        hint: CONFIG_PATH,
      },
      { value: 'quit', label: '🚪 Çıkış' }
    );

    const action = await ui.select({
      message: 'Ne yapmak istersiniz?',
      options: mainOptions,
    });

    if (action === 'quit') {
      ui.outro('Görüşmek üzere!');
      break;
    }

    if (action === 'paste_clipboard' && clipUrl) {
      await handleSingleOrPlaylistUrl(clipUrl, config, flags, ui, painter);
    } else if (action === 'enter_url') {
      const inputUrl = await ui.text({
        message: 'Medya veya Playlist URL’sini yapıştırın',
        placeholder: 'https://youtu.be/... veya https://x.com/...',
        defaultValue: clipUrl || '',
        validate: (v) => (!isLikelyUrl(v) ? 'Lütfen http:// veya https:// ile başlayan geçerli bir bağlantı girin.' : null),
      });
      await handleSingleOrPlaylistUrl(inputUrl, config, flags, ui, painter);
    } else if (action === 'batch') {
      const mode = await ui.select({
        message: 'Toplu bağlantıları nasıl vermek istersiniz?',
        options: [
          { value: 'inline', label: '⌨️  Boşluk veya Virgülle Ayrılmış Birden Fazla Link Yapıştır' },
          { value: 'file', label: '📄 Bir .txt Dosyasından Oku (Her satırda bir URL)' },
        ],
      });
      if (mode === 'inline') {
        const raw = await ui.text({
          message: 'Bağlantıları yapıştırın',
          placeholder: 'https://youtu.be/111 https://youtu.be/222',
        });
        const urls = extractUrlsFromText(raw.replace(/,/g, '\n'));
        await handleBatchMode(urls, config, flags, ui, painter);
      } else {
        const fp = await ui.text({
          message: 'Metin dosyasının yolu',
          placeholder: '~/links.txt',
        });
        try {
          const urls = readUrlsFromBatchFile(expandTilde(fp));
          await handleBatchMode(urls, config, flags, ui, painter);
        } catch (err) {
          ui.logError(err.message);
        }
      }
    } else if (action === 'history') {
      const pickedUrl = await openHistoryMenu(ui, painter);
      if (pickedUrl) {
        await handleSingleOrPlaylistUrl(pickedUrl, config, flags, ui, painter);
      }
    } else if (action === 'settings') {
      config = await openSettingsMenu(config, ui, painter);
      painter = createPainter(config.theme);
      ui = createUI(painter);
    }

    const again = await ui.confirm({
      message: 'Başka bir işlem yapmak ister misiniz?',
      initialValue: false,
    });
    if (!again) {
      ui.outro('İyi seyirler / dinlemeler!');
      break;
    }
  }
}
