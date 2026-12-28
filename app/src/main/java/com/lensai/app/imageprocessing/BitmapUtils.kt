package com.lensai.app.imageprocessing

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.File
import kotlin.math.max

/** A decode attempt: either a bitmap, or the reason it failed, in words a person can read. */
data class DecodeOutcome(
    val bitmap: Bitmap?,
    val error: String? = null,
    /** Size of the photo on disk, not of the downscaled preview. */
    val sourceWidth: Int = 0,
    val sourceHeight: Int = 0,
) {
    val ok: Boolean get() = bitmap != null
}

object BitmapUtils {

    /**
     * Decodes a photo from a local file, bounded to [maxDim] on the long side and rotated by
     * its EXIF orientation. Everything here works on a file the app already owns, so a photo
     * provider is never asked to hand out the same stream three times.
     *
     * Every failure is reported instead of swallowed: the caller shows the reason on screen.
     */
    fun decodeFile(file: File, maxDim: Int): DecodeOutcome {
        if (!file.exists() || file.length() == 0L) {
            return DecodeOutcome(null, "the copied file is empty (${file.length()} bytes)")
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsError = runCatching { BitmapFactory.decodeFile(file.absolutePath, bounds) }.exceptionOrNull()
        if (boundsError != null) {
            return DecodeOutcome(null, describe(boundsError))
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            // Some formats report no bounds through the header alone (HEIF on some vendor
            // builds, for one). Try a plain decode, then the platform ImageDecoder, which
            // reaches codecs BitmapFactory does not always use.
            val plain = runCatching { BitmapFactory.decodeFile(file.absolutePath) }
            plain.getOrNull()?.let { return DecodeOutcome(scaleToMax(it, maxDim), null) }
            val viaDecoder = runCatching { decodeWithImageDecoder(file, maxDim) }
            viaDecoder.getOrNull()?.let { return DecodeOutcome(it, null) }
            val reason = plain.exceptionOrNull()?.let { describe(it) }
                ?: viaDecoder.exceptionOrNull()?.let { describe(it) }
                ?: "the image header could not be read"
            return DecodeOutcome(null, reason)
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath, options) }
        val bitmap = decoded.getOrNull() ?: runCatching { decodeWithImageDecoder(file, maxDim) }.getOrNull()
            ?: return DecodeOutcome(null, decoded.exceptionOrNull()?.let { describe(it) } ?: "the decoder returned no image")
        val rotation = readRotation(file)
        val turned = if (rotation == 0f) bitmap else rotate(bitmap, rotation)
        val rotated = rotation == 90f || rotation == 270f
        return DecodeOutcome(
            bitmap = turned,
            error = null,
            sourceWidth = if (rotated) bounds.outHeight else bounds.outWidth,
            sourceHeight = if (rotated) bounds.outWidth else bounds.outHeight,
        )
    }

    fun decode(file: File, maxDim: Int): Bitmap? = decodeFile(file, maxDim).bitmap

    /** Platform decoder: covers HEIF and very large images that BitmapFactory refuses. */
    private fun decodeWithImageDecoder(file: File, maxDim: Int): Bitmap? {
        val source = android.graphics.ImageDecoder.createSource(file)
        val bitmap = android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            val longSide = max(info.size.width, info.size.height)
            if (longSide > maxDim) {
                val scale = maxDim.toFloat() / longSide
                decoder.setTargetSize(
                    (info.size.width * scale).toInt().coerceAtLeast(1),
                    (info.size.height * scale).toInt().coerceAtLeast(1),
                )
            }
        }
        return bitmap
    }

    private fun readRotation(file: File): Float = runCatching {
        when (ExifInterface(file.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }.getOrDefault(0f)

    fun sampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        while (max(width, height) / sample > maxDim * 2) sample *= 2
        return sample
    }

    fun rotate(source: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees) }
        val out = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (out != source) source.recycle()
        return out
    }

    fun scaleToMax(source: Bitmap, maxDim: Int): Bitmap {
        val longSide = max(source.width, source.height)
        if (longSide <= maxDim) return source
        val scale = maxDim.toFloat() / longSide
        return Bitmap.createScaledBitmap(
            source,
            (source.width * scale).toInt().coerceAtLeast(1),
            (source.height * scale).toInt().coerceAtLeast(1),
            true,
        )
    }

    /**
     * Keeps a full-resolution render inside a memory budget a 4 GB phone can hold: a 12 MP
     * camera photo is scaled to about 8.5 MP before the pipeline touches it.
     */
    fun capPixels(source: Bitmap, maxPixels: Int = 8_500_000): Bitmap {
        val pixels = source.width.toLong() * source.height.toLong()
        if (pixels <= maxPixels) return source
        val scale = kotlin.math.sqrt(maxPixels.toDouble() / pixels.toDouble()).toFloat()
        val out = Bitmap.createScaledBitmap(
            source,
            (source.width * scale).toInt().coerceAtLeast(1),
            (source.height * scale).toInt().coerceAtLeast(1),
            true,
        )
        if (out != source) source.recycle()
        return out
    }

    /**
     * The decode used for a full-resolution save: bounded on the long side and capped by
     * pixel count, so a 12 MP camera photo cannot push a 4 GB phone into an out-of-memory kill.
     */
    fun decodeForRender(
        file: File,
        maxDim: Int = Pipeline.RENDER_MAX,
        maxPixels: Int = 8_500_000,
    ): Bitmap? {
        val decoded = decode(file, maxDim) ?: return null
        return capPixels(decoded, maxPixels)
    }

    /** Turns an exception into something short enough to show on screen and useful in a report. */
    fun describe(error: Throwable): String {
        val name = error::class.java.simpleName
        val message = error.message?.take(160)?.replace('\n', ' ')
        return if (message.isNullOrBlank()) name else "$name: $message"
    }
}
