import {
  THEMES,
  LOGOS,
  createPainter,
  renderBanner,
} from './themes.mjs';
import {
  CONFIG_PATH,
  HISTORY_PATH,
  FILENAME_TEMPLATES,
  DIRECTORY_PRESETS,
  BROWSER_COOKIE_SOURCES,
  saveConfig,
  loadHistory,
  clearHistory,
  expandTilde,
} from './config.mjs';

export async function openSettingsMenu(config, ui, painter) {
  let current = { ...config };
  let p = painter;

  while (true) {
    const choice = await ui.select({
      message: 'Özelleştirme & Kalıcı Ayarlar',
      options: [
        {
          value: 'theme',
          label: '🎨 Renk Teması',
          hint: THEMES[current.theme]?.label || current.theme,
        },
        {
          value: 'logo',
          label: '✨ ASCII Logo Stili & Alt Başlık',
          hint: current.customAsciiLines?.length ? 'Özel ASCII' : current.logoStyle,
        },
        {
          value: 'downloadDir',
          label: '📁 Varsayılan İndirme Klasörü',
          hint: current.downloadDir,
        },
        {
          value: 'filenameTemplate',
          label: '🏷️  Dosya Adı & Klasörleme Şablonu',
          hint: FILENAME_TEMPLATES[current.filenameTemplateId]?.id || current.filenameTemplateId,
        },
        {
          value: 'cookies',
          label: '🍪 Tarayıcı Çerezleri (Üye Girişi / Yaş Kısıtlı)',
          hint: current.cookiesFilePath
            ? `Dosya: ${current.cookiesFilePath}`
            : `Tarayıcı: ${current.cookiesFromBrowser}`,
        },
        {
          value: 'subtitles',
          label: '💬 Varsayılan Altyazı Dilleri',
          hint: `${current.subtitleLangs} (Otomatik çeviri: ${current.autoSubtitles ? 'Açık' : 'Kapalı'})`,
        },
        {
          value: 'toggles',
          label: '⚙️  Ek Davranışlar (Pano okuma, Metadata, SponsorBlock)',
          hint: `Pano: ${current.clipboardAutoDetect ? 'Açık' : 'Kapalı'}`,
        },
        {
          value: 'back',
          label: '⬅️  Kaydet ve Geri Dön',
          hint: CONFIG_PATH,
        },
      ],
    });

    if (choice === 'back') {
      saveConfig(current);
      ui.logSuccess(`Ayarlar kaydedildi: ${p.muted(CONFIG_PATH)}`);
      return current;
    }

    if (choice === 'theme') {
      const newTheme = await ui.select({
        message: 'Terminal renk temasını seçin',
        initialIndex: Math.max(0, Object.keys(THEMES).indexOf(current.theme)),
        options: Object.values(THEMES).map((t) => ({
          value: t.id,
          label: t.label,
        })),
      });
      current.theme = newTheme;
      saveConfig(current);
      p = createPainter(current.theme);
      process.stdout.write('\n' + renderBanner(current) + '\n');
    } else if (choice === 'logo') {
      const style = await ui.select({
        message: 'KONSEY ASCII Logo stilini seçin',
        options: [
          { value: 'grid', label: 'Konsey Blok (Tasarım Sistemi Ana Logo)' },
          { value: 'segmented', label: 'Konsey Hücreli (Segmented Terminal Grid)' },
          { value: 'slant', label: 'Konsey Slant (Eğik Operasyon Stili)' },
          { value: 'compact', label: 'Compact (Minimal Vadi Çerçevesi)' },
          { value: 'none', label: 'Gizle (Logo Gösterme)' },
        ],
      });
      current.logoStyle = style;
      current.customAsciiLines = [];
      const newTagline = await ui.text({
        message: 'Logo altındaki özel slogan (Tagline)',
        defaultValue: current.tagline,
      });
      current.tagline = newTagline;
      saveConfig(current);
      process.stdout.write('\n' + renderBanner(current) + '\n');
    } else if (choice === 'downloadDir') {
      const preset = await ui.select({
        message: 'Varsayılan indirme klasörünü seçin',
        options: [
          ...DIRECTORY_PRESETS.map((d) => ({
            value: d.path,
            label: d.label,
            hint: d.path,
          })),
          { value: '__custom__', label: '✏️  Özel Klasör Yolu Gir...' },
        ],
      });
      if (preset === '__custom__') {
        const customDir = await ui.text({
          message: 'Klasör yolunu yazın (örn. ~/Videos/SosyalMedya)',
          defaultValue: current.downloadDir,
        });
        current.downloadDir = expandTilde(customDir);
      } else {
        current.downloadDir = preset;
      }
      saveConfig(current);
    } else if (choice === 'filenameTemplate') {
      const tpl = await ui.select({
        message: 'Dosya adı ve alt klasör şablonunu seçin',
        options: [
          ...Object.values(FILENAME_TEMPLATES).map((t) => ({
            value: t.id,
            label: t.label,
          })),
          {
            value: 'custom',
            label: '✏️  Özel yt-dlp Şablonu Yaz...',
            hint: current.customFilenameTemplate || '%(uploader)s/%(title)s.%(ext)s',
          },
        ],
      });
      current.filenameTemplateId = tpl;
      if (tpl === 'custom') {
        current.customFilenameTemplate = await ui.text({
          message: 'Özel yt-dlp çıktı şablonu',
          defaultValue: current.customFilenameTemplate || '%(uploader)s/%(title)s [%(id)s].%(ext)s',
        });
      }
      saveConfig(current);
    } else if (choice === 'cookies') {
      const cookieChoice = await ui.select({
        message: 'Çerez (Cookie) kaynağını seçin (üye girişi / yaş sınırı için)',
        options: [
          ...BROWSER_COOKIE_SOURCES.map((b) => ({
            value: b.id,
            label: `🌐 ${b.label}`,
          })),
          { value: '__file__', label: '📄 Netscape cookies.txt Dosyası Belirt...' },
        ],
      });
      if (cookieChoice === '__file__') {
        const fp = await ui.text({
          message: 'cookies.txt dosyasının tam yolu',
          defaultValue: current.cookiesFilePath || '~/cookies.txt',
        });
        current.cookiesFilePath = expandTilde(fp);
        current.cookiesFromBrowser = 'none';
      } else {
        current.cookiesFromBrowser = cookieChoice;
        current.cookiesFilePath = '';
      }
      saveConfig(current);
    } else if (choice === 'subtitles') {
      const langs = await ui.text({
        message: 'Altyazı dil kodları (virgülle ayırın, örn: tr,en,de veya all)',
        defaultValue: current.subtitleLangs || 'tr,en',
      });
      current.subtitleLangs = langs;
      current.autoSubtitles = await ui.confirm({
        message: 'Manuel altyazı yoksa otomatik üretilen / çevrilen altyazılar da alınsın mı?',
        initialValue: current.autoSubtitles,
      });
      saveConfig(current);
    } else if (choice === 'toggles') {
      const enabled = await ui.multiselect({
        message: 'Aktif olmasını istediğiniz özellikleri işaretleyin',
        initialValues: [
          current.clipboardAutoDetect && 'clipboardAutoDetect',
          current.embedMetadata && 'embedMetadata',
          current.embedThumbnailOnAudio && 'embedThumbnailOnAudio',
          current.sponsorBlockRemove && 'sponsorBlockRemove',
        ].filter(Boolean),
        options: [
          { value: 'clipboardAutoDetect', label: 'Başlangıçta panodaki (clipboard) URL’yi otomatik algıla' },
          { value: 'embedMetadata', label: 'Medya dosyasına başlık/sanatçı/bölüm metadata bilgilerini göm' },
          { value: 'embedThumbnailOnAudio', label: 'MP3 / M4A ses dosyalarına albüm kapağı göm' },
          { value: 'sponsorBlockRemove', label: 'SponsorBlock ile video içi reklam/sponsor bölümlerini kes' },
        ],
      });
      current.clipboardAutoDetect = enabled.includes('clipboardAutoDetect');
      current.embedMetadata = enabled.includes('embedMetadata');
      current.embedThumbnailOnAudio = enabled.includes('embedThumbnailOnAudio');
      current.sponsorBlockRemove = enabled.includes('sponsorBlockRemove');
      saveConfig(current);
    }
  }
}

