package io.github.samulvanunu.konsey.download

import java.io.File

/** yt-dlp'nin bitirdiği bir dosya. [index]: listedeki sırası (tek videoda null) */
data class SavedFile(val index: Int?, val path: String) {
    companion object {
        const val MARK = "__KONSEY_FILE__|"

        /** --print kalıbı */
        const val PRINT = "after_move:$MARK%(playlist_index|)s|%(filepath)s"

        fun parse(line: String): SavedFile? {
            val s = line.trim()
            if (!s.startsWith(MARK)) return null
            val rest = s.removePrefix(MARK)
            val path = rest.substringAfter('|', "").trim()
            if (path.isEmpty() || path == "NA") return null
            return SavedFile(rest.substringBefore('|').toIntOrNull(), path)
        }
    }
}

/**
 * Playlist indirmesinde hangi videoların bittiğini izler. Listedeki tek bir silinmiş / gizli video
 * yt-dlp'nin hata koduyla çıkmasına yol açar; biten videolar bu yüzden atılmamalı.
 */
class PlaylistTracker(items: String) {

    private val requested: List<Int> = items.split(',').mapNotNull { it.trim().toIntOrNull() }.distinct()
    private val done = LinkedHashSet<Int>()
    private val paths = LinkedHashSet<String>()

    @Synchronized
    fun onSaved(f: SavedFile) {
        paths += f.path
        f.index?.let { done += it }
    }

    val hasSaved: Boolean @Synchronized get() = paths.any { File(it).isFile }
    val remaining: List<Int> @Synchronized get() = requested.filterNot { it in done }

    /** Yeniden denemede yalnızca eksik videolar istenir */
    val remainingItems: String get() = remaining.joinToString(",")

    /** Biten videolar dışındaki her şeyi (yarım parçalar, birleştirilmemiş akışlar) siler */
    @Synchronized
    fun keepOnlySaved(dir: File) {
        val keep = paths.map { File(it).absoluteFile.normalize() }.toSet()
        dir.walkBottomUp().filter { it.isFile && it.absoluteFile.normalize() !in keep }.forEach { it.delete() }
    }
}
