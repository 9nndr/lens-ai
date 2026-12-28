package com.lensai.app.presets

import androidx.annotation.StringRes
import com.lensai.app.R

/**
 * Every local adjustment lives here. Values use the same units Snapseed shows
 * (-100..+100 for the tone and colour tools, 0..100 for noise reduction), so a preset
 * can be written exactly as it appears in Snapseed. Pipeline.kt documents how each
 * value maps onto the internal processing ranges.
 */
data class Params(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val ambiance: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val curves: Float = 0f,
    val structure: Float = 0f,
    val sharpening: Float = 0f,
    val noiseReduction: Float = 0f,
    val whiteBalance: Float = 0f,
    val exposure: Float = 0f,
    val colorCorrection: Float = 0f,
    val gamma: Float = 0f,
    val vignette: Float = 0f,
    val curveBlack: Float = 0f,
    val curveWhite: Float = 100f,
    val curveMidIn: Float = 50f,
    val curveMidOut: Float = 50f,
    val faceSelective: Boolean = false,
    val faceBrightness: Float = 0f,
    val faceContrast: Float = 0f,
    val faceStructure: Float = 0f,
    val faceSharpen: Float = 0f,
    val faceNoise: Float = 0f,
    val faceWarmth: Float = 0f,
    val faceCx: Float = 0.5f,
    val faceCy: Float = 0.42f,
    val faceRx: Float = 0.20f,
    val faceRy: Float = 0.26f,
    val faceFeather: Float = 0.45f,
    /** Snapseed applies White Balance last; presets can ask for that order. */
    val whiteBalanceLast: Boolean = false,
) {
    fun valueOf(tool: Tool): Float = when (tool) {
        Tool.BRIGHTNESS -> brightness
        Tool.CONTRAST -> contrast
        Tool.SATURATION -> saturation
        Tool.AMBIANCE -> ambiance
        Tool.HIGHLIGHTS -> highlights
        Tool.SHADOWS -> shadows
        Tool.WARMTH -> warmth
        Tool.TINT -> tint
        Tool.CURVES -> curves
        Tool.STRUCTURE -> structure
        Tool.SHARPENING -> sharpening
        Tool.NOISE_REDUCTION -> noiseReduction
        Tool.WHITE_BALANCE -> whiteBalance
        Tool.EXPOSURE -> exposure
        Tool.COLOR_CORRECTION -> colorCorrection
        Tool.GAMMA -> gamma
        Tool.VIGNETTE -> vignette
    }

    fun with(tool: Tool, value: Float): Params = when (tool) {
        Tool.BRIGHTNESS -> copy(brightness = value)
        Tool.CONTRAST -> copy(contrast = value)
        Tool.SATURATION -> copy(saturation = value)
        Tool.AMBIANCE -> copy(ambiance = value)
        Tool.HIGHLIGHTS -> copy(highlights = value)
        Tool.SHADOWS -> copy(shadows = value)
        Tool.WARMTH -> copy(warmth = value)
        Tool.TINT -> copy(tint = value)
        Tool.CURVES -> copy(curves = value)
        Tool.STRUCTURE -> copy(structure = value)
        Tool.SHARPENING -> copy(sharpening = value)
        Tool.NOISE_REDUCTION -> copy(noiseReduction = value)
        Tool.WHITE_BALANCE -> copy(whiteBalance = value)
        Tool.EXPOSURE -> copy(exposure = value)
        Tool.COLOR_CORRECTION -> copy(colorCorrection = value)
        Tool.GAMMA -> copy(gamma = value)
        Tool.VIGNETTE -> copy(vignette = value)
    }

    fun resetTool(tool: Tool): Params = with(tool, 0f)

    val hasFaceAdjustments: Boolean
        get() = faceSelective &&
            (faceBrightness != 0f || faceContrast != 0f || faceStructure != 0f ||
                faceSharpen != 0f || faceNoise != 0f || faceWarmth != 0f)

    val hasCurvePoints: Boolean
        get() = curveBlack != 0f || curveWhite != 100f || curveMidIn != 50f || curveMidOut != 50f

    fun isNeutral(): Boolean =
        brightness == 0f && contrast == 0f && saturation == 0f && ambiance == 0f &&
            highlights == 0f && shadows == 0f && warmth == 0f && tint == 0f && curves == 0f &&
            structure == 0f && sharpening == 0f && noiseReduction == 0f && whiteBalance == 0f &&
            exposure == 0f && colorCorrection == 0f && gamma == 0f && vignette == 0f &&
            !hasCurvePoints && !hasFaceAdjustments
}

enum class Tool(
    @StringRes val label: Int,
    val min: Float = -100f,
    val max: Float = 100f,
) {
    BRIGHTNESS(R.string.tool_brightness),
    CONTRAST(R.string.tool_contrast),
    SATURATION(R.string.tool_saturation),
    AMBIANCE(R.string.tool_ambiance),
    HIGHLIGHTS(R.string.tool_highlights),
    SHADOWS(R.string.tool_shadows),
    WARMTH(R.string.tool_warmth),
    TINT(R.string.tool_tint),
    CURVES(R.string.tool_curves),
    STRUCTURE(R.string.tool_structure),
    SHARPENING(R.string.tool_sharpening),
    NOISE_REDUCTION(R.string.tool_noise, 0f, 100f),
    WHITE_BALANCE(R.string.tool_white_balance),
    EXPOSURE(R.string.tool_exposure),
    COLOR_CORRECTION(R.string.tool_color_correction),
    GAMMA(R.string.tool_gamma),
    VIGNETTE(R.string.tool_vignette),
}

/** The 17 tools, grouped by what they do, for the editor's tool bar. */
data class ToolGroup(@StringRes val label: Int, val tools: List<Tool>)

val toolGroups: List<ToolGroup> = listOf(
    ToolGroup(
        R.string.group_light,
        listOf(
            Tool.BRIGHTNESS, Tool.EXPOSURE, Tool.CONTRAST, Tool.HIGHLIGHTS,
            Tool.SHADOWS, Tool.GAMMA, Tool.CURVES,
        ),
    ),
    ToolGroup(
        R.string.group_color,
        listOf(
            Tool.SATURATION, Tool.WARMTH, Tool.TINT, Tool.WHITE_BALANCE,
            Tool.COLOR_CORRECTION, Tool.AMBIANCE,
        ),
    ),
    ToolGroup(
        R.string.group_detail,
        listOf(Tool.STRUCTURE, Tool.SHARPENING, Tool.NOISE_REDUCTION, Tool.VIGNETTE),
    ),
)
