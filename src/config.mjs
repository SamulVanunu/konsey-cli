import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';

const HOME = os.homedir();
const XDG_CONFIG = process.env.XDG_CONFIG_HOME || path.join(HOME, '.config');

// Android / Termux: termux-setup-storage sonrası telefonun genel klasörleri ~/storage altında görünür
export const IS_TERMUX = Boolean(process.env.TERMUX_VERSION || (process.env.PREFIX || '').includes('com.termux'));
const TERMUX_STORAGE = path.join(HOME, 'storage');
const HAS_TERMUX_STORAGE = IS_TERMUX && fs.existsSync(TERMUX_STORAGE);
const DEFAULT_DOWNLOAD_DIR = HAS_TERMUX_STORAGE ? path.join(TERMUX_STORAGE, 'downloads', 'KONSEY') : path.join(HOME, 'Downloads');
const DEFAULT_AUDIO_DIR = HAS_TERMUX_STORAGE ? path.join(TERMUX_STORAGE, 'music', 'KONSEY') : path.join(HOME, 'Music');

export const CONFIG_DIR = path.join(XDG_CONFIG, 'konsey');
export const CONFIG_PATH = path.join(CONFIG_DIR, 'config.json');
export const HISTORY_PATH = path.join(CONFIG_DIR, 'history.json');
const LEGACY_HISTORY_PATH = path.join(XDG_CONFIG, 'yoinkx', 'history.json');

export const FILENAME_TEMPLATES = {
  clean: {
    id: 'clean',
    label: 'Sade Başlık  →  Video Başlığı.mp4',
    template: '%(title)s.%(ext)s',
  },
  channel_folder: {
    id: 'channel_folder',
    label: 'Kanala Göre Klasörle  →  Kanal Adı/Video Başlığı.mp4',
    template: '%(uploader,channel|Unknown)s/%(title)s.%(ext)s',
  },
  dated: {
    id: 'dated',
    label: 'Tarih + Başlık  →  2026-12-11 - Video Başlığı.mp4',
    template: '%(upload_date>%Y-%m-%d,release_date>%Y-%m-%d|Tarihsiz)s - %(title)s.%(ext)s',
  },
  channel_dated: {
    id: 'channel_dated',
    label: 'Kanal Klasörü + Tarih  →  Kanal/2026-12-11_Başlık [ID].mp4',
    template: '%(uploader,channel|Unknown)s/%(upload_date>%Y-%m-%d|0000-00-00)s_%(title)s [%(id)s].%(ext)s',
  },
  playlist_indexed: {
    id: 'playlist_indexed',
    label: 'Playlist Sıralı  →  Playlist Adı/01 - Video Başlığı.mp4',
    template: '%(playlist_title|Single)s/%(playlist_index|00)02d - %(title)s.%(ext)s',
  },
};

export const DIRECTORY_PRESETS = [
  { id: 'downloads', label: '~/Downloads (İndirilenler)', path: path.join(HOME, 'Downloads') },
  { id: 'videos', label: '~/Videos (Videolar)', path: path.join(HOME, 'Videos') },
  { id: 'music', label: '~/Music (Müzikler)', path: path.join(HOME, 'Music') },
  { id: 'desktop', label: '~/Desktop (Masaüstü)', path: path.join(HOME, 'Desktop') },
];

export const BROWSER_COOKIE_SOURCES = [
  { id: 'none', label: 'Kapalı (Çerez kullanma)' },
  { id: 'firefox', label: 'Firefox' },
  { id: 'chrome', label: 'Google Chrome' },
  { id: 'chromium', label: 'Chromium' },
  { id: 'brave', label: 'Brave' },
  { id: 'edge', label: 'Microsoft Edge' },
  { id: 'vivaldi', label: 'Vivaldi' },
  { id: 'opera', label: 'Opera' },
];

