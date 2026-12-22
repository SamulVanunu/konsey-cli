package io.github.samulvanunu.konsey.core

/**
 * YouTube'un hızlı yolu. Android bağımlılığı yoktur; JVM birim testleriyle doğrulanır.
 *
 * Tarayıcı istemcilerinde yt-dlp her videoda bir JavaScript bulmacası çözmek zorunda; telefonda bu yaklaşık
 * bir dakika sürüyor. visionOS istemcisi bulmaca istemez (NewPipe de bunu kullanıyor). "Çocuklara özel" ve
 * giriş isteyen videolarda çalışmaz; o zaman normal doğrulamaya dönülür.
 */
object YouTubeArgs {

    const val FAST_CLIENT = "visionos"

    /**
     * Biçim seçici. Hızlı yolda 360p üstü istendiyse yalnızca 360p'den büyük görüntü kabul edilir:
     * YouTube bir istemciyi kısıtlayınca yalnızca 360p veriyor ve video sessizce düşük kalitede inerdi.
     * Uygun biçim yoksa yt-dlp hata verir, uygulama normal doğrulamayla yeniden dener.
     */
    fun videoFormat(ytClient: String, height: Int?): String =
        if (ytClient.isNotBlank() && (height == null || height > 360)) {
            // 360p: 640x360 ya da dikey 360x640
            "bestvideo[width>640]+bestaudio/bestvideo[height>640]+bestaudio"
        } else {
            "bestvideo+bestaudio/best"
        }
}

/** İndirme başlamadan yt-dlp'nin yazdırdığı bilgi satırı: başlık, kapak, site, kanal */
object MetaLine {
    const val MARK = "__KONSEY_META__|"
    private const val SEP = "⟫"

    const val PRINT = "before_dl:$MARK%(title)s $SEP %(thumbnail|)s $SEP %(extractor_key|)s $SEP %(channel,uploader|)s"

    /** Her zaman 4 öğe; bilinmeyenler boş */
    fun parse(line: String): List<String>? {
        val s = line.trim()
        if (!s.startsWith(MARK)) return null
        // Sondaki alan boşken ayraç da satırın sonunda kalır: boşluklu ayraçla bölmek "Generic ⟫" bırakıyordu
        val parts = s.removePrefix(MARK).split(SEP).map { it.trim() }
        return List(4) { i -> parts.getOrElse(i) { "" }.let { if (it == "NA") "" else it } }
    }
}

/** Canlı kayıtta ffmpeg ilerleme vermez; geçen süre ve boyut dosyadan hesaplanır */
class LiveMeter(private val now: () -> Long = System::currentTimeMillis) {
    private var startedAt = 0L

    /** [bytes]: şu ana kadar yazılan. Kayıt gerçekten başlayana kadar null */
    fun update(bytes: Long): Pair<String, String>? {
        if (bytes <= 0) return null
        if (startedAt == 0L) startedAt = now()
        return Format.secondsToStamp((now() - startedAt) / 1000.0) to Format.formatBytes(bytes).removePrefix("~")
    }
}
