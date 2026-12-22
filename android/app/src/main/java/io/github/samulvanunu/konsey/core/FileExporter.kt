package io.github.samulvanunu.konsey.core

import java.io.File

/**
 * Biten dosyaları iş klasöründen kalıcı klasöre taşır. Android bağımlılığı yoktur.
 * Kural: bir dosyanın aslı, ancak kopyası başarıyla yazıldıktan sonra silinir.
 */
object FileExporter {

    data class Result(
        /** (gösterilecek göreli yol, içerik adresi) */
        val saved: List<Pair<String, String>>,
        /** Kopyalanamayan dosyalar; iş klasöründe duruyorlar */
        val failed: List<File>,
        val cause: Throwable? = null,
    )

    private fun isPartial(name: String) =
        name.endsWith(".part") || name.contains(".part-Frag") || name.endsWith(".ytdl") || name.endsWith(".temp")

    fun exportable(dir: File): List<File> =
        dir.walkTopDown().filter { it.isFile && !isPartial(it.name) }.sortedBy { it.path }.toList()

    /** [copy] başarılıysa sonucu döndürür, değilse hata fırlatır */
    fun export(dir: File, copy: (File) -> Pair<String, String>): Result {
        val saved = mutableListOf<Pair<String, String>>()
        val failed = mutableListOf<File>()
        var cause: Throwable? = null
        exportable(dir).forEach { file ->
            try {
                saved += copy(file)
                file.delete() // yer açar: sonraki dosya da sığabilsin
            } catch (e: Exception) {
                failed += file
                if (cause == null) cause = e
            }
        }
        if (failed.isEmpty()) dir.deleteRecursively()
        return Result(saved, failed, cause)
    }

    fun isStorageFull(t: Throwable?): Boolean =
        generateSequence(t) { it.cause }.take(8).any {
            val m = it.message.orEmpty()
            "ENOSPC" in m || "No space left" in m
        }
}
