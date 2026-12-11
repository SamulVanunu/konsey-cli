import { spawn, execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { expandTilde, resolveOutputTemplate } from './config.mjs';

// Node.js her zaman kurulu olduğu için YouTube EJS / n-challenge (HTTP 403) korumasını otomatik çözer
export const EJS_RUNTIME_ARGS = ['--js-runtimes', 'node,deno', '--remote-components', 'ejs:github'];

export function updateYtdlpBinary() {
  return new Promise((resolve, reject) => {
    const child = spawn(
      'python3',
      ['-m', 'pip', 'install', '-U', '--user', '--break-system-packages', 'yt-dlp[default]'],
      { stdio: ['ignore', 'pipe', 'pipe'] }
    );
    let out = '';
    child.stdout.on('data', (c) => (out += c.toString('utf8')));
    child.stderr.on('data', (c) => (out += c.toString('utf8')));
    child.on('error', reject);
    child.on('close', (code) => {
      if (code === 0) resolve(out);
      else reject(new Error(out.trim() || `Güncelleme başarısız (${code})`));
    });
  });
}

export function checkSystemTools() {
  const result = { ytdlp: null, ffmpeg: null };
  try {
    result.ytdlp = execFileSync('yt-dlp', ['--version'], {
      encoding: 'utf8',
      stdio: ['ignore', 'pipe', 'ignore'],
    }).trim();
  } catch {
    result.ytdlp = null;
  }

  try {
    const out = execFileSync('ffmpeg', ['-version'], {
      encoding: 'utf8',
      stdio: ['ignore', 'pipe', 'ignore'],
    });
    result.ffmpeg = out.split('\n')[0]?.trim() || 'kurulu';
  } catch {
    result.ffmpeg = null;
  }

  return result;
}

export function formatBytes(bytes) {
  if (!bytes || Number.isNaN(bytes) || bytes <= 0) return '';
  const units = ['B', 'KB', 'MB', 'GB'];
  let val = bytes;
  let u = 0;
  while (val >= 1024 && u < units.length - 1) {
    val /= 1024;
    u++;
  }
  return `~${val.toFixed(u >= 2 ? 1 : 0)} ${units[u]}`;
}

export function formatDuration(seconds) {
  if (!seconds || Number.isNaN(seconds) || seconds < 0) return 'Canlı / Bilinmiyor';
  const s = Math.floor(seconds);
  const hrs = Math.floor(s / 3600);
  const mins = Math.floor((s % 3600) / 60);
  const secs = s % 60;
  if (hrs > 0) {
    return `${hrs}:${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
  }
  return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
}

export function parseTimestampToSeconds(str) {
  if (!str || typeof str !== 'string') return null;
  const clean = str.trim();
  if (!clean) return null;
  if (/^(inf|end|son)$/i.test(clean)) return Infinity;

  const parts = clean.split(':').map((p) => p.trim());
  if (parts.length > 3 || parts.some((p) => !/^\d+(\.\d+)?$/.test(p))) {
    return null;
  }
  const nums = parts.map(Number);
  if (nums.length === 1) return nums[0];
  if (nums.length === 2) return nums[0] * 60 + nums[1];
  return nums[0] * 3600 + nums[1] * 60 + nums[2];
}

export function parseClipRange(rangeInput) {
  if (!rangeInput || typeof rangeInput !== 'string') return null;
  const raw = rangeInput.trim();
  if (!raw) return null;

  // Desteklenen formatlar: "01:20-02:45", "01:20 - 02:45", "80-165", "00:30-end"
  const match = raw.match(/^([0-9:.]+)\s*[-–—]\s*([0-9:.]+|inf|end|son)$/i);
  if (!match) {
    return { error: 'Geçersiz format. Örnek: 01:20-02:45 veya 00:15-end' };
  }

  const startSec = parseTimestampToSeconds(match[1]);
  const endSec = parseTimestampToSeconds(match[2]);

  if (startSec === null || endSec === null) {
    return { error: 'Zaman damgaları MM:SS veya HH:MM:SS formatında olmalıdır.' };
  }
  if (endSec !== Infinity && endSec <= startSec) {
    return { error: 'Bitiş zamanı başlangıç zamanından büyük olmalıdır.' };
  }

  const endStr = endSec === Infinity ? 'inf' : match[2];
  return {
    sectionArg: `*${match[1]}-${endStr}`,
    display: `${match[1]} → ${endSec === Infinity ? 'Son' : match[2]}`,
    startSec,
    endSec,
  };
}

export function buildCookieArgs(config, runtimeOverrides = {}) {
  const args = [];
  const cookieFile = runtimeOverrides.cookiesFilePath || config.cookiesFilePath;
  const browser = runtimeOverrides.cookiesFromBrowser || config.cookiesFromBrowser;

  if (cookieFile && fs.existsSync(expandTilde(cookieFile))) {
    args.push('--cookies', expandTilde(cookieFile));
  } else if (browser && browser !== 'none') {
    args.push('--cookies-from-browser', browser);
  }
  return args;
}

function spawnJson(args) {
  return new Promise((resolve, reject) => {
    const child = spawn('yt-dlp', args, { stdio: ['ignore', 'pipe', 'pipe'] });
    let stdout = '';
    let stderr = '';

    child.stdout.on('data', (chunk) => {
      stdout += chunk.toString('utf8');
    });
    child.stderr.on('data', (chunk) => {
      stderr += chunk.toString('utf8');
    });

    child.on('error', (err) => reject(err));
    child.on('close', (code) => {
      const trimmedOut = stdout.trim();
      if (code !== 0 && (!trimmedOut || trimmedOut === 'null')) {
        const cleanErr =
          stderr
            .split('\n')
            .filter((l) => l.includes('ERROR:'))
            .join('\n') ||
          stderr.trim() ||
          `yt-dlp çıkış kodu: ${code}`;
        reject(new Error(cleanErr));
        return;
      }
      resolve({ stdout, stderr });
    });
  });
}

export async function probeUrl(url, config, overrides = {}) {
  // Önce flat-playlist ile hızlıca tek video mu yoksa playlist mi kontrol et
  const args = [
    '--dump-single-json',
    '--flat-playlist',
    '--no-warnings',
    ...EJS_RUNTIME_ARGS,
    ...buildCookieArgs(config, overrides),
    url,
  ];

  const { stdout } = await spawnJson(args);
  const data = JSON.parse(stdout);

  if (data._type === 'playlist' && Array.isArray(data.entries) && data.entries.length > 0) {
    return {
      isPlaylist: true,
      id: data.id,
      title: data.title || 'Oynatma Listesi',
      uploader: data.uploader || data.channel || '',
      webpageUrl: data.webpage_url || url,
      entries: data.entries
        .filter(Boolean)
        .map((e, idx) => ({
          index: idx + 1,
          id: e.id,
          title: e.title || `Video #${idx + 1}`,
          duration: e.duration,
          url: e.url?.startsWith('http') ? e.url : e.webpage_url || `https://www.youtube.com/watch?v=${e.id}`,
        })),
    };
  }

  // Tekil video ise tam format listesiyle detaylı çek
  return fetchSingleVideoInfo(url, config, overrides);
}

