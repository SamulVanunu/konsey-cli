package io.github.samulvanunu.konsey

import io.github.samulvanunu.konsey.core.FileExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class FileExporterTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var src: File
    private lateinit var out: File

    @Before
    fun setUp() {
        src = tmp.newFolder("is")
        out = tmp.newFolder("genel")
    }

    private fun put(name: String) = File(src, name).apply { parentFile!!.mkdirs(); writeText(name) }
    private fun copy(f: File): Pair<String, String> {
        val t = f.copyTo(File(out, f.name))
        return f.name to t.toURI().toString()
    }

    @Test
    fun successRemovesJobFolder() {
        put("a.mp4"); put("alt/b.srt")
        val r = FileExporter.export(src, ::copy)
        assertEquals(listOf("a.mp4", "b.srt"), r.saved.map { it.first })
        assertTrue(r.failed.isEmpty())
        assertFalse(src.exists())
    }

    @Test
    fun fullStorageKeepsTheDownload() {
        val video = put("video.mp4")
        val r = FileExporter.export(src) { throw IOException("write failed: ENOSPC (No space left on device)") }
        assertEquals(listOf(video), r.failed)
        assertEquals("video.mp4", video.readText())
        assertTrue(FileExporter.isStorageFull(r.cause))
    }

    @Test
    fun retryCopiesOnlyWhatIsLeft() {
        put("1.mp4"); put("2.mp4"); put("3.mp4")
        val first = FileExporter.export(src) { if (it.name == "2.mp4") throw IOException("ENOSPC") else copy(it) }
        assertEquals(listOf("1.mp4", "3.mp4"), first.saved.map { it.first })
        assertEquals(listOf("2.mp4"), FileExporter.exportable(src).map { it.name })

        val second = FileExporter.export(src, ::copy)
        assertEquals(listOf("2.mp4"), second.saved.map { it.first })
        assertFalse(src.exists())
        assertEquals(3, out.listFiles()!!.size)
    }

    @Test
    fun partialFilesAreNotExported() {
        put("a.mp4"); put("b.mp4.part"); put("c.mp4.part-Frag12"); put("d.mp4.ytdl"); put("e.temp")
        assertEquals(listOf("a.mp4"), FileExporter.exportable(src).map { it.name })
    }

    @Test
    fun otherErrorsAreNotStorageFull() {
        assertFalse(FileExporter.isStorageFull(IOException("Permission denied")))
        assertFalse(FileExporter.isStorageFull(null))
        assertTrue(FileExporter.isStorageFull(RuntimeException("x", IOException("No space left on device"))))
    }
}
