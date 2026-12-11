// KONSEY — VADİ DOWNLOAD | ANSI Renk Paleti ve ASCII Marka Sistemi (Zero-dependency)

const ESC = '\x1b[';
const RESET = `${ESC}0m`;

export const ansi = {
  reset: RESET,
  bold: (s) => `${ESC}1m${s}${RESET}`,
  dim: (s) => `${ESC}2m${s}${RESET}`,
  italic: (s) => `${ESC}3m${s}${RESET}`,
  underline: (s) => `${ESC}4m${s}${RESET}`,
  inverse: (s) => `${ESC}7m${s}${RESET}`,
  strikethrough: (s) => `${ESC}9m${s}${RESET}`,
  fg: (r, g, b) => (s) => `${ESC}38;2;${r};${g};${b}m${s}${RESET}`,
  bg: (r, g, b) => (s) => `${ESC}48;2;${r};${g};${b}m${s}${RESET}`,
  clearLine: `${ESC}2K\r`,
  cursorHide: `${ESC}?25l`,
  cursorShow: `${ESC}?25h`,
  up: (n = 1) => (n > 0 ? `${ESC}${n}A` : ''),
  down: (n = 1) => (n > 0 ? `${ESC}${n}B` : ''),
};

export const THEMES = {
  konsey: {
    id: 'konsey',
    label: 'Konsey — Vadi (Metalik Gümüş #C2C7D0 & Kan Kırmızısı #9E1010)',
    primary: [194, 199, 208],   // #C2C7D0 Metalik Gümüş
    secondary: [185, 28, 28],   // #9E1010 -> Terminal okunabilirliği yüksek Kan Kırmızısı
    accent: [158, 16, 16],      // #9E1010 Saf Kan Kırmızısı
    brightSilver: [232, 236, 242],
    success: [64, 212, 126],    // [OK] Operasyon Yeşili
    warn: [217, 155, 38],
    error: [210, 35, 35],
    muted: [118, 125, 138],     // Koyu Füme / Çelik Grisi
  },
  cyberpunk: {
    id: 'cyberpunk',
    label: 'Cyberpunk (Neon Pembe & Camgöbeği)',
    primary: [255, 42, 133],
    secondary: [0, 240, 255],
    accent: [250, 225, 39],
    success: [0, 255, 159],
    warn: [255, 184, 0],
    error: [255, 59, 92],
    muted: [130, 140, 160],
  },
  emerald: {
    id: 'emerald',
    label: 'Emerald (Matrix Yeşili & Turkuaz)',
    primary: [16, 185, 129],
    secondary: [56, 189, 248],
    accent: [163, 230, 53],
    success: [52, 211, 153],
    warn: [251, 191, 36],
    error: [248, 113, 113],
    muted: [120, 135, 130],
  },
  dracula: {
    id: 'dracula',
    label: 'Dracula (Mor & Pastel Pembe)',
    primary: [189, 147, 249],
    secondary: [139, 233, 253],
    accent: [255, 121, 198],
    success: [80, 250, 123],
    warn: [241, 250, 140],
    error: [255, 85, 85],
    muted: [115, 125, 165],
  },
  sunset: {
    id: 'sunset',
    label: 'Sunset (Kehribar & Mercan)',
    primary: [255, 123, 84],
    secondary: [255, 178, 107],
    accent: [255, 213, 111],
    success: [147, 155, 98],
    warn: [255, 178, 107],
    error: [239, 68, 68],
    muted: [156, 140, 132],
  },
  ocean: {
    id: 'ocean',
    label: 'Ocean (Derin Mavi & Buz)',
    primary: [59, 130, 246],
    secondary: [34, 211, 238],
    accent: [129, 140, 248],
    success: [45, 212, 191],
    warn: [250, 204, 21],
    error: [244, 63, 94],
    muted: [148, 163, 184],
  },
  mono: {
    id: 'mono',
    label: 'Monochrome (Minimalist Siyah/Beyaz)',
    primary: [245, 245, 245],
    secondary: [200, 200, 200],
    accent: [255, 255, 255],
    success: [220, 220, 220],
    warn: [190, 190, 190],
    error: [255, 100, 100],
    muted: [128, 128, 128],
  },
};

