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
        val bitmap = Bitmap.createBitmap(160, 120, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(120, 90, 200))
        val uri = ImageStore.saveToGallery(context, bitmap, 95, false)
        assertNotNull("the gallery insert returned no uri", uri)
        val bytes = context.contentResolver.openInputStream(uri!!)!!.use { it.readBytes() }
        assertTrue("the saved image is empty", bytes.size > 512)
        context.contentResolver.delete(uri, null, null)
    }

    @Test
    fun aPngWithTransparencyStaysAPng() {
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        val uri = ImageStore.saveToGallery(context, bitmap, 95, true)
        assertNotNull(uri)
        val type = context.contentResolver.getType(uri!!)
        assertTrue("expected an image/png, got $type", type == null || type.contains("png"))
        context.contentResolver.delete(uri, null, null)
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
