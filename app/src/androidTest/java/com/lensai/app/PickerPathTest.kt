package com.lensai.app

import android.content.ContentValues
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lensai.app.imageprocessing.BitmapUtils
import com.lensai.app.imageprocessing.Pipeline
import com.lensai.app.storage.ImageStore
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.max

/**
 * The path a real gallery pick takes: a content:// uri from MediaStore, a copy into app
 * storage, then a decode of that copy. The emulator UI run uses the same path, so a photo
 * that opens here is a photo that opens on his phone.
 */
@RunWith(AndroidJUnit4::class)
class PickerPathTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val testContext = InstrumentationRegistry.getInstrumentation().context

    private fun insertLargePhoto(): Uri {
        val bytes = testContext.assets.open("large_photo.jpg").use { it.readBytes() }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "lensai_test_${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/LensAITest")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw AssertionError("could not insert a test photo")
        context.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        context.contentResolver.update(uri, values, null, null)
        return uri
    }

    @Test
    fun aTwelveMegapixelGalleryPickOpens() {
        val uri = insertLargePhoto()
        try {
            val imported = ImageStore.importImageResult(context, uri)
            assertNotNull("import failed: ${imported.error}", imported.file)
            val file = imported.file!!
            assertTrue("the copy is empty", file.length() > 0)

            val decoded = BitmapUtils.decodeFile(file, Pipeline.PREVIEW_MAX)
            assertNotNull("decode failed: ${decoded.error}", decoded.bitmap)
            val bitmap = decoded.bitmap!!
            assertTrue("decoded nothing", bitmap.width > 0 && bitmap.height > 0)
            assertTrue(
                "the preview must stay bounded, got ${bitmap.width}x${bitmap.height}",
                max(bitmap.width, bitmap.height) <= Pipeline.PREVIEW_MAX * 2,
            )
            val render = BitmapUtils.decode(file, Pipeline.RENDER_MAX)
            assertNotNull("full-size decode failed", render)
            assertTrue("full-size render must be capped", render!!.width.toLong() * render.height <= 9_000_000)
            file.delete()
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }

    @Test
    fun aBrokenUriReportsAReasonInsteadOfFailingSilently() {
        val bogus = Uri.parse("content://com.example.nothing/photo/1")
        val imported = ImageStore.importImageResult(context, bogus)
        assertNull(imported.file)
        assertTrue("expected a readable reason, got '${imported.error}'", !imported.error.isNullOrBlank())
    }
}