export function buildResolutionFormatSelector() {
  return 'bestvideo+bestaudio/best';
}

export async function fetchSingleVideoInfo(url, config, overrides = {}) {
  const args = [
    '--dump-single-json',
    '--no-playlist',
    '--no-warnings',
    ...EJS_RUNTIME_ARGS,
    ...buildCookieArgs(config, overrides),
    url,
  ];

  const { stdout } = await spawnJson(args);
  const info = JSON.parse(stdout);

  const formats = Array.isArray(info.formats) ? info.formats : [];

  // En iyi ses boyutunu tahmin etmek için (video+audio toplam boyutu göstermek adına)
  let bestAudioSize = 0;
  for (const f of formats) {
    if (f.acodec && f.acodec !== 'none' && (!f.vcodec || f.vcodec === 'none')) {
      const sz = f.filesize || f.filesize_approx || 0;
      if (sz > bestAudioSize) bestAudioSize = sz;
    }
  }

  // Çözünürlüklere göre en iyi video formatlarını grupla (yatayda height, dikey Shorts/Reels'de kısa kenar = width)
  const heightMap = new Map();
  for (const f of formats) {
    if (!f.vcodec || f.vcodec === 'none' || !f.height) continue;
    const isVertical = Boolean(f.width && f.height && f.height > f.width);
    const res = isVertical ? f.width : f.height;
    const size = (f.filesize || f.filesize_approx || 0) + (f.acodec === 'none' ? bestAudioSize : 0);
    const fps = f.fps || 0;
    const prev = heightMap.get(res);

    if (!prev || (f.tbr || 0) > (prev.tbr || 0)) {
      heightMap.set(res, {
        height: res,
        rawWidth: f.width || null,
        rawHeight: f.height,
        isVertical,
        fps,
        ext: f.ext || 'mp4',
        tbr: f.tbr || 0,
        vcodec: f.vcodec,
        estBytes: size,
      });
    }
  }

  const resolutions = Array.from(heightMap.values()).sort((a, b) => b.height - a.height);

  const subLangs = Object.keys(info.subtitles || {});
  const autoSubLangs = Object.keys(info.automatic_captions || {});

  return {
    isPlaylist: false,
    id: info.id,
    title: info.title || 'Medya',
    uploader: info.uploader || info.channel || info.extractor_key || '',
    duration: info.duration,
    extractor: info.extractor_key || info.extractor || '',
    webpageUrl: info.webpage_url || url,
    thumbnail: info.thumbnail || '',
    resolutions,
    bestAudioSize,
    hasSubtitles: subLangs.length > 0 || autoSubLangs.length > 0,
    subLangs: subLangs.slice(0, 12),
    chapters: Array.isArray(info.chapters) ? info.chapters : [],
  };
}

