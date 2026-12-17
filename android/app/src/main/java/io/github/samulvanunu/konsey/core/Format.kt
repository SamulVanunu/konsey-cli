package io.github.samulvanunu.konsey.core

import java.util.Locale

/**
 * CLI'daki src/ytdlp.mjs ve src/clipboard.mjs yardımcılarının birebir Kotlin karşılıkları.
 * Android bağımlılığı yoktur; JVM birim testleriyle doğrulanır.
 */

data class ClipInfo(
    val sectionArg: String,
    val display: String,
    val startSec: Double,
    val endSec: Double, // Double.POSITIVE_INFINITY = sona kadar
)

sealed class ClipResult {
    data class Ok(val clip: ClipInfo) : ClipResult()
    data class Error(val message: String) : ClipResult()
}

object Format {

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0) return ""
        val units = listOf("B", "KB", "MB", "GB")
        var v = bytes.toDouble()
        var u = 0
        while (v >= 1024 && u < units.size - 1) {
            v /= 1024
            u++
        }
        val num = if (u >= 2) String.format(Locale.US, "%.1f", v) else String.format(Locale.US, "%.0f", v)
        return "~$num ${units[u]}"
    }

    fun formatDuration(seconds: Double?): String {
        if (seconds == null || seconds.isNaN() || seconds < 0) return "Canlı / Bilinmiyor"
        val s = seconds.toLong()
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
        } else {
            String.format(Locale.US, "%02d:%02d", m, sec)
        }
    }

    /** "01:20" → 80, "1:02:03" → 3723, "end"/"son"/"inf" → sonsuz, geçersiz → null */
    fun parseTimestampToSeconds(str: String?): Double? {
        val clean = str?.trim().orEmpty()
        if (clean.isEmpty()) return null
        if (clean.lowercase(Locale.ROOT) in setOf("inf", "end", "son")) return Double.POSITIVE_INFINITY
        val parts = clean.split(":").map { it.trim() }
        if (parts.size > 3 || parts.any { !it.matches(Regex("""^\d+(\.\d+)?$""")) }) return null
        val nums = parts.map { it.toDouble() }
        return when (nums.size) {
            1 -> nums[0]
            2 -> nums[0] * 60 + nums[1]
            else -> nums[0] * 3600 + nums[1] * 60 + nums[2]
        }
    }

    /** Desteklenen formatlar: "01:20-02:45", "01:20 - 02:45", "80-165", "00:30-end" */
    fun parseClipRange(input: String?): ClipResult? {
        val raw = input?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val m = Regex("""^([0-9:.]+)\s*[-–—]\s*([0-9:.]+|inf|end|son)$""", RegexOption.IGNORE_CASE).find(raw)
            ?: return ClipResult.Error("Geçersiz format. Örnek: 01:20-02:45 veya 00:15-end")
        return clipFrom(m.groupValues[1], m.groupValues[2])
    }

    /** Başlangıç ve bitiş alanları ayrı girildiğinde (mobil arayüz) */
    fun clipFrom(startStr: String, endStr: String): ClipResult {
        val start = parseTimestampToSeconds(startStr)
        val end = parseTimestampToSeconds(endStr)
        if (start == null || end == null || start.isInfinite()) {
            return ClipResult.Error("Zaman damgaları MM:SS veya HH:MM:SS formatında olmalıdır.")
        }
        if (!end.isInfinite() && end <= start) {
            return ClipResult.Error("Bitiş zamanı başlangıç zamanından büyük olmalıdır.")
        }
        val endArg = if (end.isInfinite()) "inf" else endStr.trim()
        return ClipResult.Ok(
            ClipInfo(
                sectionArg = "*${startStr.trim()}-$endArg",
                display = "${startStr.trim()} → ${if (end.isInfinite()) "Son" else endStr.trim()}",
                startSec = start,
                endSec = end,
            )
        )
    }

    fun secondsToStamp(seconds: Double): String {
        val s = seconds.toLong()
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
        else String.format(Locale.US, "%02d:%02d", m, sec)
    }

    fun resolutionBadge(height: Int): String = when {
        height >= 2160 -> "4K"
        height >= 1440 -> "2K"
        height >= 1080 -> "FHD"
        height >= 720 -> "HD"
        else -> "SD"
    }

    private val urlRegex = Regex("""https?://[^\s"'<>]+""")

    /** Paylaşılan metnin içinden ilk geçerli bağlantıyı çıkarır ("Şu videoya bak: https://…") */
    fun extractFirstUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        return urlRegex.findAll(text).map { it.value.trimEnd('.', ',', ')', ']') }.firstOrNull { isLikelyUrl(it) }
    }

    /** Metindeki tüm bağlantılar (toplu indirme), sırası korunur, tekrarlar atılır */
    fun extractAllUrls(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        return urlRegex.findAll(text).map { it.value.trimEnd('.', ',', ')', ']') }
            .filter { isLikelyUrl(it) }.distinct().toList()
    }

    fun isLikelyUrl(text: String?): Boolean {
        val t = text?.trim().orEmpty()
        if (t.isEmpty() || t.length > 2048 || t.contains('\n')) return false
        val m = Regex("""^https?://([^/\s?#]+)""", RegexOption.IGNORE_CASE).find(t) ?: return false
        return m.groupValues[1].contains('.')
    }

    fun platformName(extractor: String?, url: String?): String {
        val e = (extractor ?: "").lowercase(Locale.ROOT)
        val u = (url ?: "").lowercase(Locale.ROOT)
        return when {
            e.startsWith("youtube") || "youtu" in u -> "YouTube"
            e.startsWith("instagram") || "instagram" in u -> "Instagram"
            e.startsWith("tiktok") || "tiktok" in u -> "TikTok"
            e.startsWith("twitter") || "x.com" in u || "twitter" in u -> "X"
            e.startsWith("reddit") || "reddit" in u -> "Reddit"
            extractor.isNullOrBlank() -> "Web"
            else -> extractor
        }
    }
}
