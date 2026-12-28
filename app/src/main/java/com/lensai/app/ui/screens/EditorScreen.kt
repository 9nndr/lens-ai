package com.lensai.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import com.lensai.app.AppState
import com.lensai.app.AppViewModel
import com.lensai.app.R
import com.lensai.app.presets.Presets
import com.lensai.app.presets.Tool
import com.lensai.app.presets.toolGroups
import com.lensai.app.ui.components.BeforeAfter
import com.lensai.app.ui.components.BusyOverlay
import com.lensai.app.ui.components.SurfaceCard
import com.lensai.app.ui.components.ToolChip
import com.lensai.app.ui.components.ValueSlider

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(vm: AppViewModel, state: AppState) {
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back), tint = MaterialTheme.colorScheme.onBackground)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.editor_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (state.imageWidth > 0) {
                    Text(
                        text = stringResource(R.string.image_size, state.imageWidth, state.imageHeight),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = { vm.undo() }, enabled = state.canUndo) {
                Icon(Icons.Rounded.Undo, contentDescription = stringResource(R.string.undo), tint = if (state.canUndo) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            }
            IconButton(onClick = { vm.redo() }, enabled = state.canRedo) {
                Icon(Icons.Rounded.Redo, contentDescription = stringResource(R.string.redo), tint = if (state.canRedo) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            }
            IconButton(onClick = { vm.toggleCompare() }) {
                Icon(
                    Icons.Rounded.Visibility,
                    contentDescription = stringResource(R.string.compare),
                    tint = if (state.showOriginal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                )
            }
            IconButton(onClick = { vm.shareCurrent() }) {
                Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.share), tint = MaterialTheme.colorScheme.onBackground)
            }
            IconButton(onClick = { vm.save() }) {
                Icon(Icons.Rounded.Check, contentDescription = stringResource(R.string.save), tint = MaterialTheme.colorScheme.primary)
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val preview = state.preview
            val original = state.originalPreview
            if (preview == null || original == null) {
                Text(stringResource(R.string.no_photo), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (state.showOriginal) {
                BeforeAfter(
                    original = original,
                    edited = preview,
                    split = state.split,
                    onSplitChange = { vm.setSplit(it) },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Image(
                    bitmap = preview.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
            if (state.busy) {
                BusyOverlay(
                    text = state.progressRes?.let { stringResource(it) } ?: stringResource(R.string.processing)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            when {
                state.aiPanel -> AiPanel(vm, state)
                state.combinedPanel -> CombinedPanel(vm, state)
                else -> {
                    // Mode chips wrap instead of scrolling, so none of them is ever cut off.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ToolChip(
                            label = stringResource(R.string.section_presets),
                            selected = state.presetPanel,
                            onClick = { vm.togglePresetPanel() },
                        )
                        ToolChip(
                            label = stringResource(R.string.ai_enhance),
                            selected = false,
                            onClick = { vm.openAiPanel() },
                        )
                        ToolChip(
                            label = stringResource(R.string.combined_mode),
                            selected = false,
                            onClick = { vm.openCombinedPanel() },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    // The 17 tools, grouped by what they do. Chips wrap onto as many lines as
                    // they need, so a label is never cut at an edge; the panel scrolls down.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 176.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        toolGroups.forEach { group ->
                            GroupLabel(stringResource(group.label))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                group.tools.forEach { tool ->
                                    ToolChip(
                                        label = stringResource(tool.label),
                                        selected = state.activeTool == tool,
                                        onClick = { vm.selectTool(if (state.activeTool == tool) null else tool) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    if (state.presetPanel) {
                        PresetPanel(vm, state)
                    } else {
                        val tool = state.activeTool
                        if (tool != null) {
                            ValueSlider(
                                label = stringResource(tool.label),
                                value = state.params.valueOf(tool),
                                min = tool.min,
                                max = tool.max,
                                onChange = { vm.setValue(it) },
                                onCommit = { vm.commitPending() },
                                onReset = { vm.resetTool() },
                            )
                            if (tool == Tool.CURVES) {
                                ValueSlider(
                                    label = stringResource(R.string.curve_black),
                                    value = state.params.curveBlack,
                                    min = 0f, max = 40f,
                                    onChange = { vm.setCurvePoint("black", it) },
                                    onCommit = { vm.commitPending() },
                                    onReset = { vm.setCurvePoint("black", 0f) },
                                )
                                ValueSlider(
                                    label = stringResource(R.string.curve_white),
                                    value = state.params.curveWhite,
                                    min = 60f, max = 100f,
                                    onChange = { vm.setCurvePoint("white", it) },
                                    onCommit = { vm.commitPending() },
                                    onReset = { vm.setCurvePoint("white", 100f) },
                                )
                                ValueSlider(
                                    label = stringResource(R.string.curve_mid_in),
                                    value = state.params.curveMidIn,
                                    min = 20f, max = 80f,
                                    onChange = { vm.setCurvePoint("midIn", it) },
                                    onCommit = { vm.commitPending() },
                                    onReset = { vm.setCurvePoint("midIn", 50f) },
                                )
                                ValueSlider(
                                    label = stringResource(R.string.curve_mid_out),
                                    value = state.params.curveMidOut,
                                    min = 20f, max = 80f,
                                    onChange = { vm.setCurvePoint("midOut", it) },
                                    onCommit = { vm.commitPending() },
                                    onReset = { vm.setCurvePoint("midOut", 50f) },
                                )
                            }
                            if (state.params.faceSelective) {
                                FacePanel(vm, state)
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.editor_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
    )
}

@Composable
private fun PresetPanel(vm: AppViewModel, state: AppState) {
    val customName = stringResource(R.string.custom_preset_default, state.history.size + 1)
    Column(Modifier.fillMaxWidth()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Presets.all) { preset ->
                SurfaceCard(
                    modifier = Modifier.width(126.dp),
                    onClick = { vm.applyPreset(preset) },
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(preset.nameRes),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                        )
                        if (preset.id == "snapseed_natural") {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.preset_locked),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { vm.saveCustomPreset(customName) }) {
                Text(stringResource(R.string.save_custom_preset))
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.resetAll() }) {
                Text(stringResource(R.string.reset_all))
            }
        }
    }
}

@Composable
private fun FacePanel(vm: AppViewModel, state: AppState) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Face, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.selective_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.detectFace() }) { Text(stringResource(R.string.detect_face)) }
        }
        ValueSlider(
            label = stringResource(R.string.face_size),
            value = state.params.faceRx * 100f,
            min = 3f, max = 60f,
            onChange = { vm.setFaceArea(state.params.faceCx, state.params.faceCy, it / 100f, it / 100f * 1.2f) },
            onCommit = { vm.commitPending() },
            onReset = { vm.setFaceArea(0.5f, 0.42f, 0.2f, 0.26f) },
        )
        ValueSlider(
            label = stringResource(R.string.face_noise),
            value = state.params.faceNoise,
            min = 0f, max = 100f,
            onChange = { vm.setFaceNoise(it) },
            onCommit = { vm.commitPending() },
            onReset = { vm.setFaceNoise(0f) },
        )
        ValueSlider(
            label = stringResource(R.string.face_warmth),
            value = state.params.faceWarmth,
            min = -100f, max = 100f,
            onChange = { vm.setFaceWarmth(it) },
            onCommit = { vm.commitPending() },
            onReset = { vm.setFaceWarmth(0f) },
        )
        ValueSlider(
            label = stringResource(R.string.face_feather),
            value = state.params.faceFeather * 100f,
            min = 0f, max = 100f,
            onChange = { vm.setFaceFeather(it / 100f) },
            onCommit = { vm.commitPending() },
            onReset = { vm.setFaceFeather(0.45f) },
        )
    }
}

@Composable
private fun AiPanel(vm: AppViewModel, state: AppState) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.ai_enhance), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.closeAiPanel() }) { Text(stringResource(R.string.cancel)) }
        }
        OutlinedTextField(
            value = state.aiInstruction,
            onValueChange = { vm.setAiInstruction(it) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.instruction_hint)) },
            maxLines = 4,
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.ai_identity_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.aiError != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = state.aiError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { vm.runAi() }, enabled = !state.aiBusy) {
                if (state.aiBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(R.string.run_ai))
            }
            Spacer(Modifier.width(8.dp))
            if (state.aiError != null) {
                TextButton(onClick = { vm.runAi() }, enabled = !state.aiBusy) {
                    Text(stringResource(R.string.retry))
                }
            }
        }
    }
}

