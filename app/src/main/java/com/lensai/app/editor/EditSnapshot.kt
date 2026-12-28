package com.lensai.app.editor

import android.graphics.Bitmap
import com.lensai.app.presets.Params

/**
 * One undo step. The local pipeline is deterministic, so a step is the parameters plus the
 * bitmap they apply to (the original photo, or an AI result) rather than a copy of every
 * intermediate bitmap.
 */
internal data class EditSnapshot(
    val params: Params,
    val sourcePath: String?,
    val sourcePreview: Bitmap?,
    val presetId: String?,
    val presetName: String?,
    val editType: String,
)