export function buildQualityChoices(videoInfo) {
  const choices = [];

  choices.push({
    value: { mode: 'video', formatSelector: 'bestvideo+bestaudio/best', label: 'En Yüksek Kalite (Otomatik)' },
    label: '🎬 En Yüksek Kalite (Otomatik)',
    hint: videoInfo.resolutions[0]
      ? `${videoInfo.resolutions[0].height}p${videoInfo.resolutions[0].estBytes ? ' ' + formatBytes(videoInfo.resolutions[0].estBytes) : ''}`
      : 'En iyi video + ses',
  });

  for (const r of videoInfo.resolutions) {
    const badge =
      r.height >= 2160 ? '4K' : r.height >= 1440 ? '2K' : r.height >= 1080 ? 'FHD' : r.height >= 720 ? 'HD' : 'SD';
    const fpsTag = r.fps && r.fps > 30 ? ` ${Math.round(r.fps)}fps` : '';
    const dimTag = r.isVertical && r.rawWidth ? `${r.rawWidth}x${r.rawHeight}` : '';
    const sizeTag = formatBytes(r.estBytes);
    choices.push({
      value: {
        mode: 'video',
        height: r.height,
        formatSelector: buildResolutionFormatSelector(r.height),
        label: `${r.height}p (${badge})`,
      },
      label: `📺 ${r.height}p${fpsTag} [${badge}]`,
      hint: [dimTag, sizeTag, 'MP4'].filter(Boolean).join(' • '),
    });
  }

  const audioSizeHint = formatBytes(videoInfo.bestAudioSize);
  choices.push(
    {
      value: { mode: 'audio', audioFormat: 'mp3', label: 'Sadece Ses (MP3 - 320kbps)' },
      label: '🎵 Sadece Ses — MP3 (Yüksek Kalite)',
      hint: audioSizeHint || 'Ses çıkarma',
    },
    {
      value: { mode: 'audio', audioFormat: 'm4a', label: 'Sadece Ses (M4A / AAC)' },
      label: '🎧 Sadece Ses — M4A (Orijinal AAC)',
      hint: audioSizeHint || 'Hızlı dönüşüm',
    },
    {
      value: { mode: 'audio', audioFormat: 'opus', label: 'Sadece Ses (OPUS)' },
      label: '🔊 Sadece Ses — OPUS',
      hint: 'Yüksek verimlilik',
    },
    {
      value: { mode: 'audio', audioFormat: 'wav', label: 'Sadece Ses (WAV - Kayıpsız)' },
      label: '🎼 Sadece Ses — WAV (Video kurgu için)',
      hint: 'Sıkıştırmasız PCM',
    },
    {
      value: { mode: 'thumbnail_only', label: 'Sadece Kapak Görseli (Thumbnail)' },
      label: '🖼️  Sadece Yüksek Çözünürlüklü Kapak Görseli',
      hint: 'PNG / WEBP / JPG',
    }
  );

  return choices;
}

