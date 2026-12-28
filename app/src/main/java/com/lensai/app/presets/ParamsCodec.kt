package com.lensai.app.presets

/** Compact, dependency-free encoding so custom preset copies can live in preferences. */
object ParamsCodec {

    fun encode(p: Params): String = listOf(
        p.brightness, p.contrast, p.saturation, p.ambiance, p.highlights, p.shadows,
        p.warmth, p.tint, p.curves, p.structure, p.sharpening, p.noiseReduction,
        p.whiteBalance, p.exposure, p.colorCorrection, p.gamma, p.vignette,
        p.curveBlack, p.curveWhite, p.curveMidIn, p.curveMidOut,
        if (p.faceSelective) 1f else 0f,
        p.faceBrightness, p.faceContrast, p.faceStructure, p.faceSharpen,
        p.faceNoise, p.faceWarmth,
        p.faceCx, p.faceCy, p.faceRx, p.faceRy, p.faceFeather,
        if (p.whiteBalanceLast) 1f else 0f,
    ).joinToString(",")

    fun decode(raw: String): Params? {
        val parts = raw.split(",")
        if (parts.size != 34) return null
        val v = parts.mapNotNull { it.trim().toFloatOrNull() }
        if (v.size != 34) return null
        return Params(
            brightness = v[0], contrast = v[1], saturation = v[2], ambiance = v[3],
            highlights = v[4], shadows = v[5], warmth = v[6], tint = v[7], curves = v[8],
            structure = v[9], sharpening = v[10], noiseReduction = v[11],
            whiteBalance = v[12], exposure = v[13], colorCorrection = v[14],
            gamma = v[15], vignette = v[16],
            curveBlack = v[17], curveWhite = v[18], curveMidIn = v[19], curveMidOut = v[20],
            faceSelective = v[21] > 0.5f,
            faceBrightness = v[22], faceContrast = v[23], faceStructure = v[24],
            faceSharpen = v[25],
            faceNoise = v[26], faceWarmth = v[27],
            faceCx = v[28], faceCy = v[29], faceRx = v[30], faceRy = v[31],
            faceFeather = v[32],
            whiteBalanceLast = v[33] > 0.5f,
        )
    }
}
