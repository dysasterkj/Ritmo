package com.kjota.ritmo.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.io.File

/** Copias en carpetas públicas (Música/Ritmo y Películas/Ritmo) para poder verlas y abrirlas desde el explorador de archivos. */
object PublicFiles {
    const val MUSIC = "Music/Ritmo"
    const val VIDEO = "Movies/Ritmo"

    fun safeName(s: String): String = s.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(90).ifEmpty { "ritmo" }

    fun mimeAudio(ext: String) = when (ext.lowercase()) {
        "m4a", "mp4" -> "audio/mp4"
        "webm" -> "audio/webm"
        "opus", "ogg" -> "audio/ogg"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/x-wav"
        else -> "audio/mp4"
    }

    fun mimeVideo(ext: String) = when (ext.lowercase()) {
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        else -> "video/mp4"
    }

    /** Copia [src] a la carpeta pública. Devuelve true si quedó guardado. */
    fun save(ctx: Context, src: File, displayName: String, mime: String, video: Boolean): Boolean {
        val cr = ctx.applicationContext.contentResolver
        val coll = if (video) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, if (video) VIDEO else MUSIC)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = cr.insert(coll, cv) ?: return false
        return try {
            cr.openOutputStream(uri)!!.use { o -> src.inputStream().use { it.copyTo(o) } }
            cv.clear(); cv.put(MediaStore.MediaColumns.IS_PENDING, 0)
            cr.update(uri, cv, null, null)
            true
        } catch (_: Throwable) {
            try { cr.delete(uri, null, null) } catch (_: Throwable) { }
            false
        }
    }

    /** Abre una carpeta del almacenamiento interno (p. ej. "Movies/Ritmo") en el explorador de archivos. */
    fun openFolder(ctx: Context, relative: String): Boolean {
        val app = ctx.applicationContext
        return try {
            val uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:$relative")
            app.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, DocumentsContract.Document.MIME_TYPE_DIR)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        } catch (_: Throwable) {
            try {
                app.startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (_: Throwable) { false }
        }
    }

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("ritmo_public", Context.MODE_PRIVATE)

    fun exportedIds(ctx: Context): Set<String> = sp(ctx).getStringSet("audio", emptySet()) ?: emptySet()

    fun markExported(ctx: Context, id: String) {
        sp(ctx).edit().putStringSet("audio", exportedIds(ctx) + id).apply()
    }
}
