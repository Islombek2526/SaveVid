package uz.avtodiag.obd.care.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

/**
 * Avtomobil va chek rasmlari ilovaning ichki xotirasiga nusxalanadi (galereyadan o'chirilsa ham qoladi).
 * Katta rasm kichraytiriladi va EXIF bo'yicha to'g'ri burib saqlanadi.
 */
@Singleton
class PhotoStore @Inject constructor(@ApplicationContext private val context: Context) {
    val dir: File get() = File(context.filesDir, DIR).apply { mkdirs() }

    fun file(name: String): File = File(dir, name)

    /** Kamera uchun vaqtinchalik fayl (FileProvider orqali beriladi). */
    fun newCameraFile(): File = File(File(context.cacheDir, "camera").apply { mkdirs() }, "shot_${System.currentTimeMillis()}.jpg")

    suspend fun import(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return@runCatching null
            val rotation = resolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
            val scale = MAX_SIDE.toFloat() / max(raw.width, raw.height)
            val m = Matrix().apply {
                if (scale < 1f) postScale(scale, scale)
                if (rotation != 0f) postRotate(rotation)
            }
            val bmp = if (m.isIdentity) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            val name = "${UUID.randomUUID()}.jpg"
            file(name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            name
        }.getOrNull()
    }

    fun delete(name: String?) {
        if (name == null || !isSafeName(name)) return
        file(name).delete()
    }

    companion object {
        const val DIR = "photos"
        const val MAX_SIDE = 1600
        private val SAFE = Regex("[A-Za-z0-9_-][A-Za-z0-9._-]{0,127}")

        /** Faqat oddiy fayl nomi (papka belgilari va ".." yo'q) — zaxiradan kelgan nomlar ham shu bilan tekshiriladi. */
        fun isSafeName(name: String): Boolean = SAFE.matches(name) && !name.contains("..")
    }
}
