package com.kyledenver.productionlab.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Keeps small copies of the photos Kyle adds, inside the app's private storage. */
@Singleton
class PhotoStore @Inject constructor(@ApplicationContext private val context: Context) {

    private val folder = File(context.filesDir, "photos").apply { mkdirs() }

    /** Returns the value to store on the product, or null if the picture could not be read. */
    suspend fun import(uri: Uri): String? = withContext(Dispatchers.IO) {
        val bitmap = runCatching { decode(uri) }.getOrNull() ?: return@withContext null
        val name = "${UUID.randomUUID()}.jpg"
        val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
        write(name, bytes)
        "file:$name"
    }

    fun file(photo: String): File = File(folder, File(photo.removePrefix("file:")).name)

    fun read(photo: String): ByteArray? = file(photo).takeIf { it.exists() }?.readBytes()

    fun write(name: String, bytes: ByteArray) = File(folder, File(name).name).writeBytes(bytes)

    private fun decode(uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val scale = SIZE.toFloat() / maxOf(info.size.width, info.size.height)
                if (scale < 1f) {
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1),
                    )
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = (maxOf(bounds.outWidth, bounds.outHeight) / SIZE).coerceAtLeast(1)
        }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    private companion object { const val SIZE = 500 }
}
