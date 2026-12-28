package com.lensai.app

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lensai.app.database.EditRecord
import com.lensai.app.imageprocessing.Pipeline
import com.lensai.app.presets.ParamsCodec
import com.lensai.app.presets.Presets
import com.lensai.app.storage.ImageStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SaveTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun exportingWritesAReadableGalleryFile() {
        // a real gradient, so the encoded file cannot be a few hundred bytes of flat colour
        val width = 240
        val height = 180
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height) { i ->
            Color.rgb(i % 255, (i / width) % 255, (i * 7) % 255)
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        val saved = ImageStore.saveToGallery(context, bitmap, 95, false)
            ?: throw AssertionError("the gallery insert returned no uri")
        var size = 0
        for (attempt in 0 until 10) {
            size = context.contentResolver.openInputStream(saved)?.use { it.readBytes().size } ?: 0
            if (size > 0) break
            Thread.sleep(200)
        }
        assertTrue("the saved image is empty", size > 1000)
        val type = context.contentResolver.getType(saved)
        assertTrue("an opaque photo must export as JPEG, got $type", type == null || type.contains("jpeg"))
        context.contentResolver.delete(saved, null, null)
    }

    @Test
    fun aPngWithTransparencyStaysAPng() {
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        val saved = ImageStore.saveToGallery(context, bitmap, 95, true)
            ?: throw AssertionError("the gallery insert returned no uri")
        val type = context.contentResolver.getType(saved)
        assertTrue("expected an image/png, got $type", type == null || type.contains("png"))
        context.contentResolver.delete(saved, null, null)
    }

    @Test
    fun theEditHistoryStoresAndDeletesARow() = runBlocking {
        val dao = (context.applicationContext as LensApp).database.editDao()
        val id = dao.insert(
            EditRecord(
                originalPath = "/tmp/original.jpg",
                editedPath = "/tmp/edited.jpg",
                timestamp = System.currentTimeMillis(),
                presetName = "Snapseed Natural",
                editType = "local",
                params = ParamsCodec.encode(Presets.snapseedNatural),
            )
        )
        assertTrue("insert returned $id", id > 0)
        val stored = dao.byId(id)
        assertNotNull(stored)
        assertTrue(stored!!.presetName == "Snapseed Natural")
        dao.delete(id)
    }

    @Test
    fun theFullResolutionRenderKeepsTheSize() {
        val source = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        val out = Pipeline.render(source, Presets.snapseedNatural)
        assertTrue(out.width == 320 && out.height == 240)
    }
}
