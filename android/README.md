# KONSEY Mobil — Android

KONSEY CLI'ın yerel Android uygulaması. Jetpack Compose ile yazıldı. İndirme motoru (yt-dlp + Python + ffmpeg + QuickJS) [youtubedl-android](https://github.com/yausername/youtubedl-android) ile APK'nın içinde gelir, ek bir kurulum gerekmez.

## Özellikler

| CLI | Mobil |
|---|---|
| Pano algılama | Uygulama açılınca panodaki bağlantı kart olarak çıkar |
| — | **Paylaş → KONSEY**: YouTube, Instagram, TikTok, X'ten doğrudan |
| Çözünürlük menüsü (dikey video uyumlu) | Format seçimi ekranı |
| `--clip 01:20-02:45`, YouTube bölümleri | Kesit kaydırıcısı + bölüm çipleri + hassas kesim |
| `-a mp3/m4a/opus/wav`, kapak gömme | Sadece ses seçenekleri |
| `--subs tr`, `--thumb`, SponsorBlock | Ekstralar ekranı |
| `--items 1,3,5` | Playlist seçici (onay kutuları) |
| — | **Yedek indirici**: yt-dlp bir sitede başarısız olursa (TikTok engeli, desteklenmeyen site vb.) sayfa telefonun tarayıcı motoruyla açılıp video oradan yakalanır; YouTube hariç tüm siteler, girişsiz |
| — | **Hızlı indirme** (Ayarlar'dan açılır): dosya parçalara bölünüp 16 bağlantıyla indirilir (aria2c); sorun çıkarsa normal indiriciye geçer. YouTube'da kapalıyken daha hızlıdır. **Aynı anda 1–3 indirme** |
| `--batch liste.txt` | **Toplu indir**: birden çok bağlantıyı yapıştır ya da paylaş, hepsi sıraya girsin; **sadece Wi-Fi'de indir** seçeneği |
| İlerleme çubuğu | Bildirimde ve İndirmeler sekmesinde canlı ilerleme |
| `konsey history` | Geçmiş: arama, filtre, yeniden indir |
| `konsey config` (7 tema, şablonlar, çerezler) | Ayarlar (arka plan ve kartlar seçilen temanın rengine bürünür) |
| `--cookies-from-browser` | **Hesaplar**: Instagram, TikTok, Reddit, X, YouTube, Facebook için uygulama içi giriş (oturum çerezi cookies.txt'ye yazılır, şifre saklanmaz) |
| — | **Oynatıcı**: KONSEY tarzı kontroller, tam ekran/yatay, çift dokun ±10 sn, kaydırarak ses/parlaklık/sarma, basılı tut 2x, hız, kaldığın yerden devam, altyazı (.srt) |
| — | **Arka planda dinleme**: bildirim/kilit ekranı kontrolleri, kulaklık tuşları; **PiP** (küçük pencere); **mini oynatıcı**; sıra, karışık, tekrar |
| — | **Canlı yayın**: indirmeden izle, **Canlı listem**'e ekle (yayın başlayınca / bitince bildirim), ya da kaydet (durdur ve kaydet, süre sınırı, yaklaşan yayını bekle) |
| — | **Güncelleme bildirimi**: yeni sürüm çıkınca uygulama kapalıyken de bildirim |
| — | **Uygulama ikonu**: Ayarlar'dan 5 ikon arasından seçim (Klasik, Monogram, Kurt, Terminal, Kırmızı V) |
| — | **Kitaplık**: indirilen tüm video ve müzikler; filtre, sıralama, hepsini/karışık çal, sıraya ekle, sil |
| — | **Çalma listeleri**: Kitaplık'ta kendi listelerini oluştur, sırala, çal |
| — | **Uyku zamanlayıcısı** (15–90 dk ya da parça bitince) ve **ses ayarları**: ekolayzer ön ayarları, bas güçlendirme, ses yükseltme |
| — | **Canlı kayıt klasörleri**: YouTube canlı yayın kayıtları `Download/KONSEY/Canlı/<Kanal adı>` klasörüne; Kitaplık'ta **Canlı** filtresi ve ayrı **Canlı ekranı** (izleme listesi + kanal kanal kayıtlar) |
| — | **Kayıtlar (log)**: Ayarlar → Arka plan → Kayıtlar; paylaş / kopyala / temizle, ayrıntılı mod, hata kartında iş kaydını paylaş, çökme raporu |
| — | **Ana ekran widget'ı**: tek dokunuşla panodan indir, Kitaplık, son indirmeler |
| — | **Açık tema** (Koyu / Açık / Sistem) ve **Arka plan** tanılama (son denetim, pil kısıtlaması, Xiaomi otomatik başlatma, bildirim testi) |
| — | **Uygulama güncellemesi**: GitHub Releases'teki yeni `mobile-v…` sürümünü bulur, cihaza uygun APK'yı indirip kurar |
| `konsey --update` | Açılışta günde bir kez otomatik güncelleme (varsayılan: nightly kanalı) + Ayarlar → Güncelle |

Dosyalar telefonda `Download/KONSEY` klasörüne, sesler `Music/KONSEY` klasörüne kaydedilir.

## Derleme

En kolay yol GitHub Actions: `android/` altında yapılan her değişiklik `.github/workflows/android.yml` ile derlenir. APK'lar ilgili çalıştırmanın **Artifacts** bölümünde çıkar.

Sürüm yayınlamak için etiket gönderin:

```bash
git tag mobile-v1.0.0
git push origin mobile-v1.0.0
```

Bu etiket APK'ları otomatik olarak **Releases** sayfasına yükler (`arm64-v8a`, `armeabi-v7a`, `x86_64` ve `universal`).

Yerelde derlemek için Android Studio (JDK 17, Android SDK 35) ile `android/` klasörünü açın ya da şunu çalıştırın:

```bash
cd android
gradle assembleRelease      # Gradle 8.9+ gerekir
```

## Kalıcı imza anahtarı (önerilir)

Anahtar tanımlanmazsa APK her derlemede değişebilen bir debug anahtarıyla imzalanır. Bu durumda kullanıcılar yeni sürümü eskisinin üzerine kuramaz. Bir kez anahtar oluşturup GitHub'a ekleyin:

```bash
keytool -genkeypair -v -keystore konsey.jks -alias konsey -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 konsey.jks > konsey.jks.b64
```

Repo → **Settings → Secrets and variables → Actions** altına şu dört değeri ekleyin:

| Secret | Değer |
|---|---|
| `KONSEY_KEYSTORE_BASE64` | `konsey.jks.b64` dosyasının içeriği |
| `KONSEY_KEYSTORE_PASSWORD` | keystore şifresi |
| `KONSEY_KEY_ALIAS` | `konsey` |
| `KONSEY_KEY_PASSWORD` | anahtar şifresi |

`konsey.jks` dosyasını repoya **koymayın** ve kaybetmeyin. Kaybederseniz güncellemeler eski kurulumların üzerine yüklenemez.

## Yapı

```
app/src/main/java/io/github/samulvanunu/konsey/
├── core/        Format.kt (kesit/süre/boyut), YtDlp.kt (src/ytdlp.mjs karşılığı), Storage.kt (ayar, geçmiş, dosya aktarma), Models.kt
├── download/    DownloadQueue.kt (kuyruk), DownloadService.kt (ön plan servisi + bildirimler)
└── ui/          KonseyNav.kt, MainViewModel.kt, theme/, components/, screens/ (7 ekran)
```

Fontlar (Space Grotesk, Inter, JetBrains Mono) SIL Open Font License ile dağıtılır, lisansları `licenses/` klasöründe.

## Not

Google Play, YouTube indirme uygulamalarını kabul etmiyor. Bu yüzden dağıtım GitHub Releases (veya F-Droid / IzzyOnDroid) üzerinden yapılır. İndirdiğiniz içeriklerin telif haklarına ve platform kullanım koşullarına uymak kullanıcının sorumluluğundadır.
