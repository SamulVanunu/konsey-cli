<div align="center">
  <img src="./assets/banner.png" alt="KONSEY — VADİ DOWNLOAD Banner" width="100%" />

  <br />
  <br />

  <p>
    <strong>VADİ DOWNLOAD — AÇIK KAYNAK TERMİNAL VİDEO İNDİRME SİSTEMİ</strong><br />
    <sub>OPEN-SOURCE CLI UTILITY // ZERO-DEPENDENCY // VERSION 1.0.0</sub>
  </p>

  <p>
    <a href="https://youtu.be/skZKs_P_8hg">
      <img src="https://img.shields.io/badge/%E2%96%B6%20YouTube-Tan%C4%B1t%C4%B1m%20Videosunu%20%C4%B0zle-9E1010?style=flat-square&logo=youtube&logoColor=white&labelColor=0A0A0C" alt="YouTube Tanıtım Videosu" />
    </a>
    <a href="https://github.com/SamulVanunu/konsey-cli/actions/workflows/ci.yml">
      <img src="https://github.com/SamulVanunu/konsey-cli/actions/workflows/ci.yml/badge.svg" alt="Konsey CI" />
    </a>
    <a href="./LICENSE">
      <img src="https://img.shields.io/badge/License-MIT-16181D?style=flat-square&labelColor=0A0A0C&color=9E1010" alt="MIT License" />
    </a>
    <img src="https://img.shields.io/badge/Engine-Node.js%2018%2B%20%7C%20yt--dlp-16181D?style=flat-square&labelColor=0A0A0C&color=C2C7D0" alt="Node.js + yt-dlp" />
    <img src="https://img.shields.io/badge/Version-v1.0.0-16181D?style=flat-square&labelColor=0A0A0C&color=9E1010" alt="v1.0.0" />
    <img src="https://img.shields.io/badge/Platform-Linux%20%7C%20macOS%20%7C%20Windows%20%7C%20Android-16181D?style=flat-square&labelColor=0A0A0C&color=C2C7D0" alt="Platform" />
  </p>
</div>

---

## 🎬 Tanıtım & Kurulum Videosu

<div align="center">
  <a href="https://youtu.be/skZKs_P_8hg" target="_blank">
    <img src="./assets/youtube-thumb.png" alt="KONSEY CLI YouTube Tanıtım Videosunu İzle" width="720" />
  </a>
  <p><sub>👆 Videoyu YouTube'da izlemek için görsele tıklayın: <a href="https://youtu.be/skZKs_P_8hg">https://youtu.be/skZKs_P_8hg</a></sub></p>
</div>

---

## 🐺 Operasyon Özeti

**KONSEY (`konsey` / `kv`)**, reklamlara, sahte indirme butonlarına veya ağır arayüzlere takılmadan YouTube, YouTube Shorts, Instagram Reels, X/Twitter, TikTok, Reddit ve 1.800+ platformdan medya indirmek için tasarlanmış **sıfır npm bağımlılıklı (`zero-dependency`)**, yüksek hızlı terminal operasyon aracıdır.

```text
██╗  ██╗  ██████╗  ███╗   ██╗ ███████╗ ███████╗ ██╗   ██╗
██║ ██╔╝ ██╔═══██╗ ████╗  ██║ ██╔════╝ ██╔════╝ ╚██╗ ██╔╝
█████╔╝  ██║   ██║ ██╔██╗ ██║ ███████╗ █████╗    ╚████╔╝ 
██╔═██╗  ██║   ██║ ██║╚██╗██║ ╚════██║ ██╔══╝     ╚██╔╝  
██║  ██╗ ╚██████╔╝ ██║ ╚████║ ███████║ ███████╗    ██║   
╚═╝  ╚═╝  ╚═════╝  ╚═╝  ╚═══╝ ╚══════╝ ╚══════╝    ╚═╝   
━━━─────────────────────────────────────────────────────
VADİ DOWNLOAD — TERMİNAL VİDEO İNDİRME SİSTEMİ
v1.0.0-release // Open Source Terminal Video Downloader // tema: konsey

$ konsey download https://www.youtube.com/watch?v=UqRJeqQxE8w
┌  [OK] Konsey ağına bağlanıldı. Operasyon başlatıldı...
│  İndiriliyor: [███████████████░░░░░░░]  68.4% | 14.2MiB/s | Kalan: 00:18
```

---

## 📦 Kurulum

