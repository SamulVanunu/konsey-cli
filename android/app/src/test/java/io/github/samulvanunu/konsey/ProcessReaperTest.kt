package io.github.samulvanunu.konsey

import io.github.samulvanunu.konsey.core.ProcessReaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

class ProcessReaperTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val id = UUID.randomUUID().toString()

    private fun kill(pid: Int, signal: Int) {
        ProcessBuilder("kill", "-$signal", "$pid").start().waitFor()
    }

    private fun fakeProc(pid: String, vararg cmd: String) =
        File(tmp.root, "$pid/cmdline").apply { parentFile!!.mkdirs(); writeText(cmd.joinToString("\u0000")) }

    @Test
    fun findsOnlyProcessesOfThisJob() {
        fakeProc("10", "libaria2c.so", "--dir", "/data/jobs/$id/")
        fakeProc("11", "libffmpeg.so", "-i", "x", "file:/data/jobs/$id/v.mp4")
        fakeProc("12", "libaria2c.so", "--dir", "/data/jobs/${UUID.randomUUID()}/")
        fakeProc("self", "/data/jobs/$id/")
        assertEquals(listOf(10, 11), ProcessReaper.find(id, tmp.root).sorted())
    }

    @Test
    fun shortMarkerMatchesNothing() {
        fakeProc("10", "jobs")
        assertTrue(ProcessReaper.find("", tmp.root).isEmpty())
        assertTrue(ProcessReaper.find("jobs", tmp.root).isEmpty())
    }

    @Test
    fun stopsRealProcessButNotOthers() {
        assumeTrue(File("/proc/self/cmdline").exists())
        val mine = ProcessBuilder("tail", "-f", tmp.newFile(id).path).start()
        val other = ProcessBuilder("tail", "-f", tmp.newFile(UUID.randomUUID().toString()).path).start()
        try {
            ProcessReaper.reap(id, send = ::kill)
            assertTrue(mine.waitFor(2, TimeUnit.SECONDS))
            assertTrue(other.isAlive)
        } finally {
            mine.destroyForcibly(); other.destroyForcibly()
        }
    }

    @Test
    fun forcesProcessThatIgnoresTerm() {
        assumeTrue(File("/proc/self/cmdline").exists())
        val p = ProcessBuilder("sh", "-c", "trap '' TERM; echo hazir; while :; do sleep 0.1; done", id).start()
        try {
            p.inputStream.bufferedReader().readLine() // trap kurulana kadar bekle
            ProcessReaper.reap(id, graceMs = 300, send = ::kill)
            assertTrue(p.waitFor(2, TimeUnit.SECONDS))
            assertFalse(p.isAlive)
        } finally {
            p.destroyForcibly()
        }
    }
}