export const DEFAULT_CONFIG = {
  theme: 'konsey',
  logoStyle: 'grid',
  tagline: 'VADİ DOWNLOAD — TERMİNAL VİDEO İNDİRME SİSTEMİ',
  customAsciiLines: [],
  downloadDir: DEFAULT_DOWNLOAD_DIR,
  audioDir: DEFAULT_AUDIO_DIR,
  separateAudioDir: false,
  filenameTemplateId: 'clean',
  customFilenameTemplate: '',
  defaultAudioFormat: 'mp3',
  cookiesFromBrowser: 'none',
  cookiesFilePath: '',
  subtitleLangs: 'tr,en',
  autoSubtitles: true,
  embedMetadata: true,
  embedThumbnailOnAudio: true,
  sponsorBlockRemove: false,
  clipboardAutoDetect: true,
  maxHistoryItems: 200,
};

export function ensureConfigDir() {
  try {
    if (!fs.existsSync(CONFIG_DIR)) {
      fs.mkdirSync(CONFIG_DIR, { recursive: true });
    }
    return true;
  } catch {
    return false;
  }
}

export function expandTilde(inputPath) {
  if (!inputPath) return inputPath;
  if (inputPath === '~') return HOME;
  if (inputPath.startsWith('~/')) return path.join(HOME, inputPath.slice(2));
  return path.resolve(inputPath);
}

export function loadConfig() {
  if (!fs.existsSync(CONFIG_PATH)) {
    saveConfig(DEFAULT_CONFIG);
    return { ...DEFAULT_CONFIG };
  }
  try {
    const raw = fs.readFileSync(CONFIG_PATH, 'utf8');
    const parsed = JSON.parse(raw);
    return { ...DEFAULT_CONFIG, ...parsed };
  } catch {
    return { ...DEFAULT_CONFIG };
  }
}

export function saveConfig(cfg) {
  const merged = { ...DEFAULT_CONFIG, ...cfg };
  if (ensureConfigDir()) {
    try {
      fs.writeFileSync(CONFIG_PATH, JSON.stringify(merged, null, 2) + '\n', 'utf8');
    } catch {
      // Salt-okunur ortamda sessizce varsayılanla devam et
    }
  }
  return merged;
}

export function resolveOutputTemplate(config, overrideTemplateId = null) {
  const id = overrideTemplateId || config.filenameTemplateId;
  if (id === 'custom' && config.customFilenameTemplate) {
    return config.customFilenameTemplate;
  }
  return FILENAME_TEMPLATES[id]?.template || FILENAME_TEMPLATES.clean.template;
}

export function loadHistory() {
  if (!fs.existsSync(HISTORY_PATH)) {
    if (fs.existsSync(LEGACY_HISTORY_PATH)) {
      try {
        const legacy = JSON.parse(fs.readFileSync(LEGACY_HISTORY_PATH, 'utf8'));
        if (Array.isArray(legacy) && ensureConfigDir()) {
          fs.writeFileSync(HISTORY_PATH, JSON.stringify(legacy, null, 2) + '\n', 'utf8');
          return legacy;
        }
      } catch {}
    }
    return [];
  }
  try {
    const data = JSON.parse(fs.readFileSync(HISTORY_PATH, 'utf8'));
    return Array.isArray(data) ? data : [];
  } catch {
    return [];
  }
}

export function appendHistory(entry, maxItems = 200) {
  const list = loadHistory();
  const record = {
    id: entry.id || `${Date.now()}`,
    timestamp: new Date().toISOString(),
    title: entry.title || 'Bilinmeyen Medya',
    uploader: entry.uploader || '',
    url: entry.url,
    mode: entry.mode || 'video',
    quality: entry.quality || '',
    clipRange: entry.clipRange || null,
    outputDir: entry.outputDir || '',
    filePath: entry.filePath || '',
  };
  list.unshift(record);
  const trimmed = list.slice(0, maxItems);
  if (ensureConfigDir()) {
    try {
      fs.writeFileSync(HISTORY_PATH, JSON.stringify(trimmed, null, 2) + '\n', 'utf8');
    } catch {}
  }
  return record;
}

export function clearHistory() {
  if (ensureConfigDir()) {
    try {
      fs.writeFileSync(HISTORY_PATH, '[]\n', 'utf8');
    } catch {}
  }
}
