package io.github.samulvanunu.konsey.core

import android.content.ClipData
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore

/**
 * Paylaşım ve "birlikte aç": diğer uygulamalara dosyanın gerçek adı, türü ve önizlemesiyle gider.
 * (Önceden paylaşım ekranında "1000243378" gibi bir numara ve "?" simgesi görünüyordu.)
 */
object Share {

    private val audioExt = setOf("mp3", "m4a", "opus", "ogg", "wav", "flac", "aac")

    fun mimeFor(name: String, isAudio: Boolean): String = when (name.substringAfterLast('.', "").lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> if (isAudio) "audio/webm" else "video/webm"
        "mkv" -> "video/x-matroska"
        "mov" -> "video/quicktime"
        "ts" -> "video/mp2t"
        "mp3" -> "audio/mpeg"
        "m4a", "aac" -> "audio/mp4"
        "opus", "ogg" -> "audio/ogg"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        else -> if (isAudio) "audio/*" else "video/*"
    }

    /**
     * İndirilenler (Downloads) adresini Video/Ses koleksiyonu adresine çevirir:
     * hedef uygulamalar orada küçük resim ve dosya adını doğru gösterir.
     */
    private fun mediaUri(context: Context, uri: Uri, isAudio: Boolean): Uri {
        if (uri.authority != MediaStore.AUTHORITY) return uri
        val id = uri.lastPathSegment?.toLongOrNull() ?: return uri
        val target = ContentUris.withAppendedId(
            if (isAudio) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            id,
        )
        val readable = runCatching {
            context.contentResolver.query(target, arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use { it.count > 0 } ?: false
        }.getOrDefault(false)
        return if (readable) target else uri
    }

    private fun prepare(context: Context, uri: Uri, name: String): Triple<Uri, String, Boolean> {
        val isAudio = name.substringAfterLast('.', "").lowercase() in audioExt
        return Triple(mediaUri(context, uri, isAudio), mimeFor(name, isAudio), isAudio)
    }

    fun share(context: Context, uri: Uri, name: String, title: String): Boolean = runCatching {
        val (u, mime, _) = prepare(context, uri, name)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, u)
            putExtra(Intent.EXTRA_TITLE, title)
            putExtra(Intent.EXTRA_SUBJECT, title)
            clipData = ClipData.newUri(context.contentResolver, name, u)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(send, title).apply {
                clipData = send.clipData
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        )
    }.isSuccess

    fun openWith(context: Context, uri: Uri, name: String, title: String): Boolean = runCatching {
        val (u, mime, _) = prepare(context, uri, name)
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(u, mime)
            clipData = ClipData.newUri(context.contentResolver, name, u)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(view, title))
    }.isSuccess
}