export function buildDownloadArgs({
  url,
  config,
  qualityChoice,
  outputDir,
  templateId,
  clipInfo = null,
  extras = {},
  playlistItems = null,
}) {
  const dir = expandTilde(outputDir || config.downloadDir);
  if (!fs.existsSync(dir)) {
    fs.mkdirSync(dir, { recursive: true });
  }

  const outTemplate = resolveOutputTemplate(config, templateId);
  const fullOutput = path.join(dir, outTemplate);

  const args = [
    '--newline',
    '--progress',
    '--no-warnings',
    ...EJS_RUNTIME_ARGS,
    '--progress-template',
    'download:__YOINKX_PROG__|%(progress._percent_str)s|%(progress._total_bytes_str,progress._total_bytes_estimate_str)s|%(progress._speed_str)s|%(progress._eta_str)s',
    '--print',
    'after_move:__YOINKX_FILE__|%(filepath)s',
    '-o',
    fullOutput,
    ...buildCookieArgs(config, extras),
  ];

  if (playlistItems) {
    args.push('--yes-playlist', '--playlist-items', playlistItems);
  } else if (extras.allowPlaylist) {
    args.push('--yes-playlist');
  } else {
    args.push('--no-playlist');
  }

  // Mod seçimi
  if (qualityChoice.mode === 'thumbnail_only') {
    args.push('--skip-download', '--write-thumbnail', '--convert-thumbnails', 'png');
  } else if (qualityChoice.mode === 'audio') {
    const af = qualityChoice.audioFormat || config.defaultAudioFormat || 'mp3';
    args.push('-x', '--audio-format', af, '--audio-quality', '0');
    if (config.embedThumbnailOnAudio && af !== 'wav') {
      args.push('--embed-thumbnail');
    }
  } else {
    args.push('-f', qualityChoice.formatSelector || 'bestvideo+bestaudio/best');
    if (qualityChoice.height) {
      // yt-dlp'nin yerleşik "res:<N>" sıralayıcısı yatay videoda height, dikey (Shorts/Reels/TikTok) videoda width (kısa kenar) baz alır
      args.push('-S', `res:${qualityChoice.height}`);
    }
    args.push('--merge-output-format', 'mp4');
  }

  // Zaman aralığı kırpma (Kesit indirme)
  // Not: --force-keyframes-at-cuts çok uzun (10+ saatlik) DASH videolarda tüm akışı tarayıp
  // yavaşlatabildiği için yalnızca kullanıcı hassas yeniden kodlama istediğinde açılır;
  // varsayılan hızlı akış kopyalama (stream-copy) modunda saniyeler içinde iner.
  if (clipInfo && clipInfo.sectionArg && qualityChoice.mode !== 'thumbnail_only') {
    args.push('--download-sections', clipInfo.sectionArg);
    if (extras.exactCut) {
      args.push('--force-keyframes-at-cuts');
    }
  }

  // Altyazı & otomatik çeviri seçenekleri
  if (extras.downloadSubs && qualityChoice.mode !== 'thumbnail_only') {
    const langs = extras.subLangs || config.subtitleLangs || 'tr,en';
    args.push('--ignore-errors', '--sleep-subtitles', '1', '--write-subs');
    if (extras.autoSubs ?? config.autoSubtitles) {
      args.push('--write-auto-subs');
    }
    args.push('--sub-langs', langs, '--convert-subs', 'srt');
    if (extras.embedSubs && qualityChoice.mode === 'video') {
      args.push('--embed-subs');
    }
  }

  // Kapak görseli ayrıca diske yazılsın mı
  if (extras.saveThumbnail && qualityChoice.mode !== 'thumbnail_only') {
    args.push('--write-thumbnail', '--convert-thumbnails', 'png');
  }

  // Metadata ve SponsorBlock
  if (config.embedMetadata && qualityChoice.mode !== 'thumbnail_only') {
    args.push('--embed-metadata');
  }
  if ((extras.sponsorBlock ?? config.sponsorBlockRemove) && qualityChoice.mode !== 'thumbnail_only') {
    args.push('--sponsorblock-remove', 'sponsor,selfpromo');
  }

  args.push(url);
  return { args, resolvedDir: dir };
}

