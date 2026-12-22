package io.github.samulvanunu.konsey

import io.github.samulvanunu.konsey.core.DownloaderArgs
import io.github.samulvanunu.konsey.core.KonseySettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloaderArgsTest {

    /** yt-dlp'nin --downloader için kabul ettiği ön ekler. "https" yok: "http" ikisini de kapsar. */
    private val ytdlpKeys = setOf("http", "ftp", "m3u8", "dash", "rtsp", "rtmp", "mms")

    private fun values(fast: Boolean, key: String) =
        DownloaderArgs.build(fast, 8).filter { it.first == key }.map { it.second }

    @Test
    fun aria2cNameIsExact() {
        // Ön ek ya da yol eklenirse kütüphane adı tanımaz ve sertifika ayarını vermez
        assertTrue("libaria2c.so" in values(true, "--downloader"))
    }

    @Test
    fun onlyKnownPrefixesAreUsed() {
        values(true, "--downloader").filter { ':' in it }.forEach { v ->
            val keys = v.substringBefore(':').split(',')
            assertTrue("yt-dlp bu ön eki tanımaz: $v", keys.all { it in ytdlpKeys })
        }
    }

    @Test
    fun segmentedVideosStayNative() {
        assertTrue("m3u8,dash:native" in values(true, "--downloader"))
    }

    @Test
    fun normalModeHasNoExternalDownloader() {
        assertTrue(values(false, "--downloader").isEmpty())
        assertEquals(listOf("10M"), values(false, "--http-chunk-size"))
    }

    @Test
    fun fragmentsAreClamped() {
        assertTrue(("--concurrent-fragments" to "1") in DownloaderArgs.build(true, 0))
        assertTrue(("--concurrent-fragments" to "16") in DownloaderArgs.build(true, 99))
    }

    /** yt-dlp aynı anahtarın yalnızca sonuncusunu alır: iki ayar tek parçada olmazsa ilerleme kaybolur */
    @Test
    fun aria2cTailKeepsProgressAndCertificateTogether() {
        val tail = DownloaderArgs.aria2cTail("/data/cert.pem")
        assertEquals(2, tail.size)
        assertEquals("--downloader-args", tail[0])
        assertTrue(tail[1].startsWith("aria2c:"))
        assertTrue("--summary-interval=1" in tail[1])
        assertTrue("--ca-certificate=/data/cert.pem" in tail[1])
    }

    @Test
    fun fastModeIsOffByDefault() {
        // YouTube'da normal indirici daha hızlı; açmak kullanıcının seçimi
        assertFalse(KonseySettings().fastMode)
    }
}
