package uz.savevid.app

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

object GallerySaver {

    private const val ALBUM = "SaveVid"

    private fun isImage(file: File) =
        file.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp", "heic")

    private fun mimeOf(file: File): String = when (file.extension.lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mov" -> "video/quicktime"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "heic" -> "image/heic"
        else -> "video/mp4"
    }

    /** Faylni galereyaga ko'chiradi va uning Uri manzilini qaytaradi. */
    fun save(context: Context, file: File): Uri {
        val image = isImage(file)
        val mime = mimeOf(file)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val collection = if (image)
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

            val baseDir = if (image) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_MOVIES
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$baseDir/$ALBUM")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values)
                ?: throw IllegalStateException("Galereyaga yozib bo'lmadi")
            try {
                resolver.openOutputStream(uri)!!.use { out ->
                    file.inputStream().use { it.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
            return uri
        } else {
            @Suppress("DEPRECATION")
            val base = Environment.getExternalStoragePublicDirectory(
                if (image) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_MOVIES
            )
            val dir = File(base, ALBUM).apply { mkdirs() }
            var target = File(dir, file.name)
            var i = 1
            while (target.exists()) {
                target = File(dir, "${file.nameWithoutExtension}_$i.${file.extension}"); i++
            }
            file.copyTo(target)
            MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf(mime), null)
            return FileProvider.getUriForFile(context, "${context.packageName}.files", target)
        }
    }
}
