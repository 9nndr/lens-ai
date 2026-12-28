package com.lensai.app.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.lensai.app.imageprocessing.BitmapUtils
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

object ImageStore {

    private const val FOLDER = "Lens AI"

    fun originalsDir(context: Context): File =
        File(context.filesDir, "originals").apply { mkdirs() }

    fun editedDir(context: Context): File =
        File(context.filesDir, "edited").apply { mkdirs() }

    /**
     * Copies the picked photo into app storage so the edit survives the picker's cache.
     *
     * A picker hands back a content:// uri with a one-off read grant, and some providers are
     * picky about how they are opened, so this tries the normal stream first and falls back to
     * a file descriptor. The copy is the only time the provider is touched; everything after
     * that works on our own file. The reason for a failure is returned, never swallowed.
     */
    fun importImage(context: Context, uri: Uri): File? = importImageResult(context, uri).file

    data class ImportResult(val file: File? = null, val error: String? = null)

    fun importImageResult(context: Context, uri: Uri): ImportResult {
        val target = File(originalsDir(context), "img_${UUID.randomUUID()}.${extensionOf(context, uri)}")
        val streamError = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input: InputStream ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("the provider returned no stream for $uri")
        }.exceptionOrNull()
        if (streamError == null && target.length() > 0) return ImportResult(target)

        val firstError = streamError?.let { BitmapUtils.describe(it) }
        target.delete()
        val fdError = runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                java.io.FileInputStream(pfd.fileDescriptor).use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            } ?: throw IllegalStateException("the provider returned no file descriptor for $uri")
        }.exceptionOrNull()
        if (fdError == null && target.length() > 0) return ImportResult(target)

        val detail = listOfNotNull(firstError, fdError?.let { BitmapUtils.describe(it) })
            .joinToString(" / ")
            .ifBlank { "the copy came back empty" }
        return ImportResult(null, detail)
    }

    fun copyInto(context: Context, file: File, dir: File, extension: String): File {
        val target = File(dir, "img_${UUID.randomUUID()}.$extension")
        file.inputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
        return target
    }

    fun saveBitmap(file: File, bitmap: Bitmap, quality: Int, forcePng: Boolean): Boolean =
        runCatching {
            FileOutputStream(file).use { out ->
                if (forcePng) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } else {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                }
            }
            true
        }.getOrDefault(false)

    fun saveToGallery(
        context: Context,
        bitmap: Bitmap,
        quality: Int,
        keepAlpha: Boolean,
    ): Uri? {
        // Only a source that really carries transparency is written as PNG; everything else
        // is JPEG so the export-quality setting actually means something.
        val png = keepAlpha
        val mime = if (png) "image/png" else "image/jpeg"
        val name = "LensAI_${System.currentTimeMillis()}.${if (png) "png" else "jpg"}"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$FOLDER")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        val ok = runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                if (png) bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                else bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            true
        }.getOrDefault(false)
        if (!ok) {
            resolver.delete(uri, null, null)
            return null
        }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri
    }

    fun saveToTree(context: Context, treeUri: Uri, bitmap: Bitmap, quality: Int, name: String): Uri? {
        val resolver = context.contentResolver
        val docUri = runCatching {
            val docId = android.provider.DocumentsContract.getTreeDocumentId(treeUri)
            android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        }.getOrNull() ?: return null
        val created = runCatching {
            android.provider.DocumentsContract.createDocument(resolver, docUri, "image/jpeg", name)
        }.getOrNull() ?: return null
        return runCatching {
            resolver.openOutputStream(created)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            created
        }.getOrNull()
    }

    fun fileUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun share(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }

    private fun extensionOf(context: Context, uri: Uri): String {
        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
        return when {
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            else -> "jpg"
        }
    }

    fun isWebp(context: Context, uri: Uri): Boolean =
        (context.contentResolver.getType(uri) ?: "").contains("webp")
}

/** A private file plus a content uri the camera app can write to. */
fun captureTarget(context: Context): Pair<File, Uri> {
    val dir = File(context.cacheDir, "captures").apply { mkdirs() }
    val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
    val uri = androidx.core.content.FileProvider.getUriForFile(
        context, "${context.packageName}.fileprovider", file
    )
    return file to uri
}