function cleanMetric(val) {
  if (!val) return '';
  const t = val.trim();
  if (!t || t === 'NA' || t === 'N/A' || /unknown/i.test(t)) return '';
  return t;
}

export function executeDownload(args, { onProgress, onStage }) {
  return new Promise((resolve, reject) => {
    const child = spawn('yt-dlp', args, { stdio: ['ignore', 'pipe', 'pipe'] });
    const savedFiles = [];
    let stderrBuf = '';

    const handleLine = (line) => {
      const trimmed = line.trim();
      if (!trimmed) return;

      if (trimmed.startsWith('__YOINKX_PROG__|')) {
        const parts = trimmed.split('|');
        const rawPct = (parts[1] || '').replace('%', '').trim();
        const pct = Number.parseFloat(rawPct);
        const size = cleanMetric(parts[2]);
        const speed = cleanMetric(parts[3]);
        const eta = cleanMetric(parts[4]);
        if (!Number.isNaN(pct) && onProgress) {
          onProgress({
            percent: pct,
            size,
            speed,
            eta,
          });
        }
        return;
      }

      if (trimmed.startsWith('__YOINKX_FILE__|')) {
        const fp = trimmed.slice('__YOINKX_FILE__|'.length).trim();
        if (fp && fp !== 'NA') savedFiles.push(fp);
        return;
      }

      // --skip-download + --write-thumbnail durumunda kaydedilen kapak görseli yolunu yakala
      const thumbMatch =
        trimmed.match(/^\[ThumbnailsConvertor\] Converting thumbnail .* to:\s*(.+)$/) ||
        trimmed.match(/^\[info\] Writing video thumbnail .* to:\s*(.+)$/);
      if (thumbMatch && thumbMatch[1]) {
        savedFiles.push(thumbMatch[1].trim());
        return;
      }

      if (trimmed.startsWith('[Merger]') || trimmed.startsWith('[ExtractAudio]')) {
        onStage?.('Ses ve görüntü birleştiriliyor / dönüştürülüyor...');
      } else if (trimmed.includes('Writing video subtitles')) {
        onStage?.('Altyazılar kaydediliyor...');
      } else if (trimmed.includes('Writing thumbnail')) {
        onStage?.('Kapak görseli kaydediliyor...');
      }
    };

    let stdoutRemainder = '';
    child.stdout.on('data', (chunk) => {
      stdoutRemainder += chunk.toString('utf8');
      const lines = stdoutRemainder.split(/\r?\n|\r/);
      stdoutRemainder = lines.pop() || '';
      for (const l of lines) handleLine(l);
    });

    child.stderr.on('data', (chunk) => {
      const str = chunk.toString('utf8');
      stderrBuf += str;
    });

    child.on('error', (err) => reject(err));
    child.on('close', (code) => {
      if (stdoutRemainder) handleLine(stdoutRemainder);
      const warnings = stderrBuf
        .split('\n')
        .filter((l) => l.includes('ERROR:'))
        .map((l) => l.trim());

      if (code !== 0 && savedFiles.length === 0) {
        const errLine = warnings.join('\n') || stderrBuf.trim() || `yt-dlp hata kodu ile kapandı (${code})`;
        reject(new Error(errLine));
        return;
      }
      resolve({ savedFiles, warnings });
    });
  });
}
