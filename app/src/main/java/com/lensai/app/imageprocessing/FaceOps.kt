package com.lensai.app.imageprocessing

import android.graphics.Bitmap
import android.graphics.RectF
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

object FaceOps {

    private val detector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
                .setMinFaceSize(0.06f)
                .build()
        )
    }

    /** Largest face in the bitmap, normalised to 0..1, or null when there is none. */
    suspend fun detectNormalized(bitmap: Bitmap): RectF? = suspendCancellableCoroutine { cont ->
        detector.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { faces ->
                val best = faces.maxByOrNull { it.boundingBox.width().toLong() * it.boundingBox.height() }
                if (best == null) {
                    if (cont.isActive) cont.resume(null)
                } else {
                    val box = best.boundingBox
                    val w = bitmap.width.toFloat()
                    val h = bitmap.height.toFloat()
                    val left = (box.left / w).coerceIn(0f, 1f)
                    val top = (box.top / h).coerceIn(0f, 1f)
                    val right = (box.right / w).coerceIn(0f, 1f)
                    val bottom = (box.bottom / h).coerceIn(0f, 1f)
                    if (cont.isActive) cont.resume(RectF(left, top, right, bottom))
                }
            }
            .addOnFailureListener { if (cont.isActive) cont.resume(null) }
    }
}
