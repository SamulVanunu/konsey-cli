package io.github.samulvanunu.konsey

import io.github.samulvanunu.konsey.core.LiveMeter
import io.github.samulvanunu.konsey.core.MetaLine
import io.github.samulvanunu.konsey.core.YouTubeArgs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeArgsTest {

    @Test
    fun fastPathNeverFallsBackTo360pSilently() {
        for (h in listOf(null, 480, 720, 1080)) {
            val f = YouTubeArgs.videoFormat(YouTubeArgs.FAST_CLIENT, h)
            assertTrue(f.split('/').all { "[width>640]" in it || "[height>640]" in it })
        }
    }

    @Test
    fun lowQualityAndNormalPathAcceptAnything() {
        assertEquals("bestvideo+bestaudio/best", YouTubeArgs.videoFormat(YouTubeArgs.FAST_CLIENT, 360))
        assertEquals("bestvideo+bestaudio/best", YouTubeArgs.videoFormat(YouTubeArgs.FAST_CLIENT, 144))
        assertEquals("bestvideo+bestaudio/best", YouTubeArgs.videoFormat("", 1080))
    }

    @Test
    fun metaLine() {
        assertEquals(
            listOf("Başlık", "https://i/x.jpg", "Youtube", "Kanal"),
            MetaLine.parse("__KONSEY_META__|Başlık ⟫ https://i/x.jpg ⟫ Youtube ⟫ Kanal\n"),
        )
        // Kanal boşken satır ayraçla biter; site adı "Generic ⟫" olmamalı
        assertEquals(listOf("sintel", "", "Generic", ""), MetaLine.parse("__KONSEY_META__|sintel ⟫  ⟫ Generic ⟫ "))
        assertEquals(listOf("a", "", "", ""), MetaLine.parse("__KONSEY_META__|a ⟫ NA ⟫ NA ⟫ NA"))
        assertNull(MetaLine.parse("[download] 10%"))
    }

    @Test
    fun liveMeterStartsWithFirstBytes() {
        var now = 1_000L
        val m = LiveMeter { now }
        assertNull(m.update(0))
        now += 60_000 // yayın bekleniyor: süre işlemez
        assertEquals("00:00" to "512 KB", m.update(512 * 1024))
        now += 83_000
        assertEquals("01:23" to "12.5 MB", m.update(12_800 * 1024))
    }
}
