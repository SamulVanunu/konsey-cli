package io.github.samulvanunu.konsey

import io.github.samulvanunu.konsey.core.ClipResult
import io.github.samulvanunu.konsey.core.Format
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** CLI'daki test/konsey.test.mjs ile aynı davranışları doğrular */
class FormatTest {

    @Test
    fun timestamps() {
        assertEquals(80.0, Format.parseTimestampToSeconds("01:20")!!, 0.0)
        assertEquals(3723.0, Format.parseTimestampToSeconds("1:02:03")!!, 0.0)
        assertEquals(45.0, Format.parseTimestampToSeconds("45")!!, 0.0)
        assertTrue(Format.parseTimestampToSeconds("end")!!.isInfinite())
        assertNull(Format.parseTimestampToSeconds("1:2:3:4"))
        assertNull(Format.parseTimestampToSeconds("abc"))
    }

    @Test
    fun clipRange() {
        val ok = Format.parseClipRange("01:20-02:45") as ClipResult.Ok
        assertEquals("*01:20-02:45", ok.clip.sectionArg)
        assertEquals("01:20 → 02:45", ok.clip.display)

        val toEnd = Format.parseClipRange("00:30-end") as ClipResult.Ok
        assertEquals("*00:30-inf", toEnd.clip.sectionArg)
        assertEquals("00:30 → Son", toEnd.clip.display)

        assertTrue(Format.parseClipRange("02:00-01:00") is ClipResult.Error)
        assertTrue(Format.parseClipRange("bozuk") is ClipResult.Error)
        assertNull(Format.parseClipRange(""))
    }

    @Test
    fun durationsAndBytes() {
        assertEquals("12:48", Format.formatDuration(768.0))
        assertEquals("1:00:05", Format.formatDuration(3605.0))
        assertEquals("Canlı / Bilinmiyor", Format.formatDuration(null))
        assertEquals("~1.5 MB", Format.formatBytes(1_572_864))
        assertEquals("", Format.formatBytes(0))
    }

    @Test
    fun sharedTextUrl() {
        assertEquals(
            "https://youtu.be/skZKs_P_8hg",
            Format.extractFirstUrl("Şu videoya bak: https://youtu.be/skZKs_P_8hg"),
        )
        assertNull(Format.extractFirstUrl("bağlantı yok"))
        assertEquals("YouTube", Format.platformName("Youtube", null))
        assertEquals("Instagram", Format.platformName(null, "https://www.instagram.com/reel/x"))
    }
}
