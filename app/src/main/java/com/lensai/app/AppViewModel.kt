package com.lensai.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lensai.app.ai.AiClient
import com.lensai.app.ai.AiResult
import com.lensai.app.database.EditRecord
import com.lensai.app.imageprocessing.BitmapUtils
import com.lensai.app.imageprocessing.FaceOps
import com.lensai.app.imageprocessing.Pipeline
import com.lensai.app.presets.Params
import com.lensai.app.presets.ParamsCodec
import com.lensai.app.presets.Preset
import com.lensai.app.presets.Presets
import com.lensai.app.presets.Tool
import com.lensai.app.settings.Prefs
import com.lensai.app.settings.Secrets
import com.lensai.app.storage.ImageStore
import com.lensai.app.editor.EditSnapshot
import com.lensai.app.ui.navigation.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class AppState(
    val screen: Screen = Screen.Home,
    val history: List<EditRecord> = emptyList(),
    val originalPath: String? = null,
    val sourcePath: String? = null,
    val originalPreview: Bitmap? = null,
    val sourcePreview: Bitmap? = null,
    val preview: Bitmap? = null,
    val params: Params = Params(),
    val activeTool: Tool? = null,
    val presetPanel: Boolean = false,
    val presetId: String? = null,
    val presetName: String? = null,
    val editType: String = "local",
    val busy: Boolean = false,
    val progressRes: Int? = null,
    val message: String? = null,
    val messageIsError: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val showOriginal: Boolean = false,
    val split: Float = 0.5f,
    val aiPanel: Boolean = false,
    val aiInstruction: String = "",
    val aiBusy: Boolean = false,
    val aiError: String? = null,
    val combinedPanel: Boolean = false,
    val combinedOrderLocalFirst: Boolean = true,
    val combinedLocal: Boolean = true,
    val combinedAi: Boolean = true,
    val lastSavedUri: String? = null,
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    private val undoStack = ArrayDeque<EditSnapshot>()
    private val redoStack = ArrayDeque<EditSnapshot>()
    private var pendingEditSnapshot: EditSnapshot? = null
    private val renderChannel = Channel<Unit>(Channel.CONFLATED)
    private val aiClient = AiClient(app)
    private val dao = (app as LensApp).database.editDao()

    init {
        viewModelScope.launch {
            dao.observeAll().collect { list -> _state.update { it.copy(history = list) } }
        }
        viewModelScope.launch(Dispatchers.Default) {
            for (tick in renderChannel) renderPreview()
        }
    }

    // ------------------------------------------------------------------ navigation

    fun go(screen: Screen) = _state.update { it.copy(screen = screen) }

    private var openAiAfterLoad = false

    fun startAiFlow() { openAiAfterLoad = true }

    /** Home shortcuts: open the editor on the current photo, or ask for one first. */
    fun openToolFromHome(tool: Tool) {
        if (_state.value.sourcePreview == null) {
            _state.update {
                it.copy(
                    message = getApplication<Application>().getString(R.string.no_photo),
                    messageIsError = true,
                )
            }
            return
        }
        selectTool(tool)
        go(Screen.Editor)
    }

    fun applyPresetFromHome(preset: Preset) {
        if (_state.value.sourcePreview == null) {
            _state.update {
                it.copy(
                    message = getApplication<Application>().getString(R.string.no_photo),
                    messageIsError = true,
                )
            }
            return
        }
        applyPreset(preset)
        go(Screen.Editor)
    }

    fun back(): Boolean {
        val s = _state.value
        return when {
            s.aiPanel -> { _state.update { it.copy(aiPanel = false) }; true }
            s.presetPanel -> { _state.update { it.copy(presetPanel = false) }; true }
            s.combinedPanel -> { _state.update { it.copy(combinedPanel = false) }; true }
            s.screen == Screen.Editor -> { _state.update { it.copy(screen = Screen.Home) }; true }
            s.screen == Screen.About || s.screen == Screen.Privacy -> {
                _state.update { it.copy(screen = Screen.Settings) }; true
            }
            s.screen != Screen.Home -> { _state.update { it.copy(screen = Screen.Home) }; true }
            else -> false
        }
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    // ------------------------------------------------------------------ opening images

    private data class Loaded(
        val file: File? = null,
        val bitmap: Bitmap? = null,
        val error: String? = null,
        val sourceWidth: Int = 0,
        val sourceHeight: Int = 0,
    )

    fun openImage(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, progressRes = R.string.loading) }
            val context = getApplication<Application>()
            val loaded = withContext(Dispatchers.IO) { loadFromUri(context, uri) }
            if (loaded.bitmap == null || loaded.file == null) {
                val reason = loaded.error ?: "unknown"
                android.util.Log.e("LensAI", "opening the picked photo failed: $reason")
                _state.update {
                    it.copy(
                        busy = false, progressRes = null,
                        message = context.getString(R.string.image_load_failed_detail, reason),
                        messageIsError = true,
                    )
                }
                return@launch
            }
            onImageLoaded(loaded.file, loaded.bitmap, loaded.sourceWidth, loaded.sourceHeight)
        }
    }

    /**
     * One provider read, then every decode works on the app's own copy. A picker uri is only
     * guaranteed to be readable once, and some providers refuse a second open.
     */
    private fun loadFromUri(context: android.content.Context, uri: Uri): Loaded {
        val imported = ImageStore.importImageResult(context, uri)
        val file = imported.file
            ?: return Loaded(error = "import failed: ${imported.error ?: "unknown"}")
        val decoded = BitmapUtils.decodeFile(file, Pipeline.PREVIEW_MAX)
        if (decoded.bitmap == null) {
            return Loaded(file = file, error = "decode failed: ${decoded.error ?: "unknown"}")
        }
        return Loaded(
            file = file,
            bitmap = decoded.bitmap,
            sourceWidth = decoded.sourceWidth,
            sourceHeight = decoded.sourceHeight,
        )
    }

    /**
     * Debug-only entry point used by the emulator run: copies a photo bundled in the debug
     * assets to a file, wraps it in a content uri and opens it through [openImage], so the
     * harness exercises exactly the same import and decode path a gallery pick takes.
     */
    fun openSampleFromAssets(name: String = "sample.jpg") {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, progressRes = R.string.loading) }
            val context = getApplication<Application>()
            val uri = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(context.cacheDir, "sample_$name")
                    context.assets.open(name).use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    }
                    ImageStore.fileUri(context, file)
                }.getOrNull()
            }
            if (uri == null) {
                _state.update {
                    it.copy(
                        busy = false, progressRes = null,
                        message = context.getString(R.string.image_load_failed_detail, "the sample asset is missing"),
                        messageIsError = true,
                    )
                }
                return@launch
            }
            openImage(uri)
        }
    }

    private fun onImageLoaded(file: File, bitmap: Bitmap, sourceWidth: Int = 0, sourceHeight: Int = 0) {
        undoStack.clear(); redoStack.clear(); pendingEditSnapshot = null
        _state.update {
            it.copy(
                screen = Screen.Editor,
                originalPath = file.absolutePath,
                sourcePath = file.absolutePath,
                originalPreview = bitmap,
                sourcePreview = bitmap,
                preview = bitmap,
                params = Params(),
                presetId = null,
                presetName = null,
                editType = "local",
                activeTool = null,
                busy = false, progressRes = null,
                canUndo = false, canRedo = false,
                showOriginal = false,
                imageWidth = if (sourceWidth > 0) sourceWidth else bitmap.width,
                imageHeight = if (sourceHeight > 0) sourceHeight else bitmap.height,
                lastSavedUri = null,
                aiPanel = openAiAfterLoad,
            )
        }
        openAiAfterLoad = false
    }

    fun openRecord(record: EditRecord) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, progressRes = R.string.loading) }
            val context = getApplication<Application>()
            val bitmap = withContext(Dispatchers.IO) {
                BitmapUtils.decode(File(record.originalPath), Pipeline.PREVIEW_MAX)
            }
            if (bitmap == null) {
                _state.update {
                    it.copy(
                        busy = false, progressRes = null,
                        message = context.getString(R.string.image_load_failed), messageIsError = true,
                    )
                }
                return@launch
            }
            undoStack.clear(); redoStack.clear()
            _state.update {
                it.copy(
                    screen = Screen.Editor,
                    originalPath = record.originalPath,
                    sourcePath = record.originalPath,
                    originalPreview = bitmap,
                    sourcePreview = bitmap,
                    preview = bitmap,
                    params = ParamsCodec.decode(record.params) ?: Params(),
                    presetId = null,
                    presetName = record.presetName.takeIf { name -> name.isNotBlank() },
                    editType = record.editType,
                    busy = false, progressRes = null,
                    canUndo = false, canRedo = false,
                    imageWidth = bitmap.width, imageHeight = bitmap.height,
                )
            }
            renderChannel.trySend(Unit)
        }
    }

    /**
     * Opens the original photo again and re-applies the recipe stored with that edit,
     * which is the same state the history entry was saved from.
     */
    fun reapplyPreset(record: EditRecord) {
        openRecord(record)
    }

    fun deleteRecord(record: EditRecord) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.delete(record.id)
            runCatching { File(record.editedPath).delete() }
        }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            dao.clear()
        }
    }

    // ------------------------------------------------------------------ editing

    fun selectTool(tool: Tool?) {
        commitPending()
        _state.update { it.copy(activeTool = tool, presetPanel = false) }
    }

    fun togglePresetPanel() {
        commitPending()
        _state.update { it.copy(presetPanel = !it.presetPanel, activeTool = null) }
    }

    fun setFaceNoise(value: Float) {
        val s = _state.value
        if (pendingEditSnapshot == null) pendingEditSnapshot = snapshotOf(s)
        _state.update { it.copy(params = it.params.copy(faceNoise = value.coerceIn(0f, 100f))) }
        renderChannel.trySend(Unit)
    }

    fun setFaceWarmth(value: Float) {
        val s = _state.value
        if (pendingEditSnapshot == null) pendingEditSnapshot = snapshotOf(s)
        _state.update { it.copy(params = it.params.copy(faceWarmth = value.coerceIn(-100f, 100f))) }
        renderChannel.trySend(Unit)
    }

    fun setFaceFeather(value: Float) {
        val s = _state.value
        if (pendingEditSnapshot == null) pendingEditSnapshot = snapshotOf(s)
        _state.update { it.copy(params = it.params.copy(faceFeather = value.coerceIn(0f, 1f))) }
        renderChannel.trySend(Unit)
    }

    fun showMessage(text: String, isError: Boolean = false) =
        _state.update { it.copy(message = text, messageIsError = isError) }

    fun setValue(value: Float) {
        val s = _state.value
        val tool = s.activeTool ?: return
        if (pendingEditSnapshot == null) pendingEditSnapshot = snapshotOf(s)
        _state.update { it.copy(params = it.params.with(tool, value)) }
        renderChannel.trySend(Unit)
    }

    fun commitPending() {
        val snapshot = pendingEditSnapshot ?: return
        pendingEditSnapshot = null
        pushUndo(snapshot)
    }

    fun resetTool() {
        val s = _state.value
        val tool = s.activeTool ?: return
        pushUndo(snapshotOf(s))
        _state.update { it.copy(params = it.params.resetTool(tool)) }
        renderChannel.trySend(Unit)
    }

    fun resetAll() {
        val s = _state.value
        pushUndo(snapshotOf(s))
        _state.update { it.copy(params = Params(), presetId = null, presetName = null) }
        renderChannel.trySend(Unit)
    }

    fun setCurvePoint(which: String, value: Float) {
        val s = _state.value
        if (pendingEditSnapshot == null) pendingEditSnapshot = snapshotOf(s)
        val params = when (which) {
            "black" -> s.params.copy(curveBlack = value)
            "white" -> s.params.copy(curveWhite = value)
            "midIn" -> s.params.copy(curveMidIn = value)
            else -> s.params.copy(curveMidOut = value)
        }
        _state.update { it.copy(params = params) }
        renderChannel.trySend(Unit)
    }

    fun applyPreset(preset: Preset) {
        val s = _state.value
        pushUndo(snapshotOf(s))
        _state.update {
            it.copy(
                params = preset.params,
                presetId = preset.id,
                presetName = null,
                activeTool = null,
            )
        }
        renderChannel.trySend(Unit)
        if (preset.params.faceSelective) detectFace(quiet = true)
    }

    fun applyCustomPreset(name: String, params: Params) {
        val s = _state.value
        pushUndo(snapshotOf(s))
        _state.update {
            it.copy(params = params, presetId = null, presetName = name, activeTool = null)
        }
        renderChannel.trySend(Unit)
    }

    fun saveCustomPreset(name: String) {
        val s = _state.value
        Prefs.addCustomPreset(getApplication(), name, s.params)
        _state.update { it.copy(presetName = name, presetId = null) }
    }

    fun detectFace(quiet: Boolean = false) {
        viewModelScope.launch {
            val s = _state.value
            val source = s.sourcePreview ?: return@launch
            if (!quiet) _state.update { it.copy(busy = true, progressRes = R.string.loading) }
            val box = FaceOps.detectNormalized(source)
            if (box == null) {
                _state.update {
                    it.copy(
                        busy = false, progressRes = null,
                        message = if (quiet) it.message
                        else getApplication<Application>().getString(R.string.face_not_found),
                        messageIsError = !quiet,
                    )
                }
                return@launch
            }
            val current = _state.value
            _state.update {
                current.copy(
                    busy = false, progressRes = null,
                    params = current.params.copy(
                        faceSelective = true,
                        faceCx = box.centerX(),
                        faceCy = box.centerY(),
                        faceRx = (box.width() / 2f * 1.15f).coerceAtLeast(0.05f),
                        faceRy = (box.height() / 2f * 1.15f).coerceAtLeast(0.05f),
                    ),
                )
            }
            renderChannel.trySend(Unit)
        }
    }

    fun setFaceArea(cx: Float, cy: Float, rx: Float, ry: Float) {
        val s = _state.value
        if (pendingEditSnapshot == null) pendingEditSnapshot = snapshotOf(s)
        _state.update {
            it.copy(
                params = it.params.copy(
                    faceSelective = true,
                    faceCx = cx.coerceIn(0f, 1f),
                    faceCy = cy.coerceIn(0f, 1f),
                    faceRx = rx.coerceIn(0.03f, 0.8f),
                    faceRy = ry.coerceIn(0.03f, 0.8f),
                )
            )
        }
        renderChannel.trySend(Unit)
    }

    fun undo() {
        commitPending()
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(snapshotOf(_state.value))
        restore(previous)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(snapshotOf(_state.value))
        restore(next)
    }

    fun toggleCompare() = _state.update { it.copy(showOriginal = !it.showOriginal) }

    fun setSplit(value: Float) = _state.update { it.copy(split = value.coerceIn(0f, 1f)) }

    // ------------------------------------------------------------------ AI

    fun openAiPanel() = _state.update { it.copy(aiPanel = true, aiError = null) }
    fun closeAiPanel() = _state.update { it.copy(aiPanel = false) }
    fun setAiInstruction(text: String) = _state.update { it.copy(aiInstruction = text) }

    fun runAi() {
        val s = _state.value
        val source = s.sourcePreview ?: return
        if (s.aiBusy) return
        viewModelScope.launch {
            _state.update { it.copy(aiBusy = true, aiError = null, progressRes = R.string.ai_step_progress) }
            val base = if (s.params.isNeutral()) source
            else withContext(Dispatchers.Default) { Pipeline.render(source, s.params) }
            when (val result = aiClient.edit(base, s.aiInstruction)) {
                is AiResult.Ok -> applyAiBitmap(result.bitmap, s)
                is AiResult.NoKey -> _state.update {
                    it.copy(
                        aiBusy = false, progressRes = null,
                        aiError = getApplication<Application>().getString(R.string.ai_no_key),
                    )
                }
                is AiResult.Failed -> _state.update {
                    it.copy(aiBusy = false, progressRes = null, aiError = result.message)
                }
            }
        }
    }

    private suspend fun applyAiBitmap(bitmap: Bitmap, before: AppState) {
        val context = getApplication<Application>()
        val file = withContext(Dispatchers.IO) {
            val target = File(ImageStore.editedDir(context), "ai_${System.currentTimeMillis()}.jpg")
            ImageStore.saveBitmap(target, bitmap, 96, false)
            target
        }
        val preview = BitmapUtils.scaleToMax(bitmap, Pipeline.PREVIEW_MAX)
        pushUndo(snapshotOf(before))
        _state.update {
            it.copy(
                sourcePath = file.absolutePath,
                sourcePreview = preview,
                preview = preview,
                params = Params(),
                presetId = null,
                presetName = null,
                editType = if (it.editType == "local") "ai" else "combined",
                aiBusy = false,
                progressRes = null,
                aiPanel = false,
                aiError = null,
                imageWidth = preview.width,
                imageHeight = preview.height,
            )
        }
    }

    fun openCombinedPanel() = _state.update { it.copy(combinedPanel = true) }
    fun closeCombinedPanel() = _state.update { it.copy(combinedPanel = false) }
    fun setCombinedOrder(localFirst: Boolean) = _state.update { it.copy(combinedOrderLocalFirst = localFirst) }
    fun setCombinedLocal(enabled: Boolean) = _state.update { it.copy(combinedLocal = enabled) }
    fun setCombinedAi(enabled: Boolean) = _state.update { it.copy(combinedAi = enabled) }

    fun runCombined() {
        val s = _state.value
        val source = s.sourcePreview ?: return
        if (s.aiBusy) return
        if (!s.combinedLocal && !s.combinedAi) return
        viewModelScope.launch {
            _state.update { it.copy(aiBusy = true, aiError = null, progressRes = R.string.local_step_progress) }
            val natural = Presets.byId("snapseed_natural")!!
            if (s.combinedOrderLocalFirst) {
                var working = if (s.combinedLocal) withContext(Dispatchers.Default) { Pipeline.render(source, natural.params) } else source
                if (s.combinedAi) {
                    _state.update { it.copy(progressRes = R.string.ai_step_progress) }
                    when (val result = aiClient.edit(working, s.aiInstruction)) {
                        is AiResult.Ok -> { applyAiBitmap(result.bitmap, s); return@launch }
                        is AiResult.NoKey -> {
                            _state.update { it.copy(aiBusy = false, progressRes = null, aiError = getApplication<Application>().getString(R.string.ai_no_key)) }
                            return@launch
                        }
                        is AiResult.Failed -> {
                            _state.update { it.copy(aiBusy = false, progressRes = null, aiError = result.message) }
                            return@launch
                        }
                    }
                } else {
                    pushUndo(snapshotOf(s))
                    val preview = BitmapUtils.scaleToMax(working, Pipeline.PREVIEW_MAX)
                    _state.update { it.copy(aiBusy = false, progressRes = null, combinedPanel = false, params = Params(), preview = preview, sourcePreview = preview, editType = "local") }
                }
            } else {
                if (s.combinedAi) {
                    _state.update { it.copy(progressRes = R.string.ai_step_progress) }
                    when (val result = aiClient.edit(source, s.aiInstruction)) {
                        is AiResult.Ok -> {
                            val bitmap = result.bitmap
                            val file = withContext(Dispatchers.IO) {
                                val target = File(ImageStore.editedDir(getApplication()), "ai_${System.currentTimeMillis()}.jpg")
                                ImageStore.saveBitmap(target, bitmap, 96, false)
                                target
                            }
                            val preview = BitmapUtils.scaleToMax(bitmap, Pipeline.PREVIEW_MAX)
                            pushUndo(snapshotOf(s))
                            val afterAi = _state.value
                            val params = if (s.combinedLocal) natural.params else Params()
                            _state.update {
                                afterAi.copy(
                                    sourcePath = file.absolutePath,
                                    sourcePreview = preview,
                                    preview = if (s.combinedLocal) Pipeline.render(preview, params) else preview,
                                    params = params,
                                    presetId = if (s.combinedLocal) natural.id else null,
                                    presetName = null,
                                    editType = "combined",
                                    aiBusy = false, progressRes = null, combinedPanel = false,
                                    imageWidth = preview.width, imageHeight = preview.height,
                                )
                            }
                            return@launch
                        }
                        is AiResult.NoKey -> {
                            _state.update { it.copy(aiBusy = false, progressRes = null, aiError = getApplication<Application>().getString(R.string.ai_no_key)) }
                            return@launch
                        }
                        is AiResult.Failed -> {
                            _state.update { it.copy(aiBusy = false, progressRes = null, aiError = result.message) }
                            return@launch
                        }
                    }
                } else {
                    applyPreset(natural)
                    _state.update { it.copy(aiBusy = false, progressRes = null, combinedPanel = false) }
                }
            }
        }
    }

    // ------------------------------------------------------------------ saving

    fun save() {
        val s = _state.value
        val sourcePath = s.sourcePath ?: return
        if (s.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, progressRes = R.string.processing) }
            val context = getApplication<Application>()
            val baseQuality = Prefs.exportQuality(context)
            val quality = if (Prefs.compress(context)) (baseQuality - 15).coerceAtLeast(60) else baseQuality
            val keepAlpha = hasTransparency(s.originalPath ?: sourcePath)
            val result = withContext(Dispatchers.Default) {
                val full = BitmapUtils.decodeForRender(File(sourcePath)) ?: return@withContext null
                val rendered = if (s.params.isNeutral()) full else Pipeline.render(full, s.params)
                val edited = File(ImageStore.editedDir(context), "edited_${System.currentTimeMillis()}.jpg")
                val stored = ImageStore.saveBitmap(edited, rendered, quality, keepAlpha)
                val uri = if (stored) ImageStore.saveToGallery(context, rendered, quality, keepAlpha) else null
                val folder = Prefs.saveFolder(context)
                if (stored && folder.isNotBlank()) {
                    runCatching {
                        ImageStore.saveToTree(
                            context,
                            Uri.parse(folder),
                            rendered,
                            quality,
                            "LensAI_${System.currentTimeMillis()}.jpg",
                        )
                    }
                }
                if (rendered !== full) rendered.recycle()
                full.recycle()
                if (uri == null) null else edited to uri
            }
            if (result == null) {
                _state.update {
                    it.copy(busy = false, progressRes = null,
                        message = context.getString(R.string.save_failed), messageIsError = true)
                }
                return@launch
            }
            val (edited, uri) = result
            val presetName = s.presetName ?: s.presetId?.let { id ->
                Presets.byId(id)?.let { context.getString(it.nameRes) }
            } ?: ""
            runCatching {
                dao.insert(
                    EditRecord(
                        originalPath = s.originalPath ?: sourcePath,
                        editedPath = edited.absolutePath,
                        timestamp = System.currentTimeMillis(),
                        presetName = presetName,
                        editType = s.editType,
                        params = ParamsCodec.encode(s.params),
                    )
                )
            }
            _state.update {
                it.copy(
                    busy = false, progressRes = null,
                    message = context.getString(R.string.saved_gallery), messageIsError = false,
                    lastSavedUri = uri.toString(),
                )
            }
        }
    }

    fun exportTo(treeUri: Uri) {
        val s = _state.value
        val sourcePath = s.sourcePath ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, progressRes = R.string.processing) }
            val context = getApplication<Application>()
            val quality = Prefs.exportQuality(context)
            val ok = withContext(Dispatchers.Default) {
                val full = BitmapUtils.decodeForRender(File(sourcePath)) ?: return@withContext false
                val rendered = if (s.params.isNeutral()) full else Pipeline.render(full, s.params)
                val name = "LensAI_${System.currentTimeMillis()}.jpg"
                val uri = ImageStore.saveToTree(context, treeUri, rendered, quality, name)
                if (rendered !== full) rendered.recycle()
                full.recycle()
                uri != null
            }
            _state.update {
                it.copy(
                    busy = false, progressRes = null,
                    message = context.getString(if (ok) R.string.saved_gallery else R.string.save_failed),
                    messageIsError = !ok,
                )
            }
        }
    }

    /** Renders the current edit at full resolution and hands it to the system share sheet. */
    fun shareCurrent() {
        val s = _state.value
        val sourcePath = s.sourcePath ?: return
        if (s.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, progressRes = R.string.processing) }
            val context = getApplication<Application>()
            val file = withContext(Dispatchers.Default) {
                val full = BitmapUtils.decodeForRender(File(sourcePath)) ?: return@withContext null
                val rendered = if (s.params.isNeutral()) full else Pipeline.render(full, s.params)
                val out = File(context.cacheDir, "share_${System.currentTimeMillis()}.jpg")
                val ok = ImageStore.saveBitmap(
                    out,
                    rendered,
                    Prefs.exportQuality(context),
                    hasTransparency(s.originalPath ?: sourcePath),
                )
                if (rendered !== full) rendered.recycle()
                full.recycle()
                if (ok) out else null
            }
            _state.update { it.copy(busy = false, progressRes = null) }
            if (file == null) {
                _state.update {
                    it.copy(message = context.getString(R.string.share_failed), messageIsError = true)
                }
                return@launch
            }
            runCatching { ImageStore.share(context, ImageStore.fileUri(context, file)) }
        }
    }

    fun shareLast() {
        val uri = _state.value.lastSavedUri ?: return
        runCatching { ImageStore.share(getApplication(), Uri.parse(uri)) }
    }

    // ------------------------------------------------------------------ settings

    fun setLanguage(value: String) = Prefs.setLanguage(getApplication(), value)
    fun setTheme(value: String) = Prefs.setThemeMode(getApplication(), value)
    fun setQuality(value: Int) = Prefs.setExportQuality(getApplication(), value)
    fun setCompress(value: Boolean) = Prefs.setCompress(getApplication(), value)
    fun setAiMode(value: String) = Prefs.setAiMode(getApplication(), value)
    fun setWorkerUrl(value: String) = Prefs.setWorkerUrl(getApplication(), value)
    fun setWorkerToken(value: String) = Prefs.setWorkerToken(getApplication(), value)
    fun saveOpenAiKey(value: String) {
        val context = getApplication<Application>()
        if (value.isBlank()) return
        Secrets.save(context, Secrets.OPENAI_KEY, value.trim())
        _state.update { it.copy(message = context.getString(R.string.openai_key_saved), messageIsError = false) }
    }

    fun clearOpenAiKey() {
        Secrets.clear(getApplication(), Secrets.OPENAI_KEY)
    }

    // ------------------------------------------------------------------ internals

    private suspend fun renderPreview() {
        val s = _state.value
        val source = s.sourcePreview ?: return
        val out = if (s.params.isNeutral()) source
        else withContext(Dispatchers.Default) { Pipeline.render(source, s.params) }
        _state.update { if (it.sourcePreview === source) it.copy(preview = out) else it }
    }

    private fun hasTransparency(path: String?): Boolean {
        val name = path?.lowercase() ?: return false
        return name.endsWith(".png") || name.endsWith(".webp")
    }

    private fun snapshotOf(s: AppState) = EditSnapshot(
        params = s.params,
        sourcePath = s.sourcePath,
        sourcePreview = s.sourcePreview,
        presetId = s.presetId,
        presetName = s.presetName,
        editType = s.editType,
    )

    private fun pushUndo(snapshot: EditSnapshot) {
        undoStack.addLast(snapshot)
        while (undoStack.size > 12) undoStack.removeFirst()
        redoStack.clear()
        _state.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false) }
    }

    private fun restore(snapshot: EditSnapshot) {
        _state.update {
            it.copy(
                params = snapshot.params,
                sourcePath = snapshot.sourcePath,
                sourcePreview = snapshot.sourcePreview,
                presetId = snapshot.presetId,
                presetName = snapshot.presetName,
                editType = snapshot.editType,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
            )
        }
        renderChannel.trySend(Unit)
    }
}