> **Ön Gereksinimler:** [Node.js](https://nodejs.org/) (v18+), [`yt-dlp`](https://github.com/yt-dlp/yt-dlp) ve [`ffmpeg`](https://ffmpeg.org/).

### Yöntem 1: Tek Satırlık Otomatik Kurulum (Linux, macOS & Termux)

```bash
curl -fsSL https://raw.githubusercontent.com/SamulVanunu/konsey-cli/main/install.sh | bash
```

*(Kaldırmak isterseniz: `curl -fsSL https://raw.githubusercontent.com/SamulVanunu/konsey-cli/main/install.sh | bash -s -- --uninstall`)*

### Yöntem 2: npm veya npx ile Doğrudan GitHub Üzerinden

```bash
# Global kurulum (konsey ve kv komutlarını ekler)
npm install -g github:SamulVanunu/konsey-cli

# Veya kurmadan tek seferlik çalıştırma
npx github:SamulVanunu/konsey-cli
```

### Yöntem 3: Kaynak Koddan Kurulum

```bash
git clone https://github.com/SamulVanunu/konsey-cli.git
cd konsey-cli
npm link
```

---

## 📱 KONSEY Mobil (Android)

KONSEY artık telefonda da var. Yerel Android uygulaması aynı motoru (yt-dlp + ffmpeg) APK'nın içinde taşır, ek kurulum gerekmez.

- **Paylaş → KONSEY:** YouTube, Instagram, TikTok veya X'te paylaş butonuna basın, operasyon doğrudan başlasın.
- Format seçimi, kesit kaydırıcısı, YouTube bölümleri, sadece ses (MP3/M4A/OPUS/WAV), altyazı, SponsorBlock, playlist seçici.
- Bildirimde canlı ilerleme, geçmiş, 7 tema (koyu ve açık görünüm).
- Toplu indirme (sadece Wi-Fi seçeneği), Kitaplık ve çalma listeleri, uyku zamanlayıcılı ve ekolayzerli oynatıcı, ana ekran widget'ı.
- Canlı yayın kayıtları kanal adına göre klasörlenir; sorun giderme için uygulama içi kayıt (log) ve çökme raporu.

**İndir:** [Releases](https://github.com/SamulVanunu/konsey-cli/releases) sayfasından `KONSEY-…-arm64-v8a.apk` dosyasını alın (emin değilseniz `universal`).
Geliştirici notları ve derleme: [`android/README.md`](./android/README.md)

> Termux kullanıcıları CLI'ı da telefonda çalıştırabilir: tek satırlık kurulum betiği Termux'u algılar ve bağımlılıkları `pkg` ile kurar.

---

## ⚡ Temel Yetenekler

- **Pano (Clipboard) İstihbaratı:** Açılışta `xclip` / `wl-paste` / `xsel` / `pbpaste` üzerinden kopyalanmış bağlantıyı otomatik yakalar.
- **Akıllı Çözünürlük & Dikey Video Uyumu:** Yatay (`16:9`) ve dikey (`9:16` Shorts / Reels / TikTok) videolarda kısa kenar çözünürlüğünü (`4K`, `1080p`, `720p`, `360p`) doğru eşleştirir.
- **Zaman Aralığı Kırpma (Kesit Operasyonu):** Saatlerce süren videoların tamamını indirmeden yalnızca `--clip 01:20-02:45` aralığını veya doğrudan **YouTube Chapter (Bölüm)** seçimini indirir.
- **Ses & Albüm Kapağı Çıkarma:** Yüksek kaliteli `MP3`, `M4A`, `OPUS` ve kurguya hazır kayıpsız `WAV` çıktısı alır; kapak görselini otomatik gömer.
- **Playlist Seçici & Toplu Operasyon:** Oynatma listelerinden `Space` tuşuyla tek tek video seçme (`--items 1,3,5`) veya `.txt` dosyasından toplu indirme (`--batch`).
- **Altyazı, Kapak & Tarayıcı Çerezleri:** Çoklu dil `.srt` altyazı, `.png` kapak görseli ve üye girişi/yaş kısıtlı içerikler için Firefox/Chrome/Brave çerez desteği.
- **7 Dahili Tema & Kalıcı Ayarlar:** Varsayılan **Konsey** temasının yanında `cyberpunk`, `emerald`, `dracula`, `sunset`, `ocean`, `mono` temaları; `~/.config/konsey/config.json` ve `history.json` desteği.

---

## 🚀 Kullanım Komutları

```bash
# İnteraktif Konsey menüsünü başlat (panodaki bağlantıyı otomatik algılar)
konsey
# veya kısa komutla:
kv

# Standart indirme komutu (çözünürlük, kesit ve ekstra seçenek menüsü açar)
konsey download https://www.youtube.com/watch?v=UqRJeqQxE8w

# Soru sormadan en yüksek kalitede anında indir
konsey download https://x.com/user/status/123456 -y

# Sadece 00:05 - 00:15 kesitini 720p + Türkçe altyazı + Kapak + Kanal klasörüyle indir
kv "https://www.youtube.com/watch?v=UqRJeqQxE8w" --clip 00:05-00:15 -q 720 --subs tr --thumb -t channel_folder

# Doğrudan kapak gömülü MP3 ses dosyası olarak indir
kv "https://www.youtube.com/shorts/wfjV9t7Pp64" -a mp3

# Playlist içinden sadece seçili bölümleri indir
konsey download "https://youtube.com/playlist?list=PLd5cEkDEZXbY" --items 1,2 -q 720

# Toplu liste (.txt) operasyonu
konsey --batch ~/links.txt -y

# Kalıcı tema, ASCII logo, klasör şablonu ve çerez ayarları
konsey config

# Operasyon (indirme) geçmişi
konsey history

# Çekirdek yt-dlp motorunu en son sürüme güncelle
konsey --update
```

---

## 🎨 Marka Kimliği ve Renk Paleti

| Rol | Renk Adı | Hex Kodu | RGB |
|---|---|---|---|
| **Arka Plan (Zemin)** | Derin Siyah | `#0A0A0C` | `10, 10, 12` |
| **Kart / Yüzey** | Koyu Füme | `#16181D` | `22, 24, 29` |
| **Ana Tipografi & Bar** | Metalik Gümüş | `#C2C7D0` | `194, 199, 208` |
| **Vurgu & Çerçeve** | Kan Kırmızısı | `#9E1010` | `158, 16, 16` |

---

## 📄 Lisans

Bu proje [MIT Lisansı](./LICENSE) altında açık kaynak olarak sunulmaktadır. `pablostanley/yoinks` projesinden ilham alınarak sıfırdan geliştirilmiştir.
