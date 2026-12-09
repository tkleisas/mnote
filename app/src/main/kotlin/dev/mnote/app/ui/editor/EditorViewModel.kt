package dev.mnote.app.ui.editor

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.mnote.app.export.NotebookPdfExporter
import dev.mnote.app.export.PagePngExporter
import dev.mnote.app.logging.AndroidAppLogger
import dev.mnote.app.logging.AppLogger
import dev.mnote.app.presentation.PageSnapshotRenderer
import dev.mnote.app.ui.editor.math.MathBlockDraft
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.NewMathBlock
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageSummary
import dev.mnote.present.server.PresentationPageState
import dev.mnote.present.server.PresentationScreenMode
import dev.mnote.present.server.PresentationSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class EditorUiState(
    val isLoading: Boolean = true,
    val notebookTitle: String = "",
    val pages: List<PageSummary> = emptyList(),
    val page: Page? = null,
    val isSaving: Boolean = false,
    val tool: DrawingTool = DrawingTool.PEN,
    val inkColorArgb: Int = DEFAULT_INK_COLOR,
    val inkSizePt: Float = DEFAULT_INK_SIZE_PT,
    val error: EditorError? = null,
    val exportStatus: ExportStatus = ExportStatus.IDLE,
    val pngExportStatus: ExportStatus = ExportStatus.IDLE,
    val presentation: PresentationUiState = PresentationUiState.Idle,
    val presentationAccessPending: Boolean = false,
    val presentationStartedAtMillis: Long? = null,
    val screenMode: PresentationScreenMode = PresentationScreenMode.CONTENT,
    val laserActive: Boolean = false,
    val nextPagePreview: ByteArray? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val inkHistoryRevision: Int = 0,
    val snapEnabled: Boolean = true,
    val fillShapes: Boolean = false,
    val showMeasurements: Boolean = true,
    val showGuides: Boolean = false,
    val pageView: PageViewState = PageViewState(),
    val pageThumbnails: Map<PageId, ByteArray> = emptyMap()
) {
    val toolConfig: InkToolConfig
        get() = InkToolConfig(tool, inkColorArgb, inkSizePt)
}

sealed interface PresentationUiState {
    data object Idle : PresentationUiState
    data object Starting : PresentationUiState
    data class Running(val url: String) : PresentationUiState
    data object Failed : PresentationUiState
}

enum class ExportStatus {
    IDLE,
    EXPORTING,
    SUCCESS,
    FAILED
}

enum class EditorError {
    LOAD_FAILED,
    PAGE_FAILED,
    SAVE_FAILED,
    ERASE_FAILED,
    NOTES_FAILED,
    HISTORY_FAILED,
    RECOGNITION_FAILED
}