export async function openHistoryMenu(ui, painter) {
  const history = loadHistory();
  if (!history.length) {
    ui.logInfo(`Henüz indirme geçmişi boş. (${painter.muted(HISTORY_PATH)})`);
    return null;
  }

  const action = await ui.select({
    message: `İndirme Geçmişi (${history.length} kayıt) — Tekrar indirmek için birini seçin`,
    maxVisible: 10,
    options: [
      { value: '__back__', label: '⬅️  Geri Dön' },
      { value: '__clear__', label: '🗑️  Geçmişi Temizle' },
      ...history.slice(0, 40).map((item) => {
        const dateStr = item.timestamp ? item.timestamp.slice(0, 16).replace('T', ' ') : '';
        const clipTag = item.clipRange ? ` [Kesit: ${item.clipRange}]` : '';
        return {
          value: item.url,
          label: `${item.mode === 'audio' ? '🎵' : '🎬'} ${item.title}${clipTag}`,
          hint: `${item.quality || item.mode} • ${dateStr}`,
        };
      }),
    ],
  });

  if (action === '__back__') return null;
  if (action === '__clear__') {
    const ok = await ui.confirm({ message: 'Tüm indirme geçmişi silinsin mi?', initialValue: false });
    if (ok) {
      clearHistory();
      ui.logSuccess('İndirme geçmişi temizlendi.');
    }
    return null;
  }
  return action;
}
