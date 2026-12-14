#!/usr/bin/env bash
set -euo pipefail

# KONSEY — VADİ DOWNLOAD // Tek Satırlık Otomatik Kurulum Betiği (Linux, macOS & Android/Termux)
# Kullanım:
#   curl -fsSL https://raw.githubusercontent.com/SamulVanunu/konsey-cli/main/install.sh | bash
# Kaldırma:
#   curl -fsSL https://raw.githubusercontent.com/SamulVanunu/konsey-cli/main/install.sh | bash -s -- --uninstall

REPO_URL="https://github.com/SamulVanunu/konsey-cli.git"
ARCHIVE_URL="https://github.com/SamulVanunu/konsey-cli/archive/refs/heads/main.tar.gz"
INSTALL_DIR="${KONSEY_INSTALL_DIR:-$HOME/.local/share/konsey-cli}"
BIN_DIR="${KONSEY_BIN_DIR:-$HOME/.local/bin}"

SILVER="\033[38;2;194;199;208m"
RED="\033[38;2;185;28;28m"
GREEN="\033[38;2;64;212;126m"
WARN="\033[38;2;217;155;38m"
MUTED="\033[38;2;118;125;138m"
BOLD="\033[1m"
RESET="\033[0m"

info()  { printf "${MUTED}│${RESET}  ${RED}[KONSEY]${RESET} %b\n" "$1"; }
ok()    { printf "${MUTED}│${RESET}  ${GREEN}[OK]${RESET} %b\n" "$1"; }
warn()  { printf "${MUTED}│${RESET}  ${WARN}[UYARI]${RESET} %b\n" "$1"; }
err()   { printf "\n${RED}[HATA]${RESET} %b\n" "$1" >&2; exit 1; }

printf "\n${BOLD}${SILVER}KONSEY — VADİ DOWNLOAD${RESET} ${RED}// KURULUM OPERASYONU${RESET}\n"
printf "${RED}━━━${MUTED}─────────────────────────────────────────────────────${RESET}\n"

if [[ "${1:-}" == "--uninstall" || "${1:-}" == "uninstall" ]]; then
  info "Konsey sistemden kaldırılıyor..."
  rm -rf "$INSTALL_DIR"
  rm -f "$BIN_DIR/konsey" "$BIN_DIR/kv"
  ok "Konsey dosyaları ve komut bağlantıları temizlendi."
  printf "${MUTED}Not: Kullanıcı ayarlarınız (~/.config/konsey) korundu.${RESET}\n\n"
  exit 0
fi

# 0. Android / Termux: bağımlılıkları pkg ile kur
if [[ -n "${TERMUX_VERSION:-}" ]] || [[ "${PREFIX:-}" == *"com.termux"* ]]; then
  info "Termux (Android) algılandı. Bağımlılıklar kuruluyor..."
  pkg install -y nodejs-lts python ffmpeg git >/dev/null 2>&1 || pkg install -y nodejs python ffmpeg git || warn "pkg kurulumu tamamlanamadı."
  command -v yt-dlp >/dev/null 2>&1 || pip install -U "yt-dlp[default]" || warn "yt-dlp kurulamadı: 'pip install yt-dlp' deneyin."
  [[ -d "$HOME/storage" ]] || warn "Telefon klasörlerine kaydetmek için bir kez 'termux-setup-storage' çalıştırın."
  command -v termux-clipboard-get >/dev/null 2>&1 || warn "Pano algılama için Termux:API uygulamasını ve 'pkg install termux-api' paketini kurun."
  BIN_DIR="${KONSEY_BIN_DIR:-$PREFIX/bin}"
fi

# 1. Node.js 18+ kontrolü
if ! command -v node >/dev/null 2>&1; then
  err "Sistemde Node.js bulunamadı. Lütfen önce Node.js 18 veya üzeri bir sürüm kurun (https://nodejs.org)."
fi

NODE_MAJOR="$(node -p 'process.versions.node.split(".")[0]')"
if (( NODE_MAJOR < 18 )); then
  err "Node.js v18+ gerekli (Mevcut: $(node -v))."
fi
ok "Node.js algılandı: ${SILVER}$(node -v)${RESET}"

# 2. yt-dlp & ffmpeg kontrolü (yoksa uyarı / otomatik pip kurulum denemesi)
if command -v yt-dlp >/dev/null 2>&1; then
  ok "yt-dlp algılandı: ${SILVER}$(yt-dlp --version)${RESET}"
else
  warn "Sistemde 'yt-dlp' bulunamadı."
  if command -v python3 >/dev/null 2>&1; then
    info "Python3 üzerinden yt-dlp kullanıcı dizinine kuruluyor..."
    python3 -m pip install -U --user "yt-dlp[default]" 2>/dev/null || \
    python3 -m pip install -U --user --break-system-packages "yt-dlp[default]" 2>/dev/null || \
    warn "Otomatik yt-dlp kurulumu atlandı. Kurulum sonrası 'pipx install yt-dlp' veya 'brew install yt-dlp' çalıştırın."
  else
    warn "Lütfen paket yöneticinizle 'yt-dlp' kurun (örn: sudo apt install yt-dlp / brew install yt-dlp)."
  fi
fi

if command -v ffmpeg >/dev/null 2>&1; then
  ok "ffmpeg algılandı."
else
  warn "ffmpeg bulunamadı. Yüksek kalite birleştirme, MP3 ve kesit kırpma için 'ffmpeg' kurmanız önerilir."
fi

# 3. Kaynak dosyaları indir / güncelle
mkdir -p "$BIN_DIR"
mkdir -p "$(dirname "$INSTALL_DIR")"

if command -v git >/dev/null 2>&1; then
  if [[ -d "$INSTALL_DIR/.git" ]]; then
    info "Mevcut Konsey kurulumu güncelleniyor..."
    git -C "$INSTALL_DIR" fetch --quiet origin main
    git -C "$INSTALL_DIR" reset --quiet --hard origin/main
  else
    rm -rf "$INSTALL_DIR"
    info "Konsey deposu indiriliyor..."
    git clone --quiet --depth 1 "$REPO_URL" "$INSTALL_DIR"
  fi
else
  info "Git bulunamadı, arşiv paketi indiriliyor..."
  rm -rf "$INSTALL_DIR"
  mkdir -p "$INSTALL_DIR"
  curl -fsSL "$ARCHIVE_URL" | tar -xz -C "$INSTALL_DIR" --strip-components=1
fi

chmod +x "$INSTALL_DIR/bin/konsey.mjs"
ln -sf "$INSTALL_DIR/bin/konsey.mjs" "$BIN_DIR/konsey"
ln -sf "$INSTALL_DIR/bin/konsey.mjs" "$BIN_DIR/kv"

ok "Komutlar bağlandı: ${BOLD}${SILVER}$BIN_DIR/konsey${RESET} ve ${BOLD}${SILVER}$BIN_DIR/kv${RESET}"

if [[ ":$PATH:" != *":$BIN_DIR:"* ]]; then
  warn "'$BIN_DIR' henüz PATH değişkeninizde görünmüyor."
  printf "${MUTED}│  Kabuk dosyanıza (~/.bashrc veya ~/.zshrc) şu satırı ekleyin:${RESET}\n"
  printf "${MUTED}│  ${SILVER}export PATH=\"\$HOME/.local/bin:\$PATH\"${RESET}\n"
fi

printf "${MUTED}│${RESET}\n${RED}└${RESET}  ${GREEN}[OK]${RESET} ${BOLD}${SILVER}Kurulum tamamlandı! Başlamak için terminale 'konsey' veya 'kv' yazın.${RESET}\n\n"
