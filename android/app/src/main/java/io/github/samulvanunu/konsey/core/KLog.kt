package io.github.samulvanunu.konsey.core

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Uygulama kayıtları (log): genel olaylar, iş başına yt-dlp çıktısı ve çökme raporu.
 * Hepsi uygulamanın kendi klasöründe durur; yalnızca kullanıcı paylaşırsa dışarı çıkar.
 */
object KLog {
    private const val MAX_MAIN = 512 * 1024L
    private const val MAX_JOB = 768 * 1024L
    private const val KEEP_JOBS = 40

    private lateinit var dir: File
    private lateinit var appContext: Context
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "konsey-log").apply { isDaemon = true } }
    private val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    private val jobSizes = ConcurrentHashMap<String, Long>()

    val verbose: Boolean get() = runCatching { Storage.settings.value.verboseLog }.getOrDefault(false)

    fun init(context: Context) {
        appContext = context.applicationContext
        dir = File(appContext.filesDir, "logs").apply { mkdirs() }
        File(dir, "jobs").mkdirs()
        installCrashHandler()
        i("App", "Açıldı · ${versionLine()}")
    }

    private fun ready() = ::dir.isInitialized

    // ---------- Genel kayıt ----------

    fun i(tag: String, msg: String) = write('I', tag, msg, null)
    fun w(tag: String, msg: String, t: Throwable? = null) = write('W', tag, msg, t)
    fun e(tag: String, msg: String, t: Throwable? = null) = write('E', tag, msg, t)

    /** Yalnızca ayrıntılı mod açıkken */
    fun d(tag: String, msg: String) { if (verbose) write('D', tag, msg, null) }

    private fun write(level: Char, tag: String, msg: String, t: Throwable?) {
        when (level) {
            'E' -> Log.e("KONSEY/$tag", msg, t)
            'W' -> Log.w("KONSEY/$tag", msg, t)
            else -> Log.i("KONSEY/$tag", msg)
        }
        if (!ready()) return
        val line = buildString {
            append(stamp.format(Date())).append(' ').append(level).append('/').append(tag).append(": ").append(msg)
            if (t != null) append('\n').append(t.stackString().take(4000))
            append('\n')
        }
        io.execute {
            runCatching {
                val f = mainFile()
                if (f.length() > MAX_MAIN) {
                    val old = File(dir, "konsey.1.log")
                    old.delete()
                    f.renameTo(old)
                }
                mainFile().appendText(line)
            }
        }
    }

    private fun mainFile() = File(dir, "konsey.log")

    /** Son [maxLines] satır (eskisi + yenisi) */
    fun readMain(maxLines: Int = 600): List<String> {
        if (!ready()) return emptyList()
        val lines = ArrayList<String>()
        listOf(File(dir, "konsey.1.log"), mainFile()).filter { it.exists() }.forEach { f ->
            runCatching { lines.addAll(f.readLines()) }
        }
        return lines.takeLast(maxLines)
    }

    fun clearAll() {
        if (!ready()) return
        io.execute {
            runCatching {
                mainFile().delete()
                File(dir, "konsey.1.log").delete()
                File(dir, "jobs").listFiles()?.forEach { it.delete() }
                jobSizes.clear()
            }
        }
    }

    // ---------- İş başına yt-dlp çıktısı ----------

    fun jobFile(id: String) = File(File(dir, "jobs"), "$id.log")

    fun jobStart(id: String, title: String, url: String, args: String) {
        if (!ready()) return
        io.execute {
            runCatching {
                val f = jobFile(id)
                f.writeText(
                    "KONSEY iş kaydı · ${stamp.format(Date())}\n${versionLine()}\n" +
                        "Başlık: $title\nBağlantı: $url\nAyrıntılı mod: ${if (verbose) "açık" else "kapalı"}\n" +
                        "Komut: yt-dlp $args\n" + "-".repeat(40) + "\n"
                )
                jobSizes[id] = f.length()
                pruneJobs()
            }
        }
    }

    private val progressLine = Regex("""^\[download]\s+\d""")

    /** yt-dlp çıktı satırı. İlerleme satırları yalnızca ayrıntılı modda yazılır. */
    fun jobLine(id: String, line: String) {
        if (!ready() || line.isBlank()) return
        val l = line.trimEnd()
        if (!verbose && progressLine.containsMatchIn(l.trim())) return
        val size = jobSizes[id] ?: 0L
        if (size > MAX_JOB) return
        jobSizes[id] = size + l.length + 1
        io.execute { runCatching { jobFile(id).appendText(l + "\n") } }
    }

    fun jobEnd(id: String, ok: Boolean, error: Throwable? = null, note: String = "") {
        if (!ready()) return
        val text = buildString {
            append("-".repeat(40)).append('\n')
            append(if (ok) "SONUÇ: Başarılı" else "SONUÇ: Hata").append(' ').append(note).append('\n')
            if (error != null) append("Tam hata çıktısı:\n").append((error.message ?: error.toString()).take(60_000)).append('\n')
        }
        jobSizes.remove(id)
        io.execute { runCatching { jobFile(id).appendText(text) } }
    }

    private fun pruneJobs() {
        val files = File(dir, "jobs").listFiles()?.sortedByDescending { it.lastModified() } ?: return
        files.drop(KEEP_JOBS).forEach { it.delete() }
    }

    fun hasJobLog(id: String) = ready() && jobFile(id).exists()

    // ---------- Çökme ----------

    private fun crashFile() = File(dir, "crash.txt")

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, t ->
            runCatching {
                val report = "KONSEY çökme raporu · ${stamp.format(Date())}\n${versionLine()}\n" +
                    "İş parçacığı: ${thread.name}\n\n${t.stackString()}"
                crashFile().writeText(report)
                mainFile().appendText("${stamp.format(Date())} E/Crash: ${t}\n")
            }
            previous?.uncaughtException(thread, t)
        }
    }

    /** Önceki açılışta çökme olduysa raporu */
    fun pendingCrash(): String? =
        if (ready() && crashFile().exists()) runCatching { crashFile().readText() }.getOrNull() else null

    fun dismissCrash() {
        if (ready()) runCatching { crashFile().renameTo(File(dir, "crash.last.txt")) }
    }

    // ---------- Paylaşma ----------

    /** Kaydı paylaşılabilir tek bir metin dosyasına dönüştürür */
    fun shareIntent(context: Context, kind: String, jobId: String? = null): Intent? {
        if (!ready()) return null
        val body = buildString {
            append("=== KONSEY Mobil kayıt ===\n").append(versionLine()).append("\n\n")
            when (kind) {
                "job" -> {
                    val f = jobId?.let { jobFile(it) }
                    if (f == null || !f.exists()) return null
                    append(f.readText())
                    append("\n\n=== Genel kayıt (son 80 satır) ===\n")
                    append(readMain(80).joinToString("\n"))
                }
                "crash" -> {
                    append(pendingCrash() ?: runCatching { File(dir, "crash.last.txt").readText() }.getOrDefault("Çökme raporu yok."))
                    append("\n\n=== Genel kayıt (son 80 satır) ===\n")
                    append(readMain(80).joinToString("\n"))
                }
                else -> {
                    append(readMain(2000).joinToString("\n"))
                    runCatching { File(dir, "crash.last.txt").takeIf { it.exists() }?.readText() }.getOrNull()?.let {
                        append("\n\n=== Son çökme ===\n").append(it)
                    }
                }
            }
        }
        val out = File(File(context.cacheDir, "logs").apply { mkdirs() }, "konsey-kayit.txt")
        out.writeText(body)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", out)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "KONSEY Mobil kayıt")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri("kayıt", uri)
        return Intent.createChooser(send, "Kaydı paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun share(context: Context, kind: String, jobId: String? = null): Boolean {
        val i = runCatching { shareIntent(context, kind, jobId) }.getOrNull() ?: return false
        return runCatching { context.startActivity(i) }.isSuccess
    }

    // ---------- Yardımcılar ----------

    fun versionLine(): String {
        val v = runCatching {
            val pi = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            "${pi.versionName} (${if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()})"
        }.getOrDefault("?")
        return "Sürüm $v · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.SUPPORTED_ABIS.firstOrNull()}"
    }

    private fun Throwable.stackString(): String {
        val sw = StringWriter()
        printStackTrace(PrintWriter(sw))
        return sw.toString()
    }
}