@Composable
private fun CombinedPanel(vm: AppViewModel, state: AppState) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.combined_mode), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.closeCombinedPanel() }) { Text(stringResource(R.string.cancel)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.step_local), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.weight(1f))
            Switch(checked = state.combinedLocal, onCheckedChange = { vm.setCombinedLocal(it) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.step_ai), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.weight(1f))
            Switch(checked = state.combinedAi, onCheckedChange = { vm.setCombinedAi(it) })
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolChip(
                label = stringResource(R.string.order_local_then_ai),
                selected = state.combinedOrderLocalFirst,
                onClick = { vm.setCombinedOrder(true) },
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolChip(
                label = stringResource(R.string.order_ai_then_local),
                selected = !state.combinedOrderLocalFirst,
                onClick = { vm.setCombinedOrder(false) },
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = state.aiInstruction,
            onValueChange = { vm.setAiInstruction(it) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.instruction_hint)) },
            maxLines = 3,
            shape = RoundedCornerShape(14.dp),
        )
        if (state.aiError != null) {
            Spacer(Modifier.height(6.dp))
            Text(state.aiError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = { vm.runCombined() }, enabled = !state.aiBusy) {
                Text(stringResource(R.string.run_combined))
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.ai_identity_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 2,
            )
        }
    }
}
