package io.github.samulvanunu.konsey.core

/**
 * yt-dlp'nin indirici seçenekleri. Android bağımlılığı yoktur; JVM birim testleriyle doğrulanır.
 */
object DownloaderArgs {

    /** youtubedl-android kütüphanesinin aradığı ad; birebir bu olmalı (sertifika ayarını buna göre ekler) */
    const val ARIA2C = "libaria2c.so"

    /**
     * [fast]: düz dosyalar aria2c ile 16 bağlantıdan iner.
     *
     * aria2c'nin adı ön eksiz yazılır. "http,https:libaria2c.so" yanlıştı: yt-dlp'de "https" diye bir ön ek
     * yok ("http" ikisini de kapsar), bu yüzden değerin tamamını program adı sanıp bulamıyor ve hiç uyarmadan
     * tek bağlantılı kendi indiricisine dönüyordu.
     *
     * HLS/DASH her zaman yt-dlp'nin kendi indiricisinde kalır (CVE-2026-50574).
     * Parça boyutu (1 MB) ve -x16 -s16 yt-dlp'nin aria2c varsayılanıdır, ayrıca verilmez.
     */
    fun build(fast: Boolean, fragments: Int): List<Pair<String, String>> = buildList {
        add("--concurrent-fragments" to fragments.coerceIn(1, 16).toString())
        if (fast) {
            add("--downloader" to ARIA2C)
            add("--downloader" to "m3u8,dash:native")
        } else {
            // YouTube tek bağlantıyı yavaşlatır; 10 MB'lık parçalar halinde istemek bunu aşar
            add("--http-chunk-size" to "10M")
        }
    }

    /**
     * Komutun en sonuna eklenecek aria2c ayarları. Kütüphane ilerleme ve sertifika ayarını iki ayrı seçenekle
     * veriyor ama yt-dlp yalnızca sonuncusunu alıyor: ilerleme kapanıyor, ekran "bağlanıldı"da kalıyordu.
     */
    fun aria2cTail(certPath: String): List<String> =
        listOf("--downloader-args", "aria2c:--summary-interval=1 --ca-certificate=$certPath")
}
