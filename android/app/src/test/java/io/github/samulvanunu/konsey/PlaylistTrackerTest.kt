package io.github.samulvanunu.konsey

import io.github.samulvanunu.konsey.core.DownloadJob
import io.github.samulvanunu.konsey.core.Extras
import io.github.samulvanunu.konsey.core.QualityChoice
import io.github.samulvanunu.konsey.download.PlaylistTracker
import io.github.samulvanunu.konsey.download.SavedFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PlaylistTrackerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun parsesSavedLines() {
        assertEquals(SavedFile(3, "/a/03 - Üç.mp4"), SavedFile.parse("__KONSEY_FILE__|3|/a/03 - Üç.mp4\n"))
        assertEquals(SavedFile(null, "/a/tek.mp4"), SavedFile.parse("__KONSEY_FILE__||/a/tek.mp4"))
        // Yolda | geçebilir
        assertEquals("/a/x|y.mp4", SavedFile.parse("__KONSEY_FILE__|1|/a/x|y.mp4")?.path)
        assertNull(SavedFile.parse("__KONSEY_FILE__|1|NA"))
        assertNull(SavedFile.parse("[download]  50.0% of 3MiB"))
    }

    @Test
    fun oneMissingVideoKeepsTheOthers() {
        val dir = tmp.newFolder("is")
        val a = File(dir, "Liste/01 - Bir.mp4").apply { parentFile!!.mkdirs(); writeText("a") }
        val c = File(dir, "Liste/05 - Bes.mp4").apply { writeText("c") }
        val junk = listOf("Liste/03 - Uc.f137.mp4", "Liste/03 - Uc.f140.m4a.part").map { File(dir, it).apply { writeText("x") } }

        val t = PlaylistTracker("1,3,5")
        t.onSaved(SavedFile(1, a.path))
        t.onSaved(SavedFile(5, c.path))
        t.keepOnlySaved(dir)

        assertTrue(t.hasSaved)
        assertEquals(listOf(3), t.remaining)
        assertEquals("3", t.remainingItems)
        assertTrue(a.exists() && c.exists())
        assertTrue(junk.none { it.exists() })
    }

    @Test
    fun nothingSavedMeansFailure() {
        val t = PlaylistTracker("1,2")
        assertFalse(t.hasSaved)
        assertEquals("1,2", t.remainingItems)
        // yt-dlp yazdı dedi ama dosya yok
        t.onSaved(SavedFile(1, File(tmp.root, "yok.mp4").path))
        assertFalse(t.hasSaved)
    }

    @Test
    fun jobCardShowsMissingCount() {
        val job = DownloadJob("id", "u", "t", "", "YouTube", QualityChoice.Video(), Extras(), playlistItems = "1,3,5")
        assertEquals("En yüksek · MP4 · 3 video", job.detail)
        assertEquals("En yüksek · MP4 · 3 video · 1 video indirilemedi", job.copy(failedItems = 1).detail)
    }
}
