package com.lensai.app.presets

import androidx.annotation.StringRes
import com.lensai.app.R

data class Preset(
    val id: String,
    @StringRes val nameRes: Int,
    val params: Params,
    val builtIn: Boolean = true,
)

/**
 * The nine built-in recipes. Every value is written exactly as Snapseed shows it and is
 * turned into real pixel operations by imageprocessing/Pipeline.kt.
 * Snapseed Natural is locked: editing it produces a custom copy, the built-in never changes.
 */
object Presets {

    /**
     * The measured Snapseed Natural recipe, in Snapseed's own order:
     * Tune Image -> Curves -> Details -> Selective (face) -> White Balance.
     */
    val snapseedNatural = Params(
        // Tune Image
        brightness = 20f,
        contrast = 15f,
        saturation = -10f,
        ambiance = 15f,
        highlights = -25f,
        shadows = -15f,
        warmth = 5f,
        // Curves: black 7%, white 93%, mid in 50% -> out 58%
        curveBlack = 7f,
        curveWhite = 93f,
        curveMidIn = 50f,
        curveMidOut = 58f,
        // Details
        structure = 15f,
        sharpening = 25f,
        // Selective on the face
        faceSelective = true,
        faceBrightness = 8f,
        faceContrast = 8f,
        faceStructure = 10f,
        faceSharpen = 10f,
        // White Balance: temperature +5, tint 0, applied last
        whiteBalance = 5f,
        tint = 0f,
        whiteBalanceLast = true,
    )

    val warmPortrait = Params(
        brightness = 8f, contrast = 10f, saturation = -4f, ambiance = 10f,
        highlights = -18f, shadows = 8f, warmth = 18f,
        structure = 6f, sharpening = 18f, whiteBalance = 8f,
        faceSelective = true, faceBrightness = 6f, faceContrast = 6f,
        faceStructure = 8f, faceSharpen = 8f,
    )

    val cinematic = Params(
        exposure = -4f, contrast = 22f, saturation = -14f, highlights = -30f,
        shadows = -18f, warmth = 6f, tint = -6f, curves = 18f,
        curveBlack = 4f, curveWhite = 96f, curveMidIn = 50f, curveMidOut = 54f,
        structure = 10f, sharpening = 12f, colorCorrection = -8f, vignette = 22f,
    )

    val hdrNatural = Params(
        contrast = 18f, ambiance = 35f, highlights = -40f, shadows = 35f,
        saturation = -6f, structure = 28f, sharpening = 14f, whiteBalance = 10f,
    )

    val softPortrait = Params(
        brightness = 10f, contrast = -8f, saturation = -6f, ambiance = 8f,
        highlights = -22f, shadows = 14f, warmth = 6f, noiseReduction = 30f,
        structure = 4f, sharpening = 8f, faceSelective = true,
        faceBrightness = 8f, faceContrast = 4f, faceStructure = 6f, faceSharpen = 6f,
        vignette = 10f,
    )

    val night = Params(
        exposure = 18f, brightness = 12f, contrast = 12f, highlights = -30f,
        shadows = 40f, saturation = 6f, noiseReduction = 45f, structure = 12f,
        sharpening = 16f, whiteBalance = 25f, vignette = 14f,
    )

    val vintage = Params(
        saturation = -28f, contrast = -6f, warmth = 22f, tint = 8f,
        highlights = -12f, shadows = 18f, curves = 10f, curveBlack = 10f,
        curveWhite = 92f, curveMidIn = 50f, curveMidOut = 46f,
        colorCorrection = -12f, gamma = -6f, vignette = 28f,
    )

    val professional = Params(
        contrast = 14f, saturation = 8f, ambiance = 12f, highlights = -14f,
        shadows = 10f, warmth = 4f, structure = 12f, sharpening = 22f,
        noiseReduction = 10f, whiteBalance = 12f, vignette = 6f,
    )

    val clearDetails = Params(
        contrast = 10f, ambiance = 14f, highlights = -10f, shadows = 8f,
        structure = 30f, sharpening = 35f, noiseReduction = 8f, colorCorrection = 6f,
    )

    val all: List<Preset> = listOf(
        Preset("snapseed_natural", R.string.preset_snapseed, snapseedNatural),
        Preset("warm_portrait", R.string.preset_warm_portrait, warmPortrait),
        Preset("cinematic", R.string.preset_cinematic, cinematic),
        Preset("hdr_natural", R.string.preset_hdr, hdrNatural),
        Preset("soft_portrait", R.string.preset_soft_portrait, softPortrait),
        Preset("night", R.string.preset_night, night),
        Preset("vintage", R.string.preset_vintage, vintage),
        Preset("professional", R.string.preset_pro, professional),
        Preset("clear_details", R.string.preset_clear, clearDetails),
    )

    fun byId(id: String): Preset? = all.firstOrNull { it.id == id }
}