export const LOGOS = {
  // Tasarım paftasındaki 4. Panel (Terminal Açılış Ekranı) piksel/kutu stili KONSEY logosu
  grid: [
    '██╗  ██╗  ██████╗  ███╗   ██╗ ███████╗ ███████╗ ██╗   ██╗',
    '██║ ██╔╝ ██╔═══██╗ ████╗  ██║ ██╔════╝ ██╔════╝ ╚██╗ ██╔╝',
    '█████╔╝  ██║   ██║ ██╔██╗ ██║ ███████╗ █████╗    ╚████╔╝ ',
    '██╔═██╗  ██║   ██║ ██║╚██╗██║ ╚════██║ ██╔══╝     ╚██╔╝  ',
    '██║  ██╗ ╚██████╔╝ ██║ ╚████║ ███████║ ███████╗    ██║   ',
    '╚═╝  ╚═╝  ╚═════╝  ╚═╝  ╚═══╝ ╚══════╝ ╚══════╝    ╚═╝   ',
  ],
  // 4. Paneldeki noktalı/hücreli (segmented block) KONSEY stili
  segmented: [
    '▣   ▣   ▣▣▣▣   ▣   ▣   ▣▣▣▣   ▣▣▣▣▣  ▣   ▣',
    '▣  ▣   ▣    ▣  ▣▣  ▣  ▣       ▣       ▣ ▣ ',
    '▣▣▣    ▣    ▣  ▣ ▣ ▣   ▣▣▣    ▣▣▣▣     ▣  ',
    '▣  ▣   ▣    ▣  ▣  ▣▣      ▣   ▣        ▣  ',
    '▣   ▣   ▣▣▣▣   ▣   ▣  ▣▣▣▣    ▣▣▣▣▣    ▣  ',
  ],
  slant: [
    '   __ __ ____  _   _______ ________  __',
    '  / //_// __ \\/ | / / ___// ____/\\ \\/ /',
    ' / ,<  / / / /  |/ /\\__ \\/ __/    \\  / ',
    '/ /| |/ /_/ / /|  /___/ / /___    / /  ',
    '/_/ |_|\\____/_/ |_//____/_____/   /_/   ',
  ],
  compact: [
    '╭──────────────────────────────────────────────────╮',
    '│  🐺 KONSEY — VADİ DOWNLOAD // CLI OPERASYONU     │',
    '╰──────────────────────────────────────────────────╯',
  ],
  none: [],
};

export function createPainter(themeId = 'konsey') {
  const t = THEMES[themeId] || THEMES.konsey;
  const bright = t.brightSilver ? ansi.fg(...t.brightSilver) : ansi.fg(...t.primary);
  return {
    theme: t,
    primary: ansi.fg(...t.primary),
    bright,
    secondary: ansi.fg(...t.secondary),
    accent: ansi.fg(...t.accent),
    success: ansi.fg(...t.success),
    warn: ansi.fg(...t.warn),
    error: ansi.fg(...t.error),
    muted: ansi.fg(...t.muted),
    bold: ansi.bold,
    dim: ansi.dim,
    badge: (text) => ansi.bold(ansi.fg(...t.secondary)(`[${text}]`)),
  };
}

export function renderBanner(config) {
  const p = createPainter(config.theme);
  const lines =
    config.customAsciiLines && Array.isArray(config.customAsciiLines) && config.customAsciiLines.length > 0
      ? config.customAsciiLines
      : LOGOS[config.logoStyle] ?? LOGOS.grid;

  if (!lines.length) return '';

  const rendered = lines.map((line, idx) => {
    // Üst satırlar parlak metalik gümüş, alt gölge geçişi çelik gümüş + kırmızı çizgi vurgusu
    if (p.theme.id === 'konsey') {
      return idx < 2 ? p.bold(p.bright(line)) : p.primary(line);
    }
    return idx < Math.ceil(lines.length / 2) ? p.primary(line) : p.secondary(line);
  });

  const divider = p.secondary('━━━') + p.muted('─────────────────────────────────────────────────────');
  const titleLine = config.tagline || 'VADİ DOWNLOAD — TERMİNAL VİDEO İNDİRME SİSTEMİ';
  const subLine = `v1.0.0-release // Open Source Terminal Video Downloader // tema: ${p.theme.id}`;

  rendered.push(divider);
  rendered.push(`${p.bold(p.primary(titleLine))}`);
  rendered.push(`${p.muted(subLine)}`);
  return rendered.join('\n');
}
