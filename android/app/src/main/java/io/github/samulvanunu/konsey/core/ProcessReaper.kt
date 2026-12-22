package io.github.samulvanunu.konsey.core

import java.io.File

/**
 * yt-dlp'nin başlattığı aria2c / ffmpeg süreçlerini kapatır.
 *
 * Kütüphanenin iptali yalnızca Python sürecini öldürüyor; aria2c ve ffmpeg arkada indirmeyi / kaydı
 * sürdürüyordu. Her işin klasör adı benzersiz iş kimliğidir ve bu yol alt süreçlerin komut satırında geçer.
 */
object ProcessReaper {

    const val SIGTERM = 15
    const val SIGKILL = 9

    /** Komut satırında [marker] geçen süreçlerin numaraları. Android'de yalnızca uygulamanın kendi süreçleri görünür. */
    fun find(marker: String, procRoot: File = File("/proc")): List<Int> {
        if (marker.length < 16) return emptyList() // kısa bir ad ilgisiz süreçlerle eşleşebilir
        return procRoot.listFiles().orEmpty().mapNotNull { dir ->
            val pid = dir.name.toIntOrNull() ?: return@mapNotNull null
            val cmd = runCatching { File(dir, "cmdline").readText() }.getOrDefault("")
            pid.takeIf { marker in cmd }
        }
    }

    /**
     * Önce nazikçe (SIGTERM: ffmpeg dosyayı düzgün kapatır), [graceMs] içinde çıkmayanları zorla (SIGKILL) kapatır.
     * Bekler; ana iş parçacığında çağrılmamalı.
     */
    fun reap(
        marker: String,
        graceMs: Long = 3_000,
        procRoot: File = File("/proc"),
        send: (pid: Int, signal: Int) -> Unit,
    ) {
        val asked = mutableSetOf<Int>()
        val deadline = System.nanoTime() + graceMs * 1_000_000
        while (true) {
            val alive = find(marker, procRoot)
            if (alive.isEmpty()) return
            if (System.nanoTime() >= deadline) {
                alive.forEach { runCatching { send(it, SIGKILL) } }
                return
            }
            alive.filter { asked.add(it) }.forEach { runCatching { send(it, SIGTERM) } }
            Thread.sleep(100)
        }
    }
}
