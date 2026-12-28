package com.lensai.app.imageprocessing

import android.graphics.Bitmap
import com.lensai.app.presets.Params
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The whole local pipeline, in OpenCV.
 *
 * Mapping from the Snapseed-style values kept in Params onto internal processing:
 *  - exposure   -100..100 -> EV -2..+2 (linear gain 0.25x .. 4x on every channel)
 *  - brightness -100..100 -> +/- 28 levels added to L in CIELAB (Snapseed's +20 is a light lift)
 *  - contrast   -100..100 -> S-curve slope 1 + 0.6 * v/100 around the mid grey
 *  - saturation -100..100 -> HSV saturation gain 1 + 0.6 * v/100
 *  - ambiance   -100..100 -> CLAHE on L, clip 1 + 2.5 * v/100, 8x8 tiles (+ a small saturation lift);
 *                             negative values blend L toward a wide blur instead
 *  - highlights -100..100 -> levels above 165 compressed or expanded by up to 75%
 *  - shadows    -100..100 -> levels below 90 scaled by up to 90%
 *  - warmth     -100..100 -> red gain 1 + 0.004v, blue gain 1 - 0.004v (green untouched)
 *  - tint       -100..100 -> green gain 1 - 0.003v (positive tint = magenta)
 *  - curves     -100..100 -> extra S-curve around the mid point, blended by |v|/100
 *  - structure  -100..100 -> unsharp mask on L, radius = long side / 120, amount v/100
 *  - sharpening -100..100 -> unsharp mask on L, radius 1.2 px, amount 1.5 * v/100
 *  - noise      -0..100   -> bilateral filter, sigmaColor 20 + 1.5v
 *  - white bal. -100..100 -> gray-world gains blended by v/100 (negative doubles the cast)
 *  - colour corr -100..100 -> vibrance LUT on HSV S: low saturation moves most
 *  - gamma      -100..100 -> LUT gamma 1 / (1 + 0.8 * v/100)
 *  - vignette   -100..100 -> radial edge darkening (positive) or lightening (negative)
 *  - curves points (percent) -> piecewise-linear tone curve: black, mid in/out, white
 *
 * Snapseed's own order is kept: Tune Image, then Curves, then Details, then Selective,
 * then White Balance. The tone tools (brightness/contrast/gamma/curves/highlights/shadows)
 * are folded into a single 256-entry LUT applied to L, so they cost one pass, not six.
 */
object Pipeline {

    const val PREVIEW_MAX = 1280
    const val RENDER_MAX = 4096

    fun previewOf(source: Bitmap): Bitmap = BitmapUtils.scaleToMax(source, PREVIEW_MAX)

    fun render(source: Bitmap, p: Params): Bitmap {
        if (p.isNeutral()) return source
        OpenCv.init()
        val rgba = Mat()
        Utils.bitmapToMat(source, rgba)
        val alpha: Mat? = if (source.hasAlpha()) {
            Mat().also { Core.extractChannel(rgba, it, 3) }
        } else null
        val rgb = Mat()
        Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
        rgba.release()
        try {
            if (p.exposure != 0f) applyExposure(rgb, p.exposure)
            applyColorBalance(rgb, p.warmth, p.tint)
            if (!p.whiteBalanceLast) applyWhiteBalance(rgb, p.whiteBalance)
            applySaturation(rgb, p.saturation)
            applyColorCorrection(rgb, p.colorCorrection)
            applyTone(rgb, p)
            applyAmbiance(rgb, p.ambiance)
            applyNoise(rgb, p.noiseReduction)
            applyStructure(rgb, p.structure)
            applySharpen(rgb, p.sharpening)
            if (p.hasFaceAdjustments) applyFace(rgb, p)
            if (p.whiteBalanceLast) applyWhiteBalance(rgb, p.whiteBalance)
            applyVignette(rgb, p.vignette)

            val outMat = if (alpha != null) {
                val rgbaOut = Mat()
                Imgproc.cvtColor(rgb, rgbaOut, Imgproc.COLOR_RGB2RGBA)
                Core.insertChannel(alpha, rgbaOut, 3)
                rgbaOut
            } else rgb
            val out = Bitmap.createBitmap(outMat.cols(), outMat.rows(), Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(outMat, out)
            if (outMat !== rgb) outMat.release()
            return out
        } finally {
            rgb.release()
            alpha?.release()
        }
    }

    // ---------------------------------------------------------------- tone

    fun toneCurve(p: Params): ByteArray {
        val black = p.curveBlack / 100f * 255f
        val white = p.curveWhite / 100f * 255f
        val midIn = p.curveMidIn / 100f * 255f
        val midOut = p.curveMidOut / 100f * 255f
        val slope = 1f + p.contrast / 100f * 0.60f
        val gamma = 1f / (1f + p.gamma / 100f * 0.80f)
        val brightness = p.brightness / 100f * 28f
        val hi = p.highlights / 100f
        val sh = p.shadows / 100f
        val s = p.curves / 100f
        val out = ByteArray(256)
        for (i in 0..255) {
            var v = i.toFloat()
            v = piecewise(v, black, midIn, midOut, white)
            if (s != 0f) v = sCurve(v, s)
            v = (v - 127.5f) * slope + 127.5f
            v += brightness
            if (hi != 0f && v > 165f) v = 165f + (v - 165f) * (1f + hi * 0.75f)
            if (sh != 0f && v < 90f) v = v * (1f + sh * 0.9f)
            if (gamma != 1f) {
                val x = (v / 255f).coerceIn(0f, 1f)
                v = 255f * x.pow(gamma)
            }
            out[i] = v.roundToInt().coerceIn(0, 255).toByte()
        }
        return out
    }

    private fun piecewise(v: Float, black: Float, midIn: Float, midOut: Float, white: Float): Float {
        val b = black.coerceIn(0f, 254f)
        val w = white.coerceIn(b + 1f, 255f)
        val mi = midIn.coerceIn(b + 1f, w - 1f)
        return when {
            v <= b -> 0f
            v >= w -> 255f
            v <= mi -> midOut * (v - b) / (mi - b)
            else -> midOut + (255f - midOut) * (v - mi) / (w - mi)
        }
    }

    private fun sCurve(v: Float, s: Float): Float {
        val x = (v / 255f).coerceIn(0f, 1f)
        val y: Float
        if (s > 0f) {
            val smooth = x * x * (3f - 2f * x)
            y = x * (1f - s) + smooth * s
        } else {
            val a = -s
            val inv = (0.5f - kotlin.math.sin(kotlin.math.asin((1f - 2f * x).coerceIn(-1f, 1f)) / 3f)).coerceIn(0f, 1f)
            y = x * (1f - a) + inv * a
        }
        return y * 255f
    }

    private fun applyTone(rgb: Mat, p: Params) {
        val lut = lutMat(toneCurve(p))
        withL(rgb) { l -> Core.LUT(l, lut, l) }
        lut.release()
    }

    // ---------------------------------------------------------------- colour

    private fun applyExposure(rgb: Mat, value: Float) {
        val gain = 2.0.pow(value / 50.0)
        Core.convertScaleAbs(rgb, rgb, gain, 0.0)
    }

    private fun applyColorBalance(rgb: Mat, warmth: Float, tint: Float) {
        if (warmth == 0f && tint == 0f) return
        val channels = ArrayList<Mat>(3)
        Core.split(rgb, channels)
        Core.convertScaleAbs(channels[0], channels[0], 1.0 + warmth * 0.004, 0.0)
        Core.convertScaleAbs(channels[1], channels[1], 1.0 - tint * 0.003, 0.0)
        Core.convertScaleAbs(channels[2], channels[2], 1.0 - warmth * 0.004, 0.0)
        Core.merge(channels, rgb)
        channels.forEach { it.release() }
    }

    private fun applyWhiteBalance(rgb: Mat, strength: Float) {
        if (strength == 0f) return
        val mean = Core.mean(rgb)
        val avg = (mean.`val`[0] + mean.`val`[1] + mean.`val`[2]) / 3.0
        if (avg <= 1.0) return
        val blend = (strength / 100.0).coerceIn(-1.0, 1.0)
        val channels = ArrayList<Mat>(3)
        Core.split(rgb, channels)
        for (i in 0..2) {
            val raw = (avg / max(mean.`val`[i], 1.0)).coerceIn(0.7, 1.4)
            val gain = 1.0 + (raw - 1.0) * blend
            Core.convertScaleAbs(channels[i], channels[i], gain, 0.0)
        }
        Core.merge(channels, rgb)
        channels.forEach { it.release() }
    }

    private fun applySaturation(rgb: Mat, value: Float) {
        if (value == 0f) return
        val hsv = Mat()
        Imgproc.cvtColor(rgb, hsv, Imgproc.COLOR_RGB2HSV)
        val channels = ArrayList<Mat>(3)
        Core.split(hsv, channels)
        Core.convertScaleAbs(channels[1], channels[1], 1.0 + value / 100.0 * 0.6, 0.0)
        Core.merge(channels, hsv)
        Imgproc.cvtColor(hsv, rgb, Imgproc.COLOR_HSV2RGB)
        hsv.release()
        channels.forEach { it.release() }
    }

    private fun applyColorCorrection(rgb: Mat, value: Float) {
        if (value == 0f) return
        val a = value / 100f * 0.5f
        val values = ByteArray(256) { i ->
            val x = i / 255f
            val out = if (a >= 0f) x * (1f + a * (1f - x)) else x * (1f + a)
            (out * 255f).roundToInt().coerceIn(0, 255).toByte()
        }
        val lut = lutMat(values)
        val hsv = Mat()
        Imgproc.cvtColor(rgb, hsv, Imgproc.COLOR_RGB2HSV)
        val channels = ArrayList<Mat>(3)
        Core.split(hsv, channels)
        Core.LUT(channels[1], lut, channels[1])
        Core.merge(channels, hsv)
        Imgproc.cvtColor(hsv, rgb, Imgproc.COLOR_HSV2RGB)
        lut.release(); hsv.release()
        channels.forEach { it.release() }
    }

    // ---------------------------------------------------------------- detail

    private fun applyAmbiance(rgb: Mat, value: Float) {
        if (value == 0f) return
        if (value > 0f) {
            withL(rgb) { l ->
                val clahe = Imgproc.createCLAHE(1.0 + value / 100.0 * 2.5, Size(8.0, 8.0))
                clahe.apply(l, l)
            }
            applySaturation(rgb, value * 0.15f)
        } else {
            withL(rgb) { l ->
                val blur = Mat()
                Imgproc.GaussianBlur(l, blur, Size(0.0, 0.0), 12.0)
                val a = (-value / 100.0).coerceIn(0.0, 1.0)
                Core.addWeighted(l, 1.0 - a, blur, a, 0.0, l)
                blur.release()
            }
        }
    }

    private fun applyNoise(rgb: Mat, value: Float) {
        if (value <= 0f) return
        // bilateralFilter refuses to work in place, so it goes through a temp buffer.
        val filtered = Mat()
        Imgproc.bilateralFilter(rgb, filtered, 5, 20.0 + value * 1.5, 5.0)
        filtered.copyTo(rgb)
        filtered.release()
    }

    private fun applyStructure(rgb: Mat, value: Float) {
        if (value == 0f) return
        val sigma = max(2.0, min(rgb.cols(), rgb.rows()) / 120.0)
        withL(rgb) { l -> unsharp(l, sigma, value / 100.0) }
    }

    private fun applySharpen(rgb: Mat, value: Float) {
        if (value == 0f) return
        withL(rgb) { l -> unsharp(l, 1.2, value / 100.0 * 1.5) }
    }

    private fun applyFace(rgb: Mat, p: Params) {
        val mask = Mat.zeros(rgb.rows(), rgb.cols(), CvType.CV_8UC1)
        val center = Point((p.faceCx * rgb.cols()).toDouble(), (p.faceCy * rgb.rows()).toDouble())
        val axes = Size(
            (p.faceRx * rgb.cols()).toDouble().coerceAtLeast(8.0),
            (p.faceRy * rgb.rows()).toDouble().coerceAtLeast(8.0),
        )
        Imgproc.ellipse(mask, center, axes, 0.0, 0.0, 360.0, Scalar(255.0), -1)
        val kernel = (max(rgb.cols(), rgb.rows()) * (0.04 + p.faceFeather * 0.20)).toInt().coerceAtLeast(3)
        val k = if (kernel % 2 == 0) kernel + 1 else kernel
        Imgproc.GaussianBlur(mask, mask, Size(k.toDouble(), k.toDouble()), 0.0)

        val lab = Mat()
        Imgproc.cvtColor(rgb, lab, Imgproc.COLOR_RGB2Lab)
        val channels = ArrayList<Mat>(3)
        Core.split(lab, channels)
        try {
            val l = channels[0]
            val adjusted = l.clone()
            val lut = lutMat(toneCurve(Params(brightness = p.faceBrightness, contrast = p.faceContrast)))
            Core.LUT(adjusted, lut, adjusted)
            lut.release()
            if (p.faceNoise > 0f) {
                // luminance denoise inside the face only, so the background keeps its texture
                val smoothed = Mat()
                Imgproc.bilateralFilter(adjusted, smoothed, 5, 20.0 + p.faceNoise * 0.8, 5.0)
                smoothed.copyTo(adjusted)
                smoothed.release()
            }
            unsharp(adjusted, 1.2, p.faceSharpen / 100.0 * 1.5)
            val sigma = max(2.0, min(rgb.cols(), rgb.rows()) / 120.0)
            unsharp(adjusted, sigma, p.faceStructure / 100.0)
            blendGray(l, adjusted, mask)
            adjusted.release()

            if (p.faceWarmth != 0f) {
                // skin colour: a small shift on the a/b axes, applied only inside the mask
                val warmA = channels[1].clone()
                val warmB = channels[2].clone()
                Core.add(warmA, Scalar((p.faceWarmth * 0.12).toDouble()), warmA)
                Core.add(warmB, Scalar((p.faceWarmth * 0.10).toDouble()), warmB)
                blendGray(channels[1], warmA, mask)
                blendGray(channels[2], warmB, mask)
                warmA.release()
                warmB.release()
            }

            Core.merge(channels, lab)
            Imgproc.cvtColor(lab, rgb, Imgproc.COLOR_Lab2RGB)
        } finally {
            lab.release()
            channels.forEach { it.release() }
            mask.release()
        }
    }

    private fun applyVignette(rgb: Mat, value: Float) {
        if (value == 0f) return
        val mask = Mat.zeros(rgb.rows(), rgb.cols(), CvType.CV_8UC1)
        val radius = (min(rgb.cols(), rgb.rows()) * 0.55).toInt()
        Imgproc.circle(mask, Point(rgb.cols() / 2.0, rgb.rows() / 2.0), radius, Scalar(255.0), -1)
        Imgproc.GaussianBlur(mask, mask, Size(0.0, 0.0), min(rgb.cols(), rgb.rows()) * 0.22)
        Core.bitwise_not(mask, mask)
        val adjusted = Mat()
        if (value > 0f) {
            Core.convertScaleAbs(rgb, adjusted, 1.0 - 0.6 * (value / 100.0), 0.0)
        } else {
            Core.convertScaleAbs(rgb, adjusted, 1.0 + 0.4 * (-value / 100.0), 0.0)
        }
        blendColor(rgb, adjusted, mask)
        adjusted.release()
        mask.release()
    }

    // ---------------------------------------------------------------- helpers

    private inline fun withL(rgb: Mat, block: (Mat) -> Unit) {
        val lab = Mat()
        Imgproc.cvtColor(rgb, lab, Imgproc.COLOR_RGB2Lab)
        val channels = ArrayList<Mat>(3)
        Core.split(lab, channels)
        try {
            block(channels[0])
            Core.merge(channels, lab)
            Imgproc.cvtColor(lab, rgb, Imgproc.COLOR_Lab2RGB)
        } finally {
            lab.release()
            channels.forEach { it.release() }
        }
    }

    private fun unsharp(channel: Mat, sigma: Double, amount: Double) {
        if (amount == 0.0) return
        val blur = Mat()
        Imgproc.GaussianBlur(channel, blur, Size(0.0, 0.0), sigma)
        Core.addWeighted(channel, 1.0 + amount, blur, -amount, 0.0, channel)
        blur.release()
    }

    private fun lutMat(values: ByteArray): Mat {
        val mat = Mat(1, 256, CvType.CV_8UC1)
        mat.put(0, 0, values)
        return mat
    }

    private fun blendGray(base: Mat, top: Mat, mask: Mat) {
        val m = Mat(); mask.convertTo(m, CvType.CV_32F, 1.0 / 255.0)
        val ones = Mat.ones(m.size(), m.type())
        val inv = Mat(); Core.subtract(ones, m, inv)
        val b = Mat(); base.convertTo(b, CvType.CV_32F)
        val t = Mat(); top.convertTo(t, CvType.CV_32F)
        Core.multiply(b, inv, b)
        Core.multiply(t, m, t)
        Core.add(b, t, b)
        b.convertTo(base, base.type())
        listOf(ones, m, inv, b, t).forEach { it.release() }
    }

    private fun blendColor(base: Mat, top: Mat, mask: Mat) {
        val mask3 = Mat()
        Imgproc.cvtColor(mask, mask3, Imgproc.COLOR_GRAY2RGB)
        val m = Mat(); mask3.convertTo(m, CvType.CV_32F, 1.0 / 255.0)
        val ones = Mat.ones(m.size(), m.type())
        val inv = Mat(); Core.subtract(ones, m, inv)
        val b = Mat(); base.convertTo(b, CvType.CV_32F)
        val t = Mat(); top.convertTo(t, CvType.CV_32F)
        Core.multiply(b, inv, b)
        Core.multiply(t, m, t)
        Core.add(b, t, b)
        b.convertTo(base, base.type())
        listOf(ones, mask3, m, inv, b, t).forEach { it.release() }
    }
}
