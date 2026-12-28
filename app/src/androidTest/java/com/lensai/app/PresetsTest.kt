package com.lensai.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lensai.app.presets.ParamsCodec
import com.lensai.app.presets.Presets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PresetsTest {

    @Test
    fun thereAreNinePresets() {
        assertEquals(9, Presets.all.size)
    }

    @Test
    fun snapseedNaturalKeepsTheMeasuredValues() {
        val p = Presets.snapseedNatural
        assertEquals(20f, p.brightness)
        assertEquals(15f, p.contrast)
        assertEquals(-10f, p.saturation)
        assertEquals(15f, p.ambiance)
        assertEquals(-25f, p.highlights)
        assertEquals(-15f, p.shadows)
        assertEquals(5f, p.warmth)
        assertEquals(7f, p.curveBlack)
        assertEquals(93f, p.curveWhite)
        assertEquals(50f, p.curveMidIn)
        assertEquals(58f, p.curveMidOut)
        assertEquals(15f, p.structure)
        assertEquals(25f, p.sharpening)
        assertTrue(p.faceSelective)
        assertEquals(8f, p.faceBrightness)
        assertEquals(8f, p.faceContrast)
        assertEquals(10f, p.faceStructure)
        assertEquals(10f, p.faceSharpen)
        assertEquals(5f, p.whiteBalance)
        assertEquals(0f, p.tint)
        assertTrue("Snapseed applies White Balance last", p.whiteBalanceLast)
    }

    @Test
    fun everyPresetIsRealWork() {
        for (preset in Presets.all) {
            assertFalse("${preset.id} does nothing", preset.params.isNeutral())
        }
    }

    @Test
    fun paramsSurviveTheCodec() {
        for (preset in Presets.all) {
            val decoded = ParamsCodec.decode(ParamsCodec.encode(preset.params))
            assertEquals(preset.params, decoded)
        }
    }
}
