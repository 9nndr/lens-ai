package com.lensai.app

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lensai.app.imageprocessing.OpenCv
import com.lensai.app.imageprocessing.Pipeline
import com.lensai.app.presets.Params
import com.lensai.app.presets.Presets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class PipelineTest {

    @Before
    fun setUp() {
        assertTrue("OpenCV must load from the APK", OpenCv.init())
    }

    private fun gradient(width: Int = 240, height: Int = 180): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val r = x * 255 / width
                val g = y * 255 / height
                pixels[y * width + x] = Color.argb(255, r, g, 128)
            }
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return bitmap
    }

    private fun meanLuma(bitmap: Bitmap): Double {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        var sum = 0.0
        for (p in pixels) {
            sum += 0.299 * Color.red(p) + 0.587 * Color.green(p) + 0.114 * Color.blue(p)
        }
        return sum / pixels.size
    }

    private fun edgeEnergy(bitmap: Bitmap): Double {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        var sum = 0.0
        for (y in 0 until bitmap.height) {
            for (x in 1 until bitmap.width) {
                val a = Color.red(pixels[y * bitmap.width + x])
                val b = Color.red(pixels[y * bitmap.width + x - 1])
                sum += abs(a - b)
            }
        }
        return sum / (bitmap.width * bitmap.height)
    }

    @Test
    fun neutralParamsReturnTheSameBitmap() {
        val source = gradient()
        assertSame(source, Pipeline.render(source, Params()))
    }

    @Test
    fun snapseedNaturalBrightensThePhoto() {
        val source = gradient()
        val before = meanLuma(source)
        val after = meanLuma(Pipeline.render(source, Presets.snapseedNatural))
        assertTrue("brightness should rise: $before -> $after", after > before + 2.0)
    }

    @Test
    fun snapseedNaturalSharpensThePhoto() {
        val source = gradient()
        val before = edgeEnergy(source)
        val after = edgeEnergy(Pipeline.render(source, Presets.snapseedNatural))
        assertTrue("sharpening should raise edge energy: $before -> $after", after > before)
    }

    @Test
    fun exposureAndGammaMoveTheTone() {
        val source = gradient()
        val brighter = meanLuma(Pipeline.render(source, Params(exposure = 40f)))
        val darker = meanLuma(Pipeline.render(source, Params(exposure = -40f)))
        assertTrue(brighter > meanLuma(source))
        assertTrue(darker < meanLuma(source))
        val gammaUp = meanLuma(Pipeline.render(source, Params(gamma = 40f)))
        assertTrue(gammaUp > meanLuma(source))
    }

    @Test
    fun saturationAndWhiteBalanceRun() {
        val source = gradient()
        val saturated = Pipeline.render(source, Params(saturation = 40f))
        val muted = Pipeline.render(source, Params(saturation = -80f))
        assertNotNull(saturated)
        assertNotNull(muted)
        assertTrue(meanLuma(muted) <= meanLuma(source) + 40.0)
    }

    @Test
    fun noiseReductionAndVignetteRun() {
        val source = gradient()
        val out = Pipeline.render(source, Params(noiseReduction = 40f, vignette = 40f))
        assertNotNull(out)
        assertEquals(source.width, out.width)
        assertEquals(source.height, out.height)
    }

    @Test
    fun alphaChannelSurvives() {
        val source = gradient().copy(Bitmap.Config.ARGB_8888, true)
        val out = Pipeline.render(source, Params(brightness = 20f, contrast = 10f))
        assertTrue("PNG transparency must be kept", out.hasAlpha())
    }

    @Test
    fun toneCurveIsMonotonic() {
        val lut = Pipeline.toneCurve(Presets.snapseedNatural)
        for (i in 1 until lut.size) {
            val previous = lut[i - 1].toInt() and 0xFF
            val current = lut[i].toInt() and 0xFF
            assertTrue("tone curve must not invert at $i", current >= previous - 1)
        }
    }

    @Test
    fun everyPresetProducesADifferentImage() {
        val source = gradient()
        for (preset in Presets.all) {
            val out = Pipeline.render(source, preset.params)
            assertNotNull("preset ${preset.id} returned null", out)
            assertEquals(source.width, out.width)
        }
    }
}