@Suppress("TooManyFunctions")
class EditorViewModel(
    private val notebookId: NotebookId,
    internal val repository: NotebookRepository,
    private val pdfExporter: NotebookPdfExporter? = null,
    internal val pngExporter: PagePngExporter? = null,
    private val logger: AppLogger = AppLogger.None,
    private val snapshotRenderer: PageSnapshotRenderer = PageSnapshotRenderer()
) : ViewModel() {
    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()
    private var lastDrawingTool: DrawingTool = DrawingTool.PEN
    private val previewRenderer = PageSnapshotRenderer(scale = PREVIEW_SCALE)
    private val thumbnailRenderer = PageSnapshotRenderer(scale = THUMBNAIL_SCALE)
    private var previewJob: Job? = null
    private var thumbnailJob: Job? = null
    internal val history = PageHistory()
    internal val historyMutex = Mutex()
    internal val presentation = PresentationSession(
        scope = viewModelScope,
        snapshotProvider = { snapshotForPresentation() },
        nextSnapshotProvider = { snapshotForNextPresentationPage() },
        pageStateProvider = { currentPageState() },
        logger = logger
    )

    init {
        load()
        viewModelScope.launch {
            presentation.state.collect { current ->
                val wasRunning = _state.value.presentation is PresentationUiState.Running
                _state.update {
                    it.copy(
                        presentation = current.presentation,
                        presentationAccessPending = current.accessPending,
                        presentationStartedAtMillis = current.startedAtMillis,
                        screenMode = current.screenMode,
                        laserActive = current.laserActive
                    )
                }
                val isRunning = current.presentation is PresentationUiState.Running
                when {
                    !wasRunning && isRunning -> refreshNextPagePreview()
                    wasRunning && !isRunning -> clearNextPagePreview()
                }
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            runCatching {
                val notebook = repository.getNotebook(notebookId)
                checkNotNull(notebook) { "Notebook ${notebookId.value} does not exist" }
                val summaries = repository.listPageSummaries(notebookId).ifEmpty {
                    listOf(PageSummary(repository.addPage(notebookId).id, 0))
                }
                val page = repository.getPage(summaries.first().id)
                checkNotNull(page) { "Notebook ${notebookId.value} has no page" }
                Triple(notebook, summaries, page)
            }.onSuccess { (notebook, summaries, page) ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        notebookTitle = notebook.title,
                        pages = summaries,
                        page = page
                    )
                }
                resetHistory()
            }.onFailure {
                _state.update {
                    it.copy(isLoading = false, error = EditorError.LOAD_FAILED)
                }
            }
        }
    }

    fun selectPage(pageId: PageId) {
        if (_state.value.page?.id == pageId) return

        viewModelScope.launch {
            runCatching { repository.getPage(pageId) }
                .onSuccess { page ->
                    if (page != null) {
                        _state.update { it.copy(page = page, error = null) }
                        resetHistory()
                        notifyPageChanged()
                    }
                }
                .onFailure {
                    _state.update { it.copy(error = EditorError.PAGE_FAILED) }
                }
        }
    }

    fun addPage() {
        viewModelScope.launch {
            runCatching {
                val page = repository.addPage(notebookId)
                page to repository.listPageSummaries(notebookId)
            }.onSuccess { (page, summaries) ->
                _state.update { it.copy(page = page, pages = summaries, error = null) }
                resetHistory()
                notifyPageChanged()
            }.onFailure {
                _state.update { it.copy(error = EditorError.PAGE_FAILED) }
            }
        }
    }

    fun deletePage(pageId: PageId) {
        val pages = _state.value.pages
        if (pages.size <= 1) {
            _state.update { it.copy(error = EditorError.PAGE_FAILED) }
            return
        }
        val index = pages.indexOfFirst { it.id == pageId }
        if (index < 0) return
        val current = _state.value.page
        val fallback = pages.getOrNull(index - 1) ?: pages.getOrNull(index + 1)

        viewModelScope.launch {
            runCatching {
                repository.deletePage(pageId)
                repository.listPageSummaries(notebookId)
            }.onSuccess { summaries ->
                val nextPage = when {
                    current == null -> null

                    current.id == pageId -> fallback?.let { repository.getPage(it.id) }

                    else -> {
                        val position = summaries.firstOrNull { it.id == current.id }?.position
                        if (position != null) current.copy(position = position) else current
                    }
                }
                _state.update {
                    it.copy(
                        pages = summaries,
                        page = nextPage,
                        pageThumbnails = it.pageThumbnails - pageId,
                        error = null
                    )
                }
                resetHistory()
                notifyPageChanged()
            }.onFailure {
                _state.update { it.copy(error = EditorError.PAGE_FAILED) }
            }
        }
    }

    fun duplicatePage(pageId: PageId) {
        viewModelScope.launch {
            runCatching {
                val duplicate = repository.duplicatePage(pageId)
                duplicate to repository.listPageSummaries(notebookId)
            }.onSuccess { (duplicate, summaries) ->
                val page = repository.getPage(duplicate.id) ?: duplicate
                _state.update {
                    it.copy(pages = summaries, page = page, error = null)
                }
                resetHistory()
                notifyPageChanged()
            }.onFailure {
                _state.update { it.copy(error = EditorError.PAGE_FAILED) }
            }
        }
    }

    fun movePage(pageId: PageId, newPosition: Int) {
        val pages = _state.value.pages
        if (newPosition !in pages.indices) return

        viewModelScope.launch {
            runCatching {
                repository.movePage(pageId, newPosition)
                repository.listPageSummaries(notebookId)
            }.onSuccess { summaries ->
                _state.update { current ->
                    val page = current.page
                    val position = summaries.firstOrNull { it.id == page?.id }?.position
                    current.copy(
                        pages = summaries,
                        page = if (page != null && position != null) {
                            page.copy(position = position)
                        } else {
                            page
                        },
                        error = null
                    )
                }
                notifyPageChanged()
            }.onFailure {
                _state.update { it.copy(error = EditorError.PAGE_FAILED) }
            }
        }
    }

    fun saveStrokes(strokes: List<NewInkStroke>) {
        val page = _state.value.page ?: return
        if (strokes.isEmpty()) return

        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, error = null) }
            runCatching {
                repository.appendInkStrokes(page.id, strokes)
            }.onSuccess { saved ->
                _state.update { current ->
                    current.copy(
                        isSaving = false,
                        page = current.page?.let { currentPage ->
                            currentPage.copy(inkStrokes = currentPage.inkStrokes + saved)
                        }
                    )
                }
                historyMutex.withLock {
                    if (saved.isNotEmpty()) {
                        history.record(PageEdit.Ink(StrokeEdit.Added(saved)))
                    }
                    syncHistoryState()
                }
                invalidateThumbnail(page.id)
                presentation.notifyContentChanged()
            }.onFailure { error ->
                logger.error("Failed to save ink strokes", error)
                _state.update {
                    it.copy(isSaving = false, error = EditorError.SAVE_FAILED)
                }
            }
        }
    }

    fun eraseStrokes(encodedInputs: List<ByteArray>) {
        val page = _state.value.page
        val removed = when {
            page == null || encodedInputs.isEmpty() -> emptyList()

            else ->
                page.inkStrokes
                    .filter { stroke -> encodedInputs.any { it.contentEquals(stroke.input) } }
        }
        if (page == null || removed.isEmpty()) return
        val ids = removed.map { it.id }.toSet()

        viewModelScope.launch {
            runCatching {
                repository.deleteInkStrokes(page.id, ids)
            }.onSuccess {
                _state.update { current ->
                    current.copy(
                        page = current.page?.let { currentPage ->
                            currentPage.copy(
                                inkStrokes = currentPage.inkStrokes.filterNot { it.id in ids }
                            )
                        },
                        error = null
                    )
                }
                historyMutex.withLock {
                    history.record(PageEdit.Ink(StrokeEdit.Removed(removed)))
                    syncHistoryState()
                }
                invalidateThumbnail(page.id)
                presentation.notifyContentChanged()
            }.onFailure { error ->
                logger.error("Failed to erase ink strokes", error)
                _state.update { it.copy(error = EditorError.ERASE_FAILED) }
            }
        }
    }

    fun moveStrokes(translatedInputs: Map<ItemId, ByteArray>) {
        val page = _state.value.page
        if (page == null || translatedInputs.isEmpty()) return
        val before = page.inkStrokes.filter { it.id in translatedInputs }
        if (before.isEmpty()) return
        val after = before.map { stroke ->
            stroke.copy(input = translatedInputs.getValue(stroke.id))
        }

        viewModelScope.launch {
            runCatching { repository.updateInkStrokes(page.id, after) }
                .onSuccess {
                    _state.update { current ->
                        if (current.page?.id != page.id) return@update current
                        val updated = after.associateBy { it.id }
                        current.copy(
                            page = current.page.copy(
                                inkStrokes = current.page.inkStrokes.map {
                                    updated[it.id] ?: it
                                }
                            ),
                            inkHistoryRevision = current.inkHistoryRevision + 1,
                            error = null
                        )
                    }
                    historyMutex.withLock {
                        if (_state.value.page?.id == page.id) {
                            history.record(PageEdit.Ink(StrokeEdit.Translated(before, after)))
                            syncHistoryState()
                        }
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure { error ->
                    logger.error("Failed to move strokes", error)
                    _state.update { it.copy(error = EditorError.HISTORY_FAILED) }
                }
        }
    }

    fun undo() = applyHistory(undo = true)

    fun redo() = applyHistory(undo = false)

    private fun applyHistory(undo: Boolean) {
        val page = _state.value.page ?: return
        viewModelScope.launch {
            historyMutex.withLock {
                val edit = if (undo) history.takeUndo() else history.takeRedo()
                if (edit == null) {
                    syncHistoryState()
                    return@withLock
                }
                runCatching { applyPageEdit(page.id, edit, undo) }
                    .onSuccess {
                        if (_state.value.page?.id == page.id) {
                            _state.update { current ->
                                val currentPage = current.page ?: return@update current
                                current.copy(
                                    page = applyPageEditToPage(currentPage, edit, undo),
                                    inkHistoryRevision = current.inkHistoryRevision + 1,
                                    error = null
                                )
                            }
                            if (undo) history.pushRedo(edit) else history.pushUndo(edit)
                            invalidateThumbnail(page.id)
                            presentation.notifyContentChanged()
                        }
                    }
                    .onFailure { error ->
                        if (_state.value.page?.id == page.id) {
                            if (undo) history.pushUndo(edit) else history.pushRedo(edit)
                            logger.error("Failed to apply undo/redo", error)
                            _state.update { it.copy(error = EditorError.HISTORY_FAILED) }
                        }
                    }
                syncHistoryState()
            }
        }
    }

    private suspend fun applyPageEdit(pageId: PageId, edit: PageEdit, undo: Boolean) {
        when (edit) {
            is PageEdit.Ink -> applyStrokeEdit(pageId, edit.edit, undo)

            is PageEdit.ShapeAdded -> if (undo) {
                repository.deleteGeometryShape(pageId, edit.shape.id)
            } else {
                repository.restoreGeometryShapes(pageId, listOf(edit.shape))
            }

            is PageEdit.ShapeRemoved -> if (undo) {
                repository.restoreGeometryShapes(pageId, listOf(edit.shape))
            } else {
                repository.deleteGeometryShape(pageId, edit.shape.id)
            }

            is PageEdit.ShapeUpdated -> repository.updateGeometryShape(
                pageId,
                if (undo) edit.before else edit.after
            )

            is PageEdit.Composite -> {
                val edits = if (undo) edit.edits.asReversed() else edit.edits
                edits.forEach { child -> applyPageEdit(pageId, child, undo) }
            }
        }
    }

    private fun applyPageEditToPage(page: Page, edit: PageEdit, undo: Boolean): Page = when (edit) {
        is PageEdit.Ink -> page.copy(
            inkStrokes = applyEditToStrokes(page.inkStrokes, edit.edit, undo)
        )

        is PageEdit.ShapeAdded,
        is PageEdit.ShapeRemoved,
        is PageEdit.ShapeUpdated -> page.copy(
            shapes = applyEditToShapes(page.shapes, edit, undo)
        )

        is PageEdit.Composite -> {
            val edits = if (undo) edit.edits.asReversed() else edit.edits
            edits.fold(page) { current, child ->
                applyPageEditToPage(current, child, undo)
            }
        }
    }

    private suspend fun applyStrokeEdit(pageId: PageId, edit: StrokeEdit, undo: Boolean) {
        val ids = edit.strokes.map { it.id }.toSet()
        when (edit) {
            is StrokeEdit.Added -> if (undo) {
                repository.deleteInkStrokes(pageId, ids)
            } else {
                repository.restoreInkStrokes(pageId, edit.strokes)
            }

            is StrokeEdit.Removed -> if (undo) {
                repository.restoreInkStrokes(pageId, edit.strokes)
            } else {
                repository.deleteInkStrokes(pageId, ids)
            }

            is StrokeEdit.Translated -> repository.updateInkStrokes(
                pageId,
                if (undo) edit.before else edit.after
            )
        }
    }

    private fun applyEditToShapes(shapes: List<GeometryShape>, edit: PageEdit, undo: Boolean): List<GeometryShape> =
        when (edit) {
            is PageEdit.ShapeAdded -> if (undo) {
                shapes.filterNot { it.id == edit.shape.id }
            } else {
                (shapes + edit.shape).distinctBy { it.id }.sortedBy { it.z }
            }

            is PageEdit.ShapeRemoved -> if (undo) {
                (shapes + edit.shape).distinctBy { it.id }.sortedBy { it.z }
            } else {
                shapes.filterNot { it.id == edit.shape.id }
            }

            is PageEdit.ShapeUpdated -> {
                val target = if (undo) edit.before else edit.after
                shapes.map { if (it.id == target.id) target else it }.sortedBy { it.z }
            }

            is PageEdit.Composite -> {
                val edits = if (undo) edit.edits.asReversed() else edit.edits
                edits.fold(shapes) { current, child ->
                    applyEditToShapes(current, child, undo)
                }
            }

            is PageEdit.Ink -> shapes
        }

    private fun applyEditToStrokes(strokes: List<InkStroke>, edit: StrokeEdit, undo: Boolean): List<InkStroke> {
        val ids = edit.strokes.map { it.id }.toSet()
        return when (edit) {
            is StrokeEdit.Added -> if (undo) {
                strokes.filterNot { it.id in ids }
            } else {
                (strokes + edit.strokes).distinctBy { it.id }.sortedBy { it.z }
            }

            is StrokeEdit.Removed -> if (undo) {
                (strokes + edit.strokes).distinctBy { it.id }.sortedBy { it.z }
            } else {
                strokes.filterNot { it.id in ids }
            }

            is StrokeEdit.Translated -> {
                val target = (if (undo) edit.before else edit.after).associateBy { it.id }
                strokes.map { target[it.id] ?: it }.sortedBy { it.z }
            }
        }
    }

    internal fun invalidateThumbnail(pageId: PageId) {
        _state.update { current ->
            if (pageId in current.pageThumbnails) {
                current.copy(pageThumbnails = current.pageThumbnails - pageId)
            } else {
                current
            }
        }
    }

    internal fun updateState(transform: (EditorUiState) -> EditorUiState) {
        _state.update(transform)
    }

    internal fun syncHistoryState() {
        _state.update { it.copy(canUndo = history.canUndo, canRedo = history.canRedo) }
    }

    private fun resetHistory() {
        history.clear()
        _state.update {
            it.copy(canUndo = false, canRedo = false, inkHistoryRevision = 0)
        }
    }

    fun insertMathBlock(draft: MathBlockDraft) {
        val page = _state.value.page ?: return
        val (width, height) = fittedMathSize(draft, page) ?: return
        val x = ((page.spec.widthPt - width) / 2f).coerceAtLeast(0f)
        val y = ((page.spec.heightPt - height) / 2f).coerceAtLeast(0f)
        val block = NewMathBlock(
            x = x,
            y = y,
            width = width,
            height = height,
            latex = draft.latex,
            svg = draft.svg,
            svgWidth = draft.svgWidth,
            svgHeight = draft.svgHeight
        )

        viewModelScope.launch {
            runCatching { repository.appendMathBlock(page.id, block) }
                .onSuccess { saved ->
                    _state.update { current ->
                        if (current.page?.id != page.id) return@update current
                        current.copy(
                            page = current.page.copy(
                                mathBlocks = current.page.mathBlocks + saved
                            ),
                            error = null
                        )
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure {
                    _state.update { it.copy(error = EditorError.SAVE_FAILED) }
                }
        }
    }

    fun updateMathBlock(block: MathBlock, draft: MathBlockDraft) {
        val page = _state.value.page ?: return
        val (width, height) = fittedMathSize(draft, page) ?: return
        val x = block.x.coerceIn(0f, (page.spec.widthPt - width).coerceAtLeast(0f))
        val y = block.y.coerceIn(0f, (page.spec.heightPt - height).coerceAtLeast(0f))
        val updated = block.copy(
            x = x,
            y = y,
            width = width,
            height = height,
            latex = draft.latex,
            svg = draft.svg,
            svgWidth = draft.svgWidth,
            svgHeight = draft.svgHeight
        )

        viewModelScope.launch {
            runCatching { repository.updateMathBlock(page.id, updated) }
                .onSuccess {
                    _state.update { current ->
                        if (current.page?.id != page.id) return@update current
                        current.copy(
                            page = current.page.copy(
                                mathBlocks = current.page.mathBlocks.map {
                                    if (it.id == updated.id) updated else it
                                }
                            ),
                            error = null
                        )
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure {
                    _state.update { it.copy(error = EditorError.SAVE_FAILED) }
                }
        }
    }

    fun moveMathBlock(blockId: ItemId, x: Float, y: Float) {
        val page = _state.value.page ?: return
        val block = page.mathBlocks.firstOrNull { it.id == blockId } ?: return
        val moved = block.copy(
            x = x.coerceIn(0f, (page.spec.widthPt - block.width).coerceAtLeast(0f)),
            y = y.coerceIn(0f, (page.spec.heightPt - block.height).coerceAtLeast(0f))
        )
        _state.update { current ->
            if (current.page?.id != page.id) return@update current
            current.copy(
                page = current.page.copy(
                    mathBlocks = current.page.mathBlocks.map {
                        if (it.id == blockId) moved else it
                    }
                )
            )
        }
        viewModelScope.launch {
            runCatching { repository.updateMathBlock(page.id, moved) }
                .onSuccess {
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure {
                    _state.update { it.copy(error = EditorError.SAVE_FAILED) }
                }
        }
    }

    fun deleteMathBlock(block: MathBlock) {
        val page = _state.value.page ?: return
        viewModelScope.launch {
            runCatching { repository.deleteMathBlock(page.id, block.id) }
                .onSuccess {
                    _state.update { current ->
                        if (current.page?.id != page.id) return@update current
                        current.copy(
                            page = current.page.copy(
                                mathBlocks = current.page.mathBlocks.filterNot {
                                    it.id == block.id
                                }
                            ),
                            error = null
                        )
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure {
                    _state.update { it.copy(error = EditorError.SAVE_FAILED) }
                }
        }
    }

    private fun fittedMathSize(draft: MathBlockDraft, page: Page): Pair<Float, Float>? {
        if (!draft.hasUsableViewport()) return null
        val maxWidth = page.spec.widthPt * MATH_MAX_PAGE_FRACTION
        val maxHeight = page.spec.heightPt * MATH_MAX_PAGE_FRACTION
        val scale = minOf(1f, maxWidth / draft.svgWidth, maxHeight / draft.svgHeight)
        return (draft.svgWidth * scale) to (draft.svgHeight * scale)
    }

    private fun MathBlockDraft.hasUsableViewport(): Boolean {
        if (!svgWidth.isFinite() || !svgHeight.isFinite()) return false
        return svgWidth > 0f && svgHeight > 0f
    }

    fun saveNotes(notes: String) {
        val page = _state.value.page ?: return
        viewModelScope.launch {
            runCatching { repository.updatePageNotes(page.id, notes) }
                .onSuccess {
                    _state.update { current ->
                        if (current.page?.id == page.id) {
                            current.copy(page = current.page.copy(notes = notes), error = null)
                        } else {
                            current
                        }
                    }
                }
                .onFailure { error ->
                    logger.error("Failed to save speaker notes", error)
                    _state.update { it.copy(error = EditorError.NOTES_FAILED) }
                }
        }
    }

    fun loadPageThumbnails() {
        thumbnailJob?.cancel()
        thumbnailJob = viewModelScope.launch {
            _state.value.pages.forEach { summary ->
                if (summary.id in _state.value.pageThumbnails) return@forEach
                val page = repository.getPage(summary.id) ?: return@forEach
                val bytes = withContext(Dispatchers.Default) {
                    thumbnailRenderer.render(
                        page,
                        _state.value.showMeasurements
                    )
                }
                if (_state.value.pages.any { it.id == summary.id }) {
                    _state.update {
                        it.copy(pageThumbnails = it.pageThumbnails + (summary.id to bytes))
                    }
                }
            }
        }
    }

    fun zoomIn() {
        _state.update { it.copy(pageView = it.pageView.zoomIn()) }
    }

    fun zoomOut() {
        _state.update { it.copy(pageView = it.pageView.zoomOut()) }
    }

    fun fitPage() {
        _state.update { it.copy(pageView = it.pageView.fit()) }
    }

    fun setPageView(view: PageViewState) {
        _state.update {
            it.copy(
                pageView = view.copy(
                    zoom = view.zoom.coerceIn(
                        PageViewState.MIN_ZOOM,
                        PageViewState.MAX_ZOOM
                    )
                )
            )
        }
    }

    fun selectTool(tool: DrawingTool) {
        if (tool == DrawingTool.PEN || tool == DrawingTool.HIGHLIGHTER) {
            lastDrawingTool = tool
        }
        presentation.deactivateLaser()
        _state.update { it.copy(tool = tool, laserActive = false) }
    }

    fun selectColor(colorArgb: Int) {
        presentation.deactivateLaser()
        _state.update { current ->
            current.copy(
                inkColorArgb = colorArgb,
                // A colour has no effect on the eraser or lasso. Selecting one
                // is an intent to draw again, so restore the last drawing tool.
                tool = if (current.tool == DrawingTool.ERASER ||
                    current.tool == DrawingTool.LASSO ||
                    current.tool == DrawingTool.PAN
                ) {
                    lastDrawingTool
                } else {
                    current.tool
                },
                laserActive = false
            )
        }
    }

    fun selectSize(sizePt: Float) {
        presentation.deactivateLaser()
        _state.update { current ->
            current.copy(
                inkSizePt = sizePt,
                tool = if (current.tool == DrawingTool.ERASER ||
                    current.tool == DrawingTool.LASSO ||
                    current.tool == DrawingTool.PAN
                ) {
                    lastDrawingTool
                } else {
                    current.tool
                },
                laserActive = false
            )
        }
    }

    private suspend fun snapshotForPresentation(): PresentationSnapshot? {
        val page = _state.value.page ?: return null
        val bytes = withContext(Dispatchers.Default) {
            snapshotRenderer.render(page, _state.value.showMeasurements)
        }
        return PresentationSnapshot(
            bytes = bytes,
            mimeType = PageSnapshotRenderer.MIME_TYPE,
            revision = page.snapshotRevision()
        )
    }

    private fun Page.snapshotRevision(): String =
        "${id.value}:${inkStrokes.size}:${mathBlocks.size}:${shapes.size}:${images.size}"

    private fun notifyPageChanged() {
        if (_state.value.presentation !is PresentationUiState.Running) return
        currentPageState()?.let(presentation::updatePageState)
        refreshNextPagePreview()
    }

    private fun currentPageState(): PresentationPageState? {
        val current = _state.value.page
        val pages = _state.value.pages
        val index = if (current == null) -1 else pages.indexOfFirst { it.id == current.id }
        return if (current == null || index < 0) {
            null
        } else {
            PresentationPageState(
                currentPageId = current.id.value,
                nextPageId = pages.getOrNull(index + 1)?.id?.value
            )
        }
    }

    private fun clearNextPagePreview() {
        previewJob?.cancel()
        previewJob = null
        _state.update { it.copy(nextPagePreview = null) }
    }

    private fun refreshNextPagePreview() {
        val current = _state.value.page
        if (_state.value.presentation !is PresentationUiState.Running || current == null) {
            return
        }
        val pages = _state.value.pages
        val index = pages.indexOfFirst { it.id == current.id }
        previewJob?.cancel()
        previewJob = null
        val next = if (index < 0) null else pages.getOrNull(index + 1)
        _state.update { it.copy(nextPagePreview = null) }
        if (next == null) return
        previewJob = viewModelScope.launch {
            runCatching { repository.getPage(next.id) }
                .onSuccess { page ->
                    if (page == null) return@onSuccess
                    val bytes = withContext(Dispatchers.Default) {
                        previewRenderer.render(page, _state.value.showMeasurements)
                    }
                    val state = _state.value
                    if (state.page?.id == current.id &&
                        state.presentation is PresentationUiState.Running &&
                        state.pages.getOrNull(index + 1)?.id == next.id
                    ) {
                        _state.update { it.copy(nextPagePreview = bytes) }
                    }
                }
        }
    }

    private suspend fun snapshotForNextPresentationPage(): PresentationSnapshot? {
        val nextId = currentPageState()?.nextPageId
        val page = nextId?.let { repository.getPage(PageId(it)) } ?: return null
        val bytes = withContext(Dispatchers.Default) {
            snapshotRenderer.render(page, _state.value.showMeasurements)
        }
        return PresentationSnapshot(
            bytes = bytes,
            mimeType = PageSnapshotRenderer.MIME_TYPE,
            revision = page.snapshotRevision()
        )
    }

    override fun onCleared() {
        thumbnailJob?.cancel()
        presentation.close()
        super.onCleared()
    }

    fun exportPdf(destination: Uri) {
        val exporter = pdfExporter ?: return
        viewModelScope.launch {
            _state.update { it.copy(exportStatus = ExportStatus.EXPORTING) }
            runCatching {
                exporter.export(
                    notebookId = notebookId,
                    title = _state.value.notebookTitle,
                    destination = destination,
                    showMeasurements = _state.value.showMeasurements
                )
            }.onSuccess {
                _state.update { it.copy(exportStatus = ExportStatus.SUCCESS) }
            }.onFailure { error ->
                logger.error("Failed to export PDF", error)
                _state.update { it.copy(exportStatus = ExportStatus.FAILED) }
            }
        }
    }

    fun consumeExportStatus() {
        _state.update { it.copy(exportStatus = ExportStatus.IDLE) }
    }

    companion object {
        private const val PREVIEW_SCALE = 0.5f
        private const val THUMBNAIL_SCALE = 0.35f
        private const val MATH_MAX_PAGE_FRACTION = 0.8f

        fun factory(
            notebookId: NotebookId,
            repository: NotebookRepository,
            pdfExporter: NotebookPdfExporter?,
            pngExporter: PagePngExporter?,
            logger: AppLogger = AndroidAppLogger
        ) = viewModelFactory {
            initializer {
                EditorViewModel(
                    notebookId = notebookId,
                    repository = repository,
                    pdfExporter = pdfExporter,
                    pngExporter = pngExporter,
                    logger = logger
                )
            }
        }
    }
}
