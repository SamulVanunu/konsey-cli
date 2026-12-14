import { execFileSync } from 'node:child_process';
import fs from 'node:fs';

export function isLikelyUrl(text) {
  if (!text || typeof text !== 'string') return false;
  const trimmed = text.trim();
  if (trimmed.length > 2048 || trimmed.includes('\n')) return false;
  try {
    const u = new URL(trimmed);
    return (u.protocol === 'http:' || u.protocol === 'https:') && Boolean(u.hostname && u.hostname.includes('.'));
  } catch {
    return false;
  }
}

export function extractUrlsFromText(text) {
  if (!text) return [];
  const lines = text
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter((l) => l && !l.startsWith('#'));

  const urls = [];
  for (const line of lines) {
    // Satır içinde boşlukla ayrılmış veya düz URL
    const matches = line.match(/https?:\/\/[^\s"'<>]+/g);
    if (matches) {
      for (const m of matches) {
        if (isLikelyUrl(m) && !urls.includes(m)) {
          urls.push(m);
        }
      }
    }
  }
  return urls;
}

export function readUrlsFromBatchFile(filePath) {
  if (!fs.existsSync(filePath)) {
    throw new Error(`Toplu link dosyası bulunamadı: ${filePath}`);
  }
  const content = fs.readFileSync(filePath, 'utf8');
  return extractUrlsFromText(content);
}

export function readClipboardUrl() {
  const candidates = [
    ['termux-clipboard-get', []], // Android / Termux (Termux:API gerekir)
    ['wl-paste', ['--no-newline']],
    ['xclip', ['-selection', 'clipboard', '-o']],
    ['xsel', ['--clipboard', '--output']],
    ['pbpaste', []],
  ];

  for (const [cmd, args] of candidates) {
    try {
      const out = execFileSync(cmd, args, {
        encoding: 'utf8',
        stdio: ['ignore', 'pipe', 'ignore'],
        timeout: 800,
      }).trim();
      if (isLikelyUrl(out)) {
        return out;
      }
    } catch {
      // Bir sonraki pano aracını dene
    }
  }
  return null;
}
