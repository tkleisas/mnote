package dev.mnote.app.ui.editor

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.mnote.app.export.NotebookPdfExporter
import dev.mnote.app.export.PagePngExporter
import dev.mnote.app.kernel.KernelPlotConverter
import dev.mnote.app.kernel.KernelPlotRange
import dev.mnote.app.kernel.KernelService
import dev.mnote.app.kernel.PendingKernelResult
import dev.mnote.app.kernel.detectKernelVariable
import dev.mnote.app.kernel.kernelOperationFromName
import dev.mnote.app.logging.AndroidAppLogger
import dev.mnote.app.logging.AppLogger
import dev.mnote.app.presentation.PageSnapshotRenderer
import dev.mnote.app.recognition.MathRecognitionService
import dev.mnote.app.recognition.RecognitionSampleRecorder
import dev.mnote.app.settings.KernelSettings
import dev.mnote.app.settings.SettingsRepository
import dev.mnote.app.ui.editor.formula.FormulaAssistNotice
import dev.mnote.app.ui.editor.formula.FormulaAssistStatus
import dev.mnote.app.ui.editor.formula.FormulaAssistUiState
import dev.mnote.app.ui.editor.formula.FormulaBounds
import dev.mnote.app.ui.editor.formula.FormulaCandidate
import dev.mnote.app.ui.editor.formula.FormulaCandidateRasterizer
import dev.mnote.app.ui.editor.formula.FormulaGhost
import dev.mnote.app.ui.editor.formula.fitGhost
import dev.mnote.app.ui.editor.formula.formulaSourceStrokes
import dev.mnote.app.ui.editor.ink.LassoSelection
import dev.mnote.app.ui.editor.ink.pagePoints
import dev.mnote.app.ui.editor.ink.rotateEncodedInput
import dev.mnote.app.ui.editor.ink.toInkStroke
import dev.mnote.app.ui.editor.ink.transformEncodedInputAroundPoint
import dev.mnote.app.ui.editor.ink.transformEncodedInputAroundRotatedCenter
import dev.mnote.app.ui.editor.ink.translateEncodedInput
import dev.mnote.app.ui.editor.math.MathBlockDraft
import dev.mnote.core.kernel.KernelError
import dev.mnote.core.kernel.KernelErrorKind
import dev.mnote.core.kernel.KernelOperation
import dev.mnote.core.kernel.KernelRequest
import dev.mnote.core.kernel.KernelResult
import dev.mnote.core.model.BrushFamilyId
import dev.mnote.core.model.GeometryShape
import dev.mnote.core.model.ImageBlock
import dev.mnote.core.model.InkStroke
import dev.mnote.core.model.ItemId
import dev.mnote.core.model.MathBlock
import dev.mnote.core.model.NewGeometryShape
import dev.mnote.core.model.NewImageBlock
import dev.mnote.core.model.NewInkStroke
import dev.mnote.core.model.NewMathBlock
import dev.mnote.core.model.NewPlotBlock
import dev.mnote.core.model.NotebookId
import dev.mnote.core.model.NotebookRepository
import dev.mnote.core.model.Page
import dev.mnote.core.model.PageId
import dev.mnote.core.model.PageObjectAdapters
import dev.mnote.core.model.PageObjectMetadata
import dev.mnote.core.model.PageObjectPayload
import dev.mnote.core.model.PageObjectTransform
import dev.mnote.core.model.PageObjectUpdates
import dev.mnote.core.model.PageSummary
import dev.mnote.core.model.PlotBlock
import dev.mnote.core.model.ShapePoint
import dev.mnote.present.server.PresentationPageState
import dev.mnote.present.server.PresentationScreenMode
import dev.mnote.present.server.PresentationSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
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
    val pageThumbnails: Map<PageId, ByteArray> = emptyMap(),
    val formulaAssist: FormulaAssistUiState = FormulaAssistUiState(),
    val kernelOperationRunning: Boolean = false,
    val pendingKernelResult: PendingKernelResult? = null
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
    RECOGNITION_FAILED,
    KERNEL_UNAVAILABLE,
    KERNEL_FAILED
}

@Suppress("LargeClass", "LongParameterList", "TooManyFunctions")
class EditorViewModel(
    private val notebookId: NotebookId,
    internal val repository: NotebookRepository,
    private val pdfExporter: NotebookPdfExporter? = null,
    internal val pngExporter: PagePngExporter? = null,
    private val logger: AppLogger = AppLogger.None,
    private val snapshotRenderer: PageSnapshotRenderer = PageSnapshotRenderer(),
    private val recognitionService: MathRecognitionService? = null,
    private val sampleRecorder: RecognitionSampleRecorder? = null,
    private val settingsRepository: SettingsRepository? = null,
    private val kernelService: KernelService? = null
) : ViewModel() {
    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()
    private val _formulaCandidates = MutableSharedFlow<FormulaCandidate>(extraBufferCapacity = 1)
    val formulaCandidates: SharedFlow<FormulaCandidate> = _formulaCandidates.asSharedFlow()
    private var lastDrawingTool: DrawingTool = DrawingTool.PEN
    private data class FormulaSession(
        val pageId: PageId,
        val strokeIds: MutableSet<ItemId>,
        var bounds: FormulaBounds,
        var lastStrokeAt: Long
    )

    private var formulaSession: FormulaSession? = null
    private var formulaIdleJob: Job? = null
    private var formulaCandidateCounter = 0L
    private var kernelRequestCounter = 0L
    private var pendingFormulaCandidateId: Long? = null
    private val previewRenderer = PageSnapshotRenderer(scale = PREVIEW_SCALE)
    private val thumbnailRenderer = PageSnapshotRenderer(scale = THUMBNAIL_SCALE)
    private var previewJob: Job? = null
    private var thumbnailJob: Job? = null
    private val pageCommandMutex = Mutex()
    internal val history = PageHistory()
    private val pageEditApplier = PageEditApplier(repository)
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
            pageCommandMutex.withLock {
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
    }

    fun selectPage(pageId: PageId) {
        dismissFormulaGhost()
        viewModelScope.launch {
            pageCommandMutex.withLock {
                if (_state.value.page?.id == pageId) return@withLock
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
    }

    fun addPage() {
        dismissFormulaGhost()
        viewModelScope.launch {
            pageCommandMutex.withLock {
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
    }

    fun deletePage(pageId: PageId) {
        dismissFormulaGhost()
        viewModelScope.launch {
            pageCommandMutex.withLock {
                val pages = _state.value.pages
                if (pages.size <= 1) {
                    _state.update { it.copy(error = EditorError.PAGE_FAILED) }
                    return@withLock
                }
                val index = pages.indexOfFirst { it.id == pageId }
                if (index < 0) return@withLock
                val current = _state.value.page
                val fallback = pages.getOrNull(index - 1) ?: pages.getOrNull(index + 1)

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
    }

    fun duplicatePage(pageId: PageId) {
        dismissFormulaGhost()
        viewModelScope.launch {
            pageCommandMutex.withLock {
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
    }

    fun movePage(pageId: PageId, newPosition: Int) {
        viewModelScope.launch {
            pageCommandMutex.withLock {
                val pages = _state.value.pages
                if (newPosition !in pages.indices) return@withLock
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
                    if (current.page?.id == page.id) {
                        current.copy(
                            isSaving = false,
                            page = current.page.copy(
                                inkStrokes = current.page.inkStrokes + saved
                            )
                        )
                    } else {
                        current.copy(isSaving = false)
                    }
                }
                historyMutex.withLock {
                    if (_state.value.page?.id == page.id) {
                        if (saved.isNotEmpty()) {
                            history.record(PageEdit.Ink(StrokeEdit.Added(saved)))
                        }
                        syncHistoryState()
                    }
                }
                addFormulaStrokes(page, saved)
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

    fun setFormulaAssistEnabled(enabled: Boolean) {
        formulaIdleJob?.cancel()
        formulaSession = null
        pendingFormulaCandidateId = null
        val notice = if (enabled && recognitionService?.isModelInstalled() == false) {
            FormulaAssistNotice.MODEL_MISSING
        } else {
            null
        }
        _state.update {
            it.copy(
                formulaAssist = FormulaAssistUiState(
                    enabled = enabled,
                    notice = notice
                )
            )
        }
    }

    @Suppress("ReturnCount")
    fun recognizeFormulaSelection(indices: Set<Int>) {
        val page = _state.value.page ?: return
        val strokes = indices.mapNotNull { page.inkStrokes.getOrNull(it) }
        if (strokes.isEmpty()) return
        val bounds = FormulaCandidateRasterizer.boundsFor(strokes, page) ?: return
        val notice = if (recognitionService?.isModelInstalled() == false) {
            FormulaAssistNotice.MODEL_MISSING
        } else {
            null
        }
        formulaIdleJob?.cancel()
        formulaSession = FormulaSession(
            pageId = page.id,
            strokeIds = strokes.map { it.id }.toMutableSet(),
            bounds = bounds,
            lastStrokeAt = System.currentTimeMillis()
        )
        pendingFormulaCandidateId = null
        _state.update {
            it.copy(
                formulaAssist = it.formulaAssist.copy(
                    enabled = true,
                    status = FormulaAssistStatus.COLLECTING,
                    ghost = null,
                    notice = notice
                )
            )
        }
        if (notice == null) emitFormulaCandidate(force = true)
    }

    fun dismissFormulaGhost() {
        _state.value.formulaAssist.ghost?.let { ghost ->
            sampleRecorder?.recordDecision(ghost.sampleId, approved = false, latex = null)
        }
        formulaIdleJob?.cancel()
        formulaSession = null
        pendingFormulaCandidateId = null
        _state.update {
            it.copy(
                formulaAssist = it.formulaAssist.copy(
                    status = FormulaAssistStatus.IDLE,
                    ghost = null,
                    notice = null,
                    editingGhost = false
                )
            )
        }
    }

    fun editFormulaGhost() {
        val current = _state.value
        val ghost = current.formulaAssist.ghost ?: return
        if (ghost.pageId != current.page?.id) return
        _state.update {
            it.copy(formulaAssist = it.formulaAssist.copy(editingGhost = true))
        }
    }

    fun cancelFormulaGhostEdit() {
        _state.update {
            if (!it.formulaAssist.editingGhost) {
                it
            } else {
                it.copy(formulaAssist = it.formulaAssist.copy(editingGhost = false))
            }
        }
    }

    fun resizeFormulaGhost(width: Float) {
        val page = _state.value.page ?: return
        val ghost = _state.value.formulaAssist.ghost ?: return
        val aspect = ghost.svgWidth / ghost.svgHeight
        val targetWidth = width.coerceIn(
            FORMULA_MIN_GHOST_WIDTH_PT,
            page.spec.widthPt.coerceAtLeast(FORMULA_MIN_GHOST_WIDTH_PT)
        )
        val targetHeight = (targetWidth / aspect).coerceAtMost(page.spec.heightPt)
        val left = (ghost.x + ghost.width / 2f - targetWidth / 2f)
            .coerceIn(0f, (page.spec.widthPt - targetWidth).coerceAtLeast(0f))
        val top = (ghost.y + ghost.height / 2f - targetHeight / 2f)
            .coerceIn(0f, (page.spec.heightPt - targetHeight).coerceAtLeast(0f))
        _state.update {
            it.copy(
                formulaAssist = it.formulaAssist.copy(
                    ghost = ghost.copy(
                        x = left,
                        y = top,
                        width = targetWidth,
                        height = targetHeight
                    )
                )
            )
        }
    }

    fun approveFormulaGhost() = approveFormulaGhostInternal(null)

    fun approveFormulaGhost(draft: MathBlockDraft) = approveFormulaGhostInternal(draft)

    @Suppress("LongMethod", "ReturnCount")
    private fun approveFormulaGhostInternal(draft: MathBlockDraft?) {
        val page = _state.value.page ?: return
        val ghost = _state.value.formulaAssist.ghost ?: return
        if (ghost.pageId != page.id) return
        val finalLatex = draft?.latex ?: ghost.latex
        val finalSvg = draft?.svg ?: ghost.svg
        val finalSvgWidth = draft?.svgWidth ?: ghost.svgWidth
        val finalSvgHeight = draft?.svgHeight ?: ghost.svgHeight
        val placement = if (draft == null) {
            GhostPlacement(ghost.x, ghost.y, ghost.width, ghost.height)
        } else {
            fitDraftInsideGhost(draft, ghost, page) ?: return
        }
        val block = NewMathBlock(
            x = placement.x,
            y = placement.y,
            width = placement.width,
            height = placement.height,
            latex = finalLatex,
            svg = finalSvg,
            svgWidth = finalSvgWidth,
            svgHeight = finalSvgHeight
        )
        viewModelScope.launch {
            runCatching {
                repository.replaceInkStrokesWithMath(page.id, ghost.strokeIds, block)
            }.onSuccess { saved ->
                val removed = page.inkStrokes.filter { it.id in ghost.strokeIds }
                _state.update { current ->
                    if (current.page?.id != page.id) return@update current
                    current.copy(
                        page = current.page.copy(
                            inkStrokes = current.page.inkStrokes.filterNot {
                                it.id in ghost.strokeIds
                            },
                            mathBlocks = current.page.mathBlocks + saved,
                            hiddenInkStrokes = (
                                current.page.hiddenInkStrokes +
                                    page.inkStrokes.filter { it.id in ghost.strokeIds }
                                ).distinctBy { it.id }.sortedBy { it.z }
                        ),
                        inkHistoryRevision = current.inkHistoryRevision + 1,
                        formulaAssist = current.formulaAssist.copy(
                            status = FormulaAssistStatus.IDLE,
                            ghost = null,
                            notice = null,
                            editingGhost = false
                        ),
                        error = null
                    )
                }
                historyMutex.withLock {
                    if (_state.value.page?.id == page.id) {
                        history.record(PageEdit.FormulaApproval(removed, saved))
                        syncHistoryState()
                    }
                }
                sampleRecorder?.recordDecision(
                    ghost.sampleId,
                    approved = true,
                    latex = finalLatex
                )
                formulaSession = null
                pendingFormulaCandidateId = null
                invalidateThumbnail(page.id)
                presentation.notifyContentChanged()
            }.onFailure { error ->
                logger.error("Failed to replace formula ink", error)
                _state.update { it.copy(error = EditorError.SAVE_FAILED) }
            }
        }
    }

    @Suppress("ReturnCount")
    internal fun isFormulaCandidateCurrent(candidateId: Long): Boolean = pendingFormulaCandidateId == candidateId

    internal fun recordFormulaSample(bitmap: android.graphics.Bitmap, latex: String): String? =
        sampleRecorder?.recordCandidate(bitmap, latex)

    @Suppress("ReturnCount")
    internal fun onFormulaRecognitionResult(
        candidateId: Long,
        latex: String,
        svg: String,
        svgWidth: Float,
        svgHeight: Float,
        sampleId: String?
    ) {
        if (pendingFormulaCandidateId != candidateId) return
        val session = formulaSession ?: return
        val current = _state.value
        if (current.page?.id != session.pageId) return
        val candidate = FormulaCandidate(
            id = candidateId,
            pageId = session.pageId,
            strokeIds = session.strokeIds.toSet(),
            bounds = session.bounds
        )
        val ghost = fitGhost(candidate, latex, svg, svgWidth, svgHeight, sampleId)
        pendingFormulaCandidateId = null
        _state.update {
            it.copy(
                formulaAssist = it.formulaAssist.copy(
                    status = FormulaAssistStatus.GHOST,
                    ghost = ghost,
                    notice = null,
                    editingGhost = false
                )
            )
        }
    }

    internal fun onFormulaRecognitionFailed(candidateId: Long, notice: FormulaAssistNotice) {
        if (pendingFormulaCandidateId != candidateId) return
        pendingFormulaCandidateId = null
        formulaSession = null
        _state.update {
            it.copy(
                formulaAssist = it.formulaAssist.copy(
                    status = FormulaAssistStatus.IDLE,
                    ghost = null,
                    notice = notice,
                    editingGhost = false
                )
            )
        }
    }

    @Suppress("ComplexCondition", "LongMethod", "ReturnCount")
    private fun addFormulaStrokes(page: Page, strokes: List<InkStroke>) {
        val current = _state.value
        if (!current.formulaAssist.enabled || current.tool != DrawingTool.PEN) return
        val penStrokes = strokes.filter { it.brush.family == BrushFamilyId.PRESSURE_PEN }
        if (penStrokes.isEmpty()) return
        val bounds = FormulaCandidateRasterizer.boundsFor(penStrokes, page) ?: return
        val now = System.currentTimeMillis()
        val ghost = current.formulaAssist.ghost
        var session = formulaSession
        if (ghost != null) {
            if (ghost.pageId == page.id &&
                ghost.bounds.intersects(bounds, FORMULA_MERGE_MARGIN_PT)
            ) {
                session = FormulaSession(
                    pageId = page.id,
                    strokeIds = ghost.strokeIds.toMutableSet(),
                    bounds = ghost.bounds,
                    lastStrokeAt = now
                )
            } else {
                _state.update {
                    it.copy(
                        formulaAssist = it.formulaAssist.copy(
                            status = FormulaAssistStatus.IDLE,
                            ghost = null
                        )
                    )
                }
                session = null
            }
        }
        if (session == null || session.pageId != page.id) {
            session = FormulaSession(
                pageId = page.id,
                strokeIds = mutableSetOf(),
                bounds = bounds,
                lastStrokeAt = now
            )
        } else if (!session.bounds.intersects(bounds, FORMULA_MERGE_MARGIN_PT)) {
            session = FormulaSession(
                pageId = page.id,
                strokeIds = mutableSetOf(),
                bounds = bounds,
                lastStrokeAt = now
            )
        } else {
            session.bounds = session.bounds.union(bounds)
        }
        penStrokes.forEach { session.strokeIds += it.id }
        session.lastStrokeAt = now
        formulaSession = session
        pendingFormulaCandidateId = null
        _state.update {
            it.copy(
                formulaAssist = it.formulaAssist.copy(
                    status = FormulaAssistStatus.COLLECTING,
                    ghost = null
                )
            )
        }
        formulaIdleJob?.cancel()
        formulaIdleJob = viewModelScope.launch {
            delay(FORMULA_IDLE_MS)
            emitFormulaCandidate()
        }
    }

    @Suppress("ReturnCount")
    private fun emitFormulaCandidate(force: Boolean = false) {
        val session = formulaSession ?: return
        val current = _state.value
        val page = current.page ?: return
        if (!force && (!current.formulaAssist.enabled || current.tool != DrawingTool.PEN)) return
        if (page.id != session.pageId) return
        if (!force && session.strokeIds.size > FORMULA_MAX_STROKES) {
            formulaSession = null
            return
        }
        if (!force) {
            val maxWidth = page.spec.widthPt * FORMULA_MAX_PAGE_FRACTION
            val maxHeight = page.spec.heightPt * FORMULA_MAX_PAGE_FRACTION
            val tooSmall = session.bounds.width < FORMULA_MIN_WIDTH_PT ||
                session.bounds.height < FORMULA_MIN_HEIGHT_PT
            val tooLarge = session.bounds.width > maxWidth ||
                session.bounds.height > maxHeight
            if (tooSmall || tooLarge) {
                formulaSession = null
                return
            }
        }
        val id = ++formulaCandidateCounter
        pendingFormulaCandidateId = id
        _state.update {
            it.copy(
                formulaAssist = it.formulaAssist.copy(
                    status = FormulaAssistStatus.RECOGNIZING,
                    notice = null
                )
            )
        }
        _formulaCandidates.tryEmit(
            FormulaCandidate(
                id = id,
                pageId = session.pageId,
                strokeIds = session.strokeIds.toSet(),
                bounds = session.bounds
            )
        )
    }

    fun eraseStrokes(encodedInputs: List<ByteArray>) {
        dismissFormulaGhost()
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
                    if (current.page?.id == page.id) {
                        current.copy(
                            page = current.page.copy(
                                inkStrokes = current.page.inkStrokes.filterNot { it.id in ids }
                            ),
                            error = null
                        )
                    } else {
                        current
                    }
                }
                historyMutex.withLock {
                    if (_state.value.page?.id == page.id) {
                        history.record(PageEdit.Ink(StrokeEdit.Removed(removed)))
                        syncHistoryState()
                    }
                }
                invalidateThumbnail(page.id)
                presentation.notifyContentChanged()
            }.onFailure { error ->
                logger.error("Failed to erase ink strokes", error)
                _state.update { it.copy(error = EditorError.ERASE_FAILED) }
            }
        }
    }

    fun moveStrokes(translatedInputs: Map<ItemId, ByteArray>) = transformStrokes(translatedInputs)

    fun rotateStrokes(rotatedInputs: Map<ItemId, ByteArray>) = transformStrokes(rotatedInputs)

    private fun transformStrokes(transformedInputs: Map<ItemId, ByteArray>) {
        dismissFormulaGhost()
        val page = _state.value.page
        if (page == null || transformedInputs.isEmpty()) return
        val before = page.inkStrokes.filter { it.id in transformedInputs }
        if (before.isEmpty()) return
        val after = before.map { stroke ->
            stroke.copy(input = transformedInputs.getValue(stroke.id))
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
                            history.record(PageEdit.Ink(StrokeEdit.Transformed(before, after)))
                            syncHistoryState()
                        }
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure { error ->
                    logger.error("Failed to transform strokes", error)
                    _state.update { it.copy(error = EditorError.HISTORY_FAILED) }
                }
        }
    }

    fun undo() = applyHistory(undo = true)

    fun redo() = applyHistory(undo = false)

    private fun applyHistory(undo: Boolean) {
        dismissFormulaGhost()
        val page = _state.value.page ?: return
        viewModelScope.launch {
            historyMutex.withLock {
                if (_state.value.page?.id != page.id) {
                    syncHistoryState()
                    return@withLock
                }
                val edit = if (undo) history.takeUndo() else history.takeRedo()
                if (edit == null) {
                    syncHistoryState()
                    return@withLock
                }
                runCatching {
                    pageEditApplier.apply(page.id, edit, undo, _state.value.page)
                }
                    .onSuccess {
                        if (_state.value.page?.id == page.id) {
                            _state.update { current ->
                                val currentPage = current.page ?: return@update current
                                current.copy(
                                    page = pageEditApplier.applyToPage(currentPage, edit, undo),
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
        persistMathUpdate(
            page = page,
            before = block,
            after = block.copy(
                x = x,
                y = y,
                width = width,
                height = height,
                latex = draft.latex,
                svg = draft.svg,
                svgWidth = draft.svgWidth,
                svgHeight = draft.svgHeight
            )
        )
    }

    @Suppress("ReturnCount")
    fun updateReRecognizedMathBlock(block: MathBlock, draft: MathBlockDraft) {
        val page = _state.value.page ?: return
        if (!draft.hasUsableViewport()) return
        val scale = minOf(
            block.width / draft.svgWidth,
            block.height / draft.svgHeight
        )
        if (!scale.isFinite() || scale <= 0f) return
        val width = draft.svgWidth * scale
        val height = draft.svgHeight * scale
        val centerX = block.x + block.width / 2f
        val centerY = block.y + block.height / 2f
        val x = (centerX - width / 2f)
            .coerceIn(0f, (page.spec.widthPt - width).coerceAtLeast(0f))
        val y = (centerY - height / 2f)
            .coerceIn(0f, (page.spec.heightPt - height).coerceAtLeast(0f))
        persistMathUpdate(
            page = page,
            before = block,
            after = block.copy(
                x = x,
                y = y,
                width = width,
                height = height,
                latex = draft.latex,
                svg = draft.svg,
                svgWidth = draft.svgWidth,
                svgHeight = draft.svgHeight
            )
        )
    }

    private fun persistMathUpdate(page: Page, before: MathBlock, after: MathBlock) {
        if (before == after) return
        viewModelScope.launch {
            runCatching { repository.updateMathBlock(page.id, after) }
                .onSuccess {
                    _state.update { current ->
                        if (current.page?.id != page.id) return@update current
                        current.copy(
                            page = current.page.copy(
                                mathBlocks = current.page.mathBlocks.map {
                                    if (it.id == after.id) after else it
                                }
                            ),
                            inkHistoryRevision = current.inkHistoryRevision + 1,
                            error = null
                        )
                    }
                    historyMutex.withLock {
                        if (_state.value.page?.id == page.id) {
                            history.record(PageEdit.MathUpdated(before, after))
                            syncHistoryState()
                        }
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure { error ->
                    logger.error("Failed to update formula", error)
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
        val sources = formulaSourceStrokes(page, block)
        val transformed = sources.map { stroke ->
            stroke.copy(
                input = translateEncodedInput(
                    stroke.input,
                    moved.x - block.x,
                    moved.y - block.y
                ) ?: stroke.input
            )
        }
        applyFormulaTransform(page, block, moved, sources, transformed)
        viewModelScope.launch {
            runCatching {
                repository.updateMathBlockWithSource(page.id, moved, transformed)
            }.onSuccess {
                historyMutex.withLock {
                    if (_state.value.page?.id == page.id) {
                        history.record(
                            PageEdit.FormulaTransformed(block, moved, sources, transformed)
                        )
                        syncHistoryState()
                    }
                }
                invalidateThumbnail(page.id)
                presentation.notifyContentChanged()
            }.onFailure { error ->
                logger.error("Failed to move formula", error)
                applyFormulaTransform(page, moved, block, transformed, sources)
                _state.update { it.copy(error = EditorError.SAVE_FAILED) }
            }
        }
    }

    fun resizeMathBlock(blockId: ItemId, x: Float, y: Float, width: Float, height: Float) {
        val page = _state.value.page ?: return
        val block = page.mathBlocks.firstOrNull { it.id == blockId } ?: return
        val newWidth = width.coerceIn(MATH_MIN_BLOCK_WIDTH_PT, page.spec.widthPt)
        val newHeight = height.coerceIn(MATH_MIN_BLOCK_HEIGHT_PT, page.spec.heightPt)
        val resized = block.copy(
            x = x.coerceIn(0f, (page.spec.widthPt - newWidth).coerceAtLeast(0f)),
            y = y.coerceIn(0f, (page.spec.heightPt - newHeight).coerceAtLeast(0f)),
            width = newWidth,
            height = newHeight
        )
        val scaleX = resized.width / block.width
        val scaleY = resized.height / block.height
        val oldCenterX = block.x + block.width / 2f
        val oldCenterY = block.y + block.height / 2f
        val newCenterX = resized.x + resized.width / 2f
        val newCenterY = resized.y + resized.height / 2f
        val sources = formulaSourceStrokes(page, block)
        val transformed = sources.map { stroke ->
            stroke.copy(
                input = transformEncodedInputAroundRotatedCenter(
                    input = stroke.input,
                    centerX = oldCenterX,
                    centerY = oldCenterY,
                    rotationDegrees = block.rotationDegrees,
                    scaleX = scaleX,
                    scaleY = scaleY,
                    newCenterX = newCenterX,
                    newCenterY = newCenterY
                ) ?: stroke.input
            )
        }
        applyFormulaTransform(page, block, resized, sources, transformed)
        viewModelScope.launch {
            runCatching {
                repository.updateMathBlockWithSource(page.id, resized, transformed)
            }.onSuccess {
                historyMutex.withLock {
                    if (_state.value.page?.id == page.id) {
                        history.record(
                            PageEdit.FormulaTransformed(block, resized, sources, transformed)
                        )
                        syncHistoryState()
                    }
                }
                invalidateThumbnail(page.id)
                presentation.notifyContentChanged()
            }.onFailure { error ->
                logger.error("Failed to resize formula", error)
                applyFormulaTransform(page, resized, block, transformed, sources)
                _state.update { it.copy(error = EditorError.SAVE_FAILED) }
            }
        }
    }

    @Suppress("ReturnCount")
    fun rotateMathBlock(blockId: ItemId, degrees: Float) {
        val page = _state.value.page ?: return
        val block = page.mathBlocks.firstOrNull { it.id == blockId } ?: return
        val normalized = ((degrees % FULL_ROTATION_DEGREES) + FULL_ROTATION_DEGREES) %
            FULL_ROTATION_DEGREES
        if (normalized == block.rotationDegrees) return
        val rotated = block.copy(rotationDegrees = normalized)
        val centerX = block.x + block.width / 2f
        val centerY = block.y + block.height / 2f
        val sources = formulaSourceStrokes(page, block)
        val transformed = sources.map { stroke ->
            stroke.copy(
                input = rotateEncodedInput(
                    stroke.input,
                    centerX,
                    centerY,
                    normalized - block.rotationDegrees
                ) ?: stroke.input
            )
        }
        applyFormulaTransform(page, block, rotated, sources, transformed)
        viewModelScope.launch {
            runCatching {
                repository.updateMathBlockWithSource(page.id, rotated, transformed)
            }.onSuccess {
                historyMutex.withLock {
                    if (_state.value.page?.id == page.id) {
                        history.record(
                            PageEdit.FormulaTransformed(block, rotated, sources, transformed)
                        )
                        syncHistoryState()
                    }
                }
                invalidateThumbnail(page.id)
                presentation.notifyContentChanged()
            }.onFailure { error ->
                logger.error("Failed to rotate formula", error)
                applyFormulaTransform(page, rotated, block, transformed, sources)
                _state.update { it.copy(error = EditorError.SAVE_FAILED) }
            }
        }
    }

    private fun applyFormulaTransform(
        page: Page,
        from: MathBlock,
        to: MathBlock,
        fromStrokes: List<InkStroke>,
        toStrokes: List<InkStroke>
    ) {
        val fromIds = fromStrokes.map { it.id }.toSet()
        val replacement = toStrokes.associateBy { it.id }
        _state.update { current ->
            if (current.page?.id != page.id) return@update current
            current.copy(
                page = current.page.copy(
                    mathBlocks = current.page.mathBlocks.map {
                        if (it.id == from.id) to else it
                    },
                    hiddenInkStrokes = current.page.hiddenInkStrokes.map {
                        if (it.id in fromIds) replacement[it.id] ?: it else it
                    },
                    inkStrokes = current.page.inkStrokes.map {
                        if (it.id in fromIds) replacement[it.id] ?: it else it
                    }
                ),
                inkHistoryRevision = current.inkHistoryRevision + 1
            )
        }
    }

    fun deleteMathBlocks(ids: Set<ItemId>) {
        val page = _state.value.page ?: return
        page.mathBlocks.filter { it.id in ids }.forEach(::deleteMathBlock)
    }

    @Suppress("LongMethod")
    fun deleteMathBlock(block: MathBlock) {
        val page = _state.value.page ?: return
        val sources = formulaSourceStrokes(page, block)
        viewModelScope.launch {
            runCatching { repository.deleteMathBlock(page.id, block.id) }
                .onSuccess {
                    val refreshed = repository.getPage(page.id)
                    _state.update { current ->
                        if (current.page?.id != page.id) return@update current
                        current.copy(
                            page = refreshed ?: current.page.copy(
                                mathBlocks = current.page.mathBlocks.filterNot {
                                    it.id == block.id
                                }
                            ),
                            inkHistoryRevision = current.inkHistoryRevision + 1,
                            error = null
                        )
                    }
                    historyMutex.withLock {
                        if (_state.value.page?.id == page.id) {
                            history.record(PageEdit.FormulaRemoved(block, sources))
                            syncHistoryState()
                        }
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure {
                    _state.update { it.copy(error = EditorError.SAVE_FAILED) }
                }
        }
    }

    fun deleteFormulaWithSource(block: MathBlock) {
        val page = _state.value.page ?: return
        val sources = formulaSourceStrokes(page, block)
        val sourceIds = sources.map { it.id }.toSet()
        viewModelScope.launch {
            runCatching {
                repository.deleteDerivedMathWithSource(page.id, block.id, sourceIds)
            }.onSuccess {
                _state.update { current ->
                    if (current.page?.id != page.id) return@update current
                    current.copy(
                        page = current.page.copy(
                            inkStrokes = current.page.inkStrokes.filterNot {
                                it.id in sourceIds
                            },
                            mathBlocks = current.page.mathBlocks.filterNot {
                                it.id == block.id
                            },
                            hiddenInkStrokes = current.page.hiddenInkStrokes.filterNot {
                                it.id in sourceIds
                            }
                        ),
                        inkHistoryRevision = current.inkHistoryRevision + 1,
                        error = null
                    )
                }
                historyMutex.withLock {
                    if (_state.value.page?.id == page.id) {
                        history.record(PageEdit.FormulaDeletedWithSource(block, sources))
                        syncHistoryState()
                    }
                }
                invalidateThumbnail(page.id)
                presentation.notifyContentChanged()
            }.onFailure { error ->
                logger.error("Failed to delete formula with source", error)
                _state.update { it.copy(error = EditorError.SAVE_FAILED) }
            }
        }
    }

    fun requestKernelOperation(block: MathBlock, operation: KernelOperation) {
        requestKernelOperation(block, operation, targetResultId = null)
    }

    @Suppress("ReturnCount")
    fun recomputeKernelResult(block: MathBlock) {
        val sourceId = block.sourceMathId ?: return
        val operation = kernelOperationFromName(block.kernelOperation) ?: return
        val page = _state.value.page ?: return
        val source = page.mathBlocks.firstOrNull { it.id == sourceId }
        if (source == null) {
            _state.update { it.copy(error = EditorError.KERNEL_FAILED) }
            return
        }
        requestKernelOperation(source, operation, targetResultId = block.id)
    }

    @Suppress("LongMethod", "ReturnCount")
    private fun requestKernelOperation(source: MathBlock, operation: KernelOperation, targetResultId: ItemId?) {
        val page = _state.value.page ?: return
        if (_state.value.kernelOperationRunning) return
        val service = kernelService
        viewModelScope.launch {
            _state.update { it.copy(kernelOperationRunning = true, error = null) }
            val settings = runCatching { settingsRepository?.currentKernelSettings() }
                .getOrNull() ?: KernelSettings()
            if (service == null || !settings.active) {
                _state.update {
                    it.copy(
                        kernelOperationRunning = false,
                        error = EditorError.KERNEL_UNAVAILABLE
                    )
                }
                return@launch
            }
            val requestId = "kernel-${operation.name.lowercase()}-${++kernelRequestCounter}"
            val result = runCatching {
                service.execute(
                    KernelRequest(
                        id = requestId,
                        operation = operation,
                        latex = source.latex,
                        variable = detectKernelVariable(source.latex)
                    ),
                    settings
                )
            }.getOrElse { error ->
                KernelResult.Failure(
                    requestId,
                    KernelError(
                        KernelErrorKind.INTERNAL,
                        error.message ?: "Kernel execution failed"
                    )
                )
            }
            if (_state.value.page?.id != page.id) {
                _state.update { it.copy(kernelOperationRunning = false) }
                return@launch
            }
            when (result) {
                is KernelResult.Success -> {
                    val latex = result.latex?.takeIf { it.isNotBlank() }
                        ?: result.numeric?.toString()
                    if (latex.isNullOrBlank()) {
                        _state.update {
                            it.copy(
                                kernelOperationRunning = false,
                                error = EditorError.KERNEL_FAILED
                            )
                        }
                    } else {
                        _state.update { current ->
                            if (current.page?.id != page.id) return@update current
                            current.copy(
                                kernelOperationRunning = false,
                                pendingKernelResult = PendingKernelResult(
                                    id = ++kernelRequestCounter,
                                    pageId = page.id,
                                    sourceMathId = source.id,
                                    sourceRevision = source.latex,
                                    operation = operation,
                                    latex = latex,
                                    targetResultId = targetResultId
                                ),
                                error = null
                            )
                        }
                    }
                }

                is KernelResult.Failure -> _state.update {
                    it.copy(
                        kernelOperationRunning = false,
                        error = EditorError.KERNEL_FAILED
                    )
                }
            }
        }
    }

    @Suppress("LongMethod", "ReturnCount")
    fun requestKernelPlot(source: MathBlock, operation: KernelOperation, range: KernelPlotRange) {
        if (operation != KernelOperation.PLOT_2D && operation != KernelOperation.PLOT_3D) return
        val page = _state.value.page ?: return
        if (_state.value.kernelOperationRunning) return
        val service = kernelService
        viewModelScope.launch {
            _state.update { it.copy(kernelOperationRunning = true, error = null) }
            val settings = runCatching { settingsRepository?.currentKernelSettings() }
                .getOrNull() ?: KernelSettings()
            if (service == null || !settings.active) {
                _state.update {
                    it.copy(
                        kernelOperationRunning = false,
                        error = EditorError.KERNEL_UNAVAILABLE
                    )
                }
                return@launch
            }
            val requestId = "kernel-plot-${operation.name.lowercase()}-${++kernelRequestCounter}"
            val result = runCatching {
                service.execute(
                    KernelRequest(
                        id = requestId,
                        operation = operation,
                        latex = source.latex,
                        variable = detectKernelVariable(source.latex),
                        parameters = range.toParameters()
                    ),
                    settings
                )
            }.getOrElse { error ->
                KernelResult.Failure(
                    requestId,
                    KernelError(
                        KernelErrorKind.INTERNAL,
                        error.message ?: "Kernel plot execution failed"
                    )
                )
            }
            if (_state.value.page?.id != page.id) {
                _state.update { it.copy(kernelOperationRunning = false) }
                return@launch
            }
            when (result) {
                is KernelResult.Success -> {
                    val plot = result.plot
                    val newPlot = plot?.let { kernelPlot ->
                        runCatching {
                            KernelPlotConverter.newPlotBlock(kernelPlot, source, page)
                        }.getOrNull()
                    }
                    if (newPlot == null) {
                        _state.update {
                            it.copy(
                                kernelOperationRunning = false,
                                error = EditorError.KERNEL_FAILED
                            )
                        }
                    } else {
                        _state.update { it.copy(kernelOperationRunning = false, error = null) }
                        insertPlot(newPlot)
                    }
                }

                is KernelResult.Failure -> _state.update {
                    it.copy(
                        kernelOperationRunning = false,
                        error = EditorError.KERNEL_FAILED
                    )
                }
            }
        }
    }

    fun failKernelResult(pending: PendingKernelResult) {
        if (_state.value.pendingKernelResult?.id != pending.id) return
        _state.update {
            it.copy(
                pendingKernelResult = null,
                kernelOperationRunning = false,
                error = EditorError.KERNEL_FAILED
            )
        }
    }

    @Suppress("LongMethod", "ReturnCount")
    fun applyKernelResult(pending: PendingKernelResult, draft: MathBlockDraft) {
        val page = _state.value.page ?: return
        if (pending.pageId != page.id || _state.value.pendingKernelResult?.id != pending.id) return
        val source = page.mathBlocks.firstOrNull { it.id == pending.sourceMathId }
        if (source == null) {
            _state.update {
                it.copy(
                    pendingKernelResult = null,
                    kernelOperationRunning = false,
                    error = EditorError.KERNEL_FAILED
                )
            }
            return
        }
        val targetId = pending.targetResultId
        if (targetId != null) {
            val target = page.mathBlocks.firstOrNull { it.id == targetId }
            if (target == null) {
                _state.update {
                    it.copy(
                        pendingKernelResult = null,
                        kernelOperationRunning = false,
                        error = EditorError.KERNEL_FAILED
                    )
                }
                return
            }
            val updated = fitKernelResultInside(target, draft, source, page)
            if (updated == null) {
                _state.update {
                    it.copy(
                        pendingKernelResult = null,
                        kernelOperationRunning = false,
                        error = EditorError.KERNEL_FAILED
                    )
                }
                return
            }
            _state.update { it.copy(pendingKernelResult = null, error = null) }
            persistMathUpdate(page, target, updated)
            return
        }
        if (!draft.hasUsableViewport()) return
        val (width, height) = fittedMathSize(draft, page) ?: return
        val x = source.x.coerceIn(0f, (page.spec.widthPt - width).coerceAtLeast(0f))
        var y = source.y + source.height + KERNEL_RESULT_GAP_PT
        if (y + height > page.spec.heightPt) {
            y = (source.y - height - KERNEL_RESULT_GAP_PT)
                .takeIf { it >= 0f }
                ?: source.y.coerceIn(0f, (page.spec.heightPt - height).coerceAtLeast(0f))
        }
        val newBlock = NewMathBlock(
            x = x,
            y = y.coerceIn(0f, (page.spec.heightPt - height).coerceAtLeast(0f)),
            width = width,
            height = height,
            latex = draft.latex,
            svg = draft.svg,
            svgWidth = draft.svgWidth,
            svgHeight = draft.svgHeight,
            sourceMathId = source.id,
            sourceRevision = source.latex,
            kernelOperation = pending.operation.name
        )
        _state.update { it.copy(pendingKernelResult = null, error = null) }
        viewModelScope.launch {
            runCatching { repository.appendMathBlock(page.id, newBlock) }
                .onSuccess { saved ->
                    _state.update { current ->
                        if (current.page?.id != page.id) return@update current
                        current.copy(
                            page = current.page.copy(
                                mathBlocks = (current.page.mathBlocks + saved).sortedBy { it.z }
                            ),
                            inkHistoryRevision = current.inkHistoryRevision + 1,
                            error = null
                        )
                    }
                    historyMutex.withLock {
                        if (_state.value.page?.id == page.id) {
                            history.record(PageEdit.MathAdded(saved))
                            syncHistoryState()
                        }
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure { error ->
                    logger.error("Failed to insert kernel result", error)
                    _state.update { it.copy(error = EditorError.SAVE_FAILED) }
                }
        }
    }

    @Suppress("ReturnCount")
    private fun fitKernelResultInside(
        block: MathBlock,
        draft: MathBlockDraft,
        source: MathBlock,
        page: Page
    ): MathBlock? {
        if (!draft.hasUsableViewport()) return null
        val scale = minOf(
            block.width / draft.svgWidth,
            block.height / draft.svgHeight
        )
        if (!scale.isFinite() || scale <= 0f) return null
        val width = draft.svgWidth * scale
        val height = draft.svgHeight * scale
        val centerX = block.x + block.width / 2f
        val centerY = block.y + block.height / 2f
        val x = (centerX - width / 2f)
            .coerceIn(0f, (page.spec.widthPt - width).coerceAtLeast(0f))
        val y = (centerY - height / 2f)
            .coerceIn(0f, (page.spec.heightPt - height).coerceAtLeast(0f))
        return block.copy(
            x = x,
            y = y,
            width = width,
            height = height,
            latex = draft.latex,
            svg = draft.svg,
            svgWidth = draft.svgWidth,
            svgHeight = draft.svgHeight,
            sourceMathId = source.id,
            sourceRevision = source.latex,
            kernelOperation = block.kernelOperation
        )
    }

    fun moveImageBlock(imageId: ItemId, x: Float, y: Float) {
        val page = _state.value.page ?: return
        val image = page.images.firstOrNull { it.id == imageId } ?: return
        val moved = image.copy(
            x = x.coerceIn(0f, (page.spec.widthPt - image.width).coerceAtLeast(0f)),
            y = y.coerceIn(0f, (page.spec.heightPt - image.height).coerceAtLeast(0f))
        )
        transformImageBlock(page, image, moved)
    }

    fun resizeImageBlock(imageId: ItemId, x: Float, y: Float, width: Float, height: Float) {
        val page = _state.value.page ?: return
        val image = page.images.firstOrNull { it.id == imageId } ?: return
        val newWidth = width.coerceIn(IMAGE_MIN_WIDTH_PT, page.spec.widthPt)
        val newHeight = height.coerceIn(IMAGE_MIN_HEIGHT_PT, page.spec.heightPt)
        val resized = image.copy(
            x = x.coerceIn(0f, (page.spec.widthPt - newWidth).coerceAtLeast(0f)),
            y = y.coerceIn(0f, (page.spec.heightPt - newHeight).coerceAtLeast(0f)),
            width = newWidth,
            height = newHeight
        )
        transformImageBlock(page, image, resized)
    }

    @Suppress("ReturnCount")
    fun rotateImageBlock(imageId: ItemId, degrees: Float) {
        val page = _state.value.page ?: return
        val image = page.images.firstOrNull { it.id == imageId } ?: return
        val normalized = ((degrees % FULL_ROTATION_DEGREES) + FULL_ROTATION_DEGREES) %
            FULL_ROTATION_DEGREES
        if (normalized == image.rotationDegrees) return
        transformImageBlock(page, image, image.copy(rotationDegrees = normalized))
    }

    private fun transformImageBlock(page: Page, before: ImageBlock, after: ImageBlock) {
        _state.update { current ->
            if (current.page?.id != page.id) return@update current
            current.copy(
                page = current.page.copy(
                    images = current.page.images.map {
                        if (it.id == before.id) after else it
                    }
                )
            )
        }
        viewModelScope.launch {
            runCatching { repository.updateImageBlock(page.id, after) }
                .onSuccess {
                    historyMutex.withLock {
                        if (_state.value.page?.id == page.id) {
                            history.record(PageEdit.ImageUpdated(before, after))
                            syncHistoryState()
                        }
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure { error ->
                    logger.error("Failed to transform image", error)
                    _state.update { current ->
                        if (current.page?.id != page.id) return@update current
                        current.copy(
                            page = current.page.copy(
                                images = current.page.images.map {
                                    if (it.id == before.id) before else it
                                }
                            ),
                            error = EditorError.SAVE_FAILED
                        )
                    }
                }
        }
    }

    fun deleteImageBlock(image: ImageBlock) {
        val page = _state.value.page ?: return
        viewModelScope.launch {
            runCatching { repository.deleteImageBlock(page.id, image.id) }
                .onSuccess {
                    _state.update { current ->
                        if (current.page?.id != page.id) return@update current
                        current.copy(
                            page = current.page.copy(
                                images = current.page.images.filterNot { it.id == image.id }
                            ),
                            error = null
                        )
                    }
                    historyMutex.withLock {
                        if (_state.value.page?.id == page.id) {
                            history.record(PageEdit.ImageRemoved(image))
                            syncHistoryState()
                        }
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure { error ->
                    logger.error("Failed to delete image", error)
                    _state.update { it.copy(error = EditorError.SAVE_FAILED) }
                }
        }
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod", "ReturnCount", "ComplexCondition")
    internal fun duplicateSelection(selection: LassoSelection) {
        val page = _state.value.page ?: return
        if (selection.isEmpty) return
        val ink = selection.indices.mapNotNull { page.inkStrokes.getOrNull(it) }
            .filter { it.id !in page.lockedIds }
        val math = page.mathBlocks.filter {
            it.id in selection.mathIds && it.id !in page.lockedIds
        }
        val images = page.images.filter {
            it.id in selection.imageIds && it.id !in page.lockedIds
        }
        val shapes = page.shapes.filter {
            it.id in selection.shapeIds && it.id !in page.lockedIds
        }
        val plots = page.plots.filter {
            it.id in selection.plotIds && it.id !in page.lockedIds
        }
        if (ink.isEmpty() && math.isEmpty() && images.isEmpty() &&
            shapes.isEmpty() && plots.isEmpty()
        ) {
            return
        }
        val offset = OBJECT_DUPLICATE_OFFSET_PT
        viewModelScope.launch {
            runCatching {
                val addedInk = if (ink.isEmpty()) {
                    emptyList()
                } else {
                    repository.appendInkStrokes(
                        page.id,
                        ink.map { stroke ->
                            NewInkStroke(
                                input = translateEncodedInput(stroke.input, offset, offset)
                                    ?: stroke.input,
                                brush = stroke.brush
                            )
                        }
                    )
                }
                val addedMath = math.map { block ->
                    val saved = repository.appendMathBlock(
                        page.id,
                        NewMathBlock(
                            x = block.x + offset,
                            y = block.y + offset,
                            width = block.width,
                            height = block.height,
                            latex = block.latex,
                            svg = block.svg,
                            svgWidth = block.svgWidth,
                            svgHeight = block.svgHeight
                        )
                    )
                    if (block.rotationDegrees == 0f) {
                        saved
                    } else {
                        saved.copy(rotationDegrees = block.rotationDegrees).also {
                            repository.updateMathBlock(page.id, it)
                        }
                    }
                }
                val addedImages = images.map { image ->
                    repository.appendImageBlock(
                        page.id,
                        NewImageBlock(
                            x = image.x + offset,
                            y = image.y + offset,
                            width = image.width,
                            height = image.height,
                            png = image.png,
                            rotationDegrees = image.rotationDegrees
                        )
                    )
                }
                val addedShapes = shapes.map { shape ->
                    repository.appendGeometryShape(
                        page.id,
                        NewGeometryShape(
                            kind = shape.kind,
                            points = shape.points.map { point ->
                                ShapePoint(point.x + offset, point.y + offset)
                            },
                            style = shape.style,
                            text = shape.text,
                            rotationDegrees = shape.rotationDegrees
                        )
                    )
                }
                val addedPlots = plots.map { plot ->
                    repository.appendPlotBlock(
                        page.id,
                        NewPlotBlock(
                            x = plot.x + offset,
                            y = plot.y + offset,
                            width = plot.width,
                            height = plot.height,
                            spec = plot.spec,
                            style = plot.style,
                            sourceMathId = plot.sourceMathId,
                            sourceRevision = plot.sourceRevision
                        )
                    )
                }
                DuplicatedObjects(
                    ink = addedInk,
                    math = addedMath,
                    images = addedImages,
                    shapes = addedShapes,
                    plots = addedPlots
                )
            }.onSuccess { added ->
                _state.update { current ->
                    if (current.page?.id != page.id) return@update current
                    current.copy(
                        page = current.page.copy(
                            inkStrokes = (current.page.inkStrokes + added.ink).sortedBy { it.z },
                            mathBlocks = (current.page.mathBlocks + added.math).sortedBy { it.z },
                            images = (current.page.images + added.images).sortedBy { it.z },
                            shapes = (current.page.shapes + added.shapes).sortedBy { it.z },
                            plots = (current.page.plots + added.plots).sortedBy { it.z }
                        ),
                        inkHistoryRevision = current.inkHistoryRevision + 1,
                        error = null
                    )
                }
                val edits = buildList<PageEdit> {
                    if (added.ink.isNotEmpty()) {
                        add(PageEdit.Ink(StrokeEdit.Added(added.ink)))
                    }
                    added.math.forEach { add(PageEdit.MathAdded(it)) }
                    added.images.forEach { add(PageEdit.ImageAdded(it)) }
                    added.shapes.forEach { add(PageEdit.ShapeAdded(it)) }
                    added.plots.forEach { add(PageEdit.PlotAdded(it)) }
                }
                historyMutex.withLock {
                    if (_state.value.page?.id == page.id && edits.isNotEmpty()) {
                        history.record(
                            if (edits.size == 1) edits.single() else PageEdit.Composite(edits)
                        )
                        syncHistoryState()
                    }
                }
                invalidateThumbnail(page.id)
                presentation.notifyContentChanged()
            }.onFailure { error ->
                logger.error("Failed to duplicate selection", error)
                _state.update { it.copy(error = EditorError.SAVE_FAILED) }
            }
        }
    }

    internal fun setSelectionLocked(selection: LassoSelection, locked: Boolean) {
        val page = _state.value.page ?: return
        val ids = selectionObjectIds(page, selection)
        if (ids.isEmpty()) return
        val before = metadataSnapshot(page, ids)
        val after = before.mapValues { (_, meta) -> meta.copy(locked = locked) }
        applyMetadataChange(page, before, after)
    }

    internal fun hideSelection(selection: LassoSelection) {
        val page = _state.value.page ?: return
        val ids = selectionObjectIds(page, selection)
        if (ids.isEmpty()) return
        val before = metadataSnapshot(page, ids)
        val after = before.mapValues { (_, meta) -> meta.copy(hidden = true) }
        applyMetadataChange(page, before, after)
    }

    internal fun setSelectionOpacity(selection: LassoSelection, opacity: Float) {
        val page = _state.value.page ?: return
        val ids = selectionObjectIds(page, selection)
        if (ids.isEmpty()) return
        val clamped = opacity.coerceIn(0f, 1f)
        val before = metadataSnapshot(page, ids)
        val after = before.mapValues { (_, meta) -> meta.copy(opacity = clamped) }
        applyMetadataChange(page, before, after)
    }

    internal fun showHiddenObjects() {
        val page = _state.value.page ?: return
        if (page.hiddenIds.isEmpty()) return
        val before = metadataSnapshot(page, page.hiddenIds)
        val after = before.mapValues { (_, meta) -> meta.copy(hidden = false) }
        applyMetadataChange(page, before, after)
    }

    private fun metadataSnapshot(page: Page, ids: Set<ItemId>): Map<ItemId, PageObjectMetadata> =
        ids.associateWith { id ->
            PageObjectMetadata(
                locked = id in page.lockedIds,
                hidden = id in page.hiddenIds,
                opacity = page.opacities[id] ?: 1f
            )
        }

    private fun applyMetadataChange(
        page: Page,
        before: Map<ItemId, PageObjectMetadata>,
        after: Map<ItemId, PageObjectMetadata>
    ) {
        _state.update { current ->
            if (current.page?.id != page.id) return@update current
            current.copy(
                page = current.page.withMetadata(after),
                inkHistoryRevision = current.inkHistoryRevision + 1,
                error = null
            )
        }
        viewModelScope.launch {
            runCatching { repository.updatePageObjectMetadata(page.id, after) }
                .onSuccess {
                    historyMutex.withLock {
                        if (_state.value.page?.id == page.id) {
                            history.record(PageEdit.MetadataChanged(before, after))
                            syncHistoryState()
                        }
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure { error ->
                    logger.error("Failed to update object metadata", error)
                    _state.update { current ->
                        if (current.page?.id != page.id) return@update current
                        current.copy(
                            page = current.page.withMetadata(before),
                            error = EditorError.SAVE_FAILED
                        )
                    }
                }
        }
    }

    private fun Page.withMetadata(metadata: Map<ItemId, PageObjectMetadata>): Page {
        val locked = lockedIds.toMutableSet()
        val hidden = hiddenIds.toMutableSet()
        val opacity = opacities.toMutableMap()
        metadata.forEach { (id, meta) ->
            if (meta.locked) locked += id else locked -= id
            if (meta.hidden) hidden += id else hidden -= id
            if (meta.opacity < 1f) opacity[id] = meta.opacity else opacity.remove(id)
        }
        return copy(lockedIds = locked, hiddenIds = hidden, opacities = opacity)
    }

    internal fun scaleSelection(selection: LassoSelection, scale: Float) {
        transformSelection(selection, dx = 0f, dy = 0f, degrees = 0f, scale = scale)
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod", "ReturnCount", "ComplexCondition")
    internal fun transformSelection(
        selection: LassoSelection,
        dx: Float,
        dy: Float,
        degrees: Float,
        scale: Float = 1f
    ) {
        if (selection.isEmpty ||
            (dx == 0f && dy == 0f && degrees == 0f && scale == 1f)
        ) {
            return
        }
        val page = _state.value.page ?: return
        val centerX = selection.bounds.centerX
        val centerY = selection.bounds.centerY
        val clampedDx = if (degrees == 0f && scale == 1f) {
            dx.coerceIn(-selection.bounds.left, page.spec.widthPt - selection.bounds.right)
        } else {
            dx
        }
        val clampedDy = if (degrees == 0f && scale == 1f) {
            dy.coerceIn(-selection.bounds.top, page.spec.heightPt - selection.bounds.bottom)
        } else {
            dy
        }
        val transform = PageObjectTransform(clampedDx, clampedDy, degrees, scale)
        val pivot = ShapePoint(centerX, centerY)

        val inkBefore = selection.indices.mapNotNull { page.inkStrokes.getOrNull(it) }
            .filter { it.id !in page.lockedIds }
        val inkAfter = inkBefore.map { stroke ->
            stroke.copy(
                input = transformEncodedInputAroundPoint(
                    stroke.input,
                    centerX,
                    centerY,
                    degrees,
                    clampedDx,
                    clampedDy,
                    scale
                ) ?: stroke.input
            )
        }
        val mathBefore = page.mathBlocks.filter {
            it.id in selection.mathIds && it.id !in page.lockedIds
        }
        val mathTransforms = mathBefore.map { block ->
            val sourcesBefore = formulaSourceStrokes(page, block)
            val after = PageObjectAdapters.envelope(block)
                .transformed(transform, pivot)
                .mathPayload()
            val sourcesAfter = sourcesBefore.map { stroke ->
                stroke.copy(
                    input = transformEncodedInputAroundPoint(
                        stroke.input,
                        centerX,
                        centerY,
                        degrees,
                        clampedDx,
                        clampedDy,
                        scale
                    ) ?: stroke.input
                )
            }
            MathTransform(before = block, after = after, sourcesBefore = sourcesBefore, sourcesAfter = sourcesAfter)
        }
        val imagesBefore = page.images.filter {
            it.id in selection.imageIds && it.id !in page.lockedIds
        }
        val imagesAfter = imagesBefore.map { image ->
            PageObjectAdapters.envelope(image)
                .transformed(transform, pivot)
                .imagePayload()
        }
        val plotsBefore = page.plots.filter {
            it.id in selection.plotIds && it.id !in page.lockedIds
        }
        val plotsAfter = plotsBefore.map { plot ->
            PageObjectAdapters.envelope(plot)
                .transformed(transform, pivot)
                .plotPayload()
        }
        val shapesBefore = page.shapes.filter {
            it.id in selection.shapeIds && it.id !in page.lockedIds
        }
        val shapesAfter = shapesBefore.map { shape ->
            PageObjectAdapters.transformShape(shape, transform, pivot)
        }

        if (inkBefore.isEmpty() && mathBefore.isEmpty() && imagesBefore.isEmpty() &&
            plotsBefore.isEmpty() && shapesBefore.isEmpty()
        ) {
            return
        }
        _state.update { current ->
            if (current.page?.id != page.id) return@update current
            current.copy(
                page = current.page.copy(
                    inkStrokes = current.page.inkStrokes.map { stroke ->
                        inkAfter.firstOrNull { it.id == stroke.id } ?: stroke
                    },
                    mathBlocks = current.page.mathBlocks.map { block ->
                        mathTransforms.firstOrNull { it.before.id == block.id }?.after ?: block
                    },
                    images = current.page.images.map { image ->
                        imagesAfter.firstOrNull { it.id == image.id } ?: image
                    },
                    shapes = current.page.shapes.map { shape ->
                        shapesAfter.firstOrNull { it.id == shape.id } ?: shape
                    },
                    plots = current.page.plots.map { plot ->
                        plotsAfter.firstOrNull { it.id == plot.id } ?: plot
                    },
                    hiddenInkStrokes = current.page.hiddenInkStrokes.map { stroke ->
                        mathTransforms.flatMap { it.sourcesAfter }
                            .firstOrNull { it.id == stroke.id } ?: stroke
                    }
                ),
                inkHistoryRevision = current.inkHistoryRevision + 1
            )
        }

        val edits = buildList<PageEdit> {
            if (inkBefore.isNotEmpty()) add(PageEdit.Ink(StrokeEdit.Transformed(inkBefore, inkAfter)))
            mathTransforms.forEach {
                add(PageEdit.FormulaTransformed(it.before, it.after, it.sourcesBefore, it.sourcesAfter))
            }
            imagesBefore.forEachIndexed { index, image ->
                add(PageEdit.ImageUpdated(image, imagesAfter[index]))
            }
            shapesBefore.forEachIndexed { index, shape ->
                add(PageEdit.ShapeUpdated(shape, shapesAfter[index]))
            }
            plotsBefore.forEachIndexed { index, plot ->
                add(PageEdit.PlotUpdated(plot, plotsAfter[index]))
            }
        }
        val historyEdit = when {
            edits.isEmpty() -> return
            edits.size == 1 -> edits.single()
            else -> PageEdit.Composite(edits)
        }

        viewModelScope.launch {
            runCatching {
                repository.updatePageObjects(
                    page.id,
                    PageObjectUpdates(
                        inkStrokes = inkAfter,
                        sourceStrokes = mathTransforms.flatMap { it.sourcesAfter },
                        mathBlocks = mathTransforms.map { it.after },
                        images = imagesAfter,
                        shapes = shapesAfter,
                        plots = plotsAfter
                    )
                )
            }.onSuccess {
                historyMutex.withLock {
                    if (_state.value.page?.id == page.id) {
                        history.record(historyEdit)
                        syncHistoryState()
                    }
                }
                invalidateThumbnail(page.id)
                presentation.notifyContentChanged()
            }.onFailure { error ->
                logger.error("Failed to transform selection", error)
                _state.update { current ->
                    if (current.page?.id != page.id) return@update current
                    current.copy(page = page, error = EditorError.SAVE_FAILED)
                }
            }
        }
    }

    @Suppress("LongMethod", "CyclomaticComplexMethod")
    internal fun deleteSelection(selection: LassoSelection) {
        if (selection.isEmpty) return
        val page = _state.value.page ?: return
        val ink = selection.indices.mapNotNull { page.inkStrokes.getOrNull(it) }
            .filter { it.id !in page.lockedIds }
        val math = page.mathBlocks.filter {
            it.id in selection.mathIds && it.id !in page.lockedIds
        }
        val images = page.images.filter {
            it.id in selection.imageIds && it.id !in page.lockedIds
        }
        val shapes = page.shapes.filter {
            it.id in selection.shapeIds && it.id !in page.lockedIds
        }
        val plots = page.plots.filter {
            it.id in selection.plotIds && it.id !in page.lockedIds
        }
        viewModelScope.launch {
            runCatching {
                if (ink.isNotEmpty()) {
                    repository.deleteInkStrokes(page.id, ink.map { it.id }.toSet())
                }
                math.forEach { repository.deleteMathBlock(page.id, it.id) }
                images.forEach { repository.deleteImageBlock(page.id, it.id) }
                shapes.forEach { repository.deleteGeometryShape(page.id, it.id) }
                plots.forEach { repository.deletePlotBlock(page.id, it.id) }
            }.onSuccess {
                val refreshed = repository.getPage(page.id)
                _state.update { current ->
                    if (current.page?.id != page.id) return@update current
                    current.copy(
                        page = refreshed ?: page.copy(
                            inkStrokes = page.inkStrokes.filterNot { it.id in ink.map { s -> s.id } },
                            mathBlocks = page.mathBlocks.filterNot { it.id in selection.mathIds },
                            images = page.images.filterNot { it.id in selection.imageIds },
                            shapes = page.shapes.filterNot { it.id in selection.shapeIds },
                            plots = page.plots.filterNot { it.id in selection.plotIds }
                        ),
                        inkHistoryRevision = current.inkHistoryRevision + 1,
                        error = null
                    )
                }
                val edits = buildList<PageEdit> {
                    if (ink.isNotEmpty()) add(PageEdit.Ink(StrokeEdit.Removed(ink)))
                    math.forEach { add(PageEdit.FormulaRemoved(it, formulaSourceStrokes(page, it))) }
                    images.forEach { add(PageEdit.ImageRemoved(it)) }
                    shapes.forEach { add(PageEdit.ShapeRemoved(it)) }
                    plots.forEach { add(PageEdit.PlotRemoved(it)) }
                }
                if (edits.isNotEmpty()) {
                    historyMutex.withLock {
                        if (_state.value.page?.id == page.id) {
                            history.record(
                                if (edits.size == 1) edits.single() else PageEdit.Composite(edits)
                            )
                            syncHistoryState()
                        }
                    }
                }
                invalidateThumbnail(page.id)
                presentation.notifyContentChanged()
            }.onFailure { error ->
                logger.error("Failed to delete selection", error)
                _state.update { it.copy(error = EditorError.SAVE_FAILED) }
            }
        }
    }

    internal fun groupSelection(selection: LassoSelection) {
        val page = _state.value.page ?: return
        val ids = selectionObjectIds(page, selection)
        if (ids.size < 2) return
        val before = ids.associateWith { page.groupIds[it] }
        viewModelScope.launch {
            runCatching { repository.groupPageItems(page.id, ids) }
                .onSuccess { groupId ->
                    val after = ids.associateWith { groupId }
                    applyGroups(page, after)
                    historyMutex.withLock {
                        if (_state.value.page?.id == page.id) {
                            history.record(PageEdit.GroupsChanged(before, after))
                            syncHistoryState()
                        }
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure { error ->
                    logger.error("Failed to group selection", error)
                    _state.update { it.copy(error = EditorError.SAVE_FAILED) }
                }
        }
    }

    internal fun ungroupSelection(selection: LassoSelection) {
        val page = _state.value.page ?: return
        val ids = selectionObjectIds(page, selection)
        if (ids.isEmpty()) return
        val before = ids.associateWith { page.groupIds[it] }
        val after = ids.associateWith { null }
        viewModelScope.launch {
            runCatching { repository.updateItemGroups(page.id, after) }
                .onSuccess {
                    applyGroups(page, after)
                    historyMutex.withLock {
                        if (_state.value.page?.id == page.id) {
                            history.record(PageEdit.GroupsChanged(before, after))
                            syncHistoryState()
                        }
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure { error ->
                    logger.error("Failed to ungroup selection", error)
                    _state.update { it.copy(error = EditorError.SAVE_FAILED) }
                }
        }
    }

    private fun applyGroups(page: Page, after: Map<ItemId, String?>) {
        _state.update { current ->
            if (current.page?.id != page.id) return@update current
            val updated = current.page.groupIds.toMutableMap()
            after.forEach { (id, groupId) ->
                if (groupId == null) updated.remove(id) else updated[id] = groupId
            }
            current.copy(page = current.page.copy(groupIds = updated), error = null)
        }
    }

    private fun selectionObjectIds(page: Page, selection: LassoSelection): Set<ItemId> = buildSet {
        selection.indices.mapNotNullTo(this) { page.inkStrokes.getOrNull(it)?.id }
        addAll(selection.mathIds)
        addAll(selection.imageIds)
        addAll(selection.shapeIds)
        addAll(selection.plotIds)
    }

    private data class GhostPlacement(val x: Float, val y: Float, val width: Float, val height: Float)

    @Suppress("ReturnCount")
    private fun fitDraftInsideGhost(
        draft: MathBlockDraft,
        ghost: dev.mnote.app.ui.editor.formula.FormulaGhost,
        page: Page
    ): GhostPlacement? {
        if (!draft.hasUsableViewport()) return null
        val scale = minOf(
            ghost.width / draft.svgWidth,
            ghost.height / draft.svgHeight
        )
        if (!scale.isFinite() || scale <= 0f) return null
        val width = draft.svgWidth * scale
        val height = draft.svgHeight * scale
        val x = (ghost.x + ghost.width / 2f - width / 2f)
            .coerceIn(0f, (page.spec.widthPt - width).coerceAtLeast(0f))
        val y = (ghost.y + ghost.height / 2f - height / 2f)
            .coerceIn(0f, (page.spec.heightPt - height).coerceAtLeast(0f))
        return GhostPlacement(x, y, width, height)
    }

    private data class DuplicatedObjects(
        val ink: List<InkStroke>,
        val math: List<MathBlock>,
        val images: List<ImageBlock>,
        val shapes: List<GeometryShape>,
        val plots: List<PlotBlock>
    )

    private data class MathTransform(
        val before: MathBlock,
        val after: MathBlock,
        val sourcesBefore: List<InkStroke>,
        val sourcesAfter: List<InkStroke>
    )

    private fun dev.mnote.core.model.PageObjectEnvelope.mathPayload(): MathBlock =
        (payload as PageObjectPayload.Math).block

    private fun dev.mnote.core.model.PageObjectEnvelope.imagePayload(): ImageBlock =
        (payload as PageObjectPayload.Image).block

    private fun dev.mnote.core.model.PageObjectEnvelope.plotPayload(): PlotBlock =
        (payload as PageObjectPayload.Plot).block

    fun insertPlot(plot: NewPlotBlock) {
        val page = _state.value.page ?: return
        viewModelScope.launch {
            runCatching { repository.appendPlotBlock(page.id, plot) }
                .onSuccess { saved ->
                    _state.update { current ->
                        if (current.page?.id != page.id) return@update current
                        current.copy(
                            page = current.page.copy(
                                plots = (current.page.plots + saved).sortedBy { it.z }
                            ),
                            inkHistoryRevision = current.inkHistoryRevision + 1,
                            error = null
                        )
                    }
                    historyMutex.withLock {
                        if (_state.value.page?.id == page.id) {
                            history.record(PageEdit.PlotAdded(saved))
                            syncHistoryState()
                        }
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure { error ->
                    logger.error("Failed to insert plot", error)
                    _state.update { it.copy(error = EditorError.SAVE_FAILED) }
                }
        }
    }

    @Suppress("ReturnCount")
    fun reorderPlot(plotId: ItemId, toFront: Boolean) {
        val page = _state.value.page ?: return
        val ordered = existingZOrder(page)
        val target = ordered.firstOrNull { it.first == plotId } ?: return
        val reordered = ordered.filterNot { it.first == plotId }.toMutableList()
        if (toFront) reordered += target else reordered.add(0, target)
        val before = ordered.associate { it.first to it.second }
        val after = reordered.withIndex().associate { (index, item) -> item.first to index }
        val changedBefore = after.filter { (id, z) -> before[id] != z }
            .mapValues { (id, _) -> before.getValue(id) }
        val changedAfter = after.filter { (id, z) -> before[id] != z }
        if (changedAfter.isEmpty()) return

        _state.update { current ->
            if (current.page?.id != page.id) return@update current
            current.copy(
                page = current.page.withZOrder(after),
                inkHistoryRevision = current.inkHistoryRevision + 1
            )
        }
        viewModelScope.launch {
            runCatching { repository.updatePageItemZ(page.id, changedAfter) }
                .onSuccess {
                    historyMutex.withLock {
                        if (_state.value.page?.id == page.id) {
                            history.record(PageEdit.ZOrderChanged(changedBefore, changedAfter))
                            syncHistoryState()
                        }
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure { error ->
                    logger.error("Failed to reorder plot", error)
                    _state.update { current ->
                        if (current.page?.id != page.id) return@update current
                        current.copy(page = page, error = EditorError.SAVE_FAILED)
                    }
                }
        }
    }

    private fun existingZOrder(page: Page): List<Pair<ItemId, Int>> = buildList {
        page.inkStrokes.forEach { add(it.id to it.z) }
        page.mathBlocks.forEach { add(it.id to it.z) }
        page.shapes.forEach { add(it.id to it.z) }
        page.images.forEach { add(it.id to it.z) }
        page.plots.forEach { add(it.id to it.z) }
    }.sortedBy { it.second }

    private fun Page.withZOrder(zByItem: Map<ItemId, Int>): Page = copy(
        inkStrokes = inkStrokes.map { it.copy(z = zByItem[it.id] ?: it.z) },
        mathBlocks = mathBlocks.map { it.copy(z = zByItem[it.id] ?: it.z) },
        shapes = shapes.map { it.copy(z = zByItem[it.id] ?: it.z) },
        images = images.map { it.copy(z = zByItem[it.id] ?: it.z) },
        plots = plots.map { it.copy(z = zByItem[it.id] ?: it.z) }
    )

    fun duplicatePlotBlock(plot: PlotBlock) {
        val page = _state.value.page ?: return
        val offset = PLOT_DUPLICATE_OFFSET_PT
        val duplicate = NewPlotBlock(
            x = (plot.x + offset).coerceIn(
                0f,
                (page.spec.widthPt - plot.width).coerceAtLeast(0f)
            ),
            y = (plot.y + offset).coerceIn(
                0f,
                (page.spec.heightPt - plot.height).coerceAtLeast(0f)
            ),
            width = plot.width,
            height = plot.height,
            spec = plot.spec,
            style = plot.style,
            sourceMathId = plot.sourceMathId,
            sourceRevision = plot.sourceRevision
        )
        insertPlot(duplicate)
    }

    @Suppress("ReturnCount")
    fun updatePlot(updated: PlotBlock) {
        val page = _state.value.page ?: return
        val before = page.plots.firstOrNull { it.id == updated.id } ?: return
        if (before == updated) return
        transformPlotBlock(page, before, updated)
    }

    fun movePlotBlock(plotId: ItemId, x: Float, y: Float) {
        val page = _state.value.page ?: return
        val plot = page.plots.firstOrNull { it.id == plotId } ?: return
        val moved = plot.copy(
            x = x.coerceIn(0f, (page.spec.widthPt - plot.width).coerceAtLeast(0f)),
            y = y.coerceIn(0f, (page.spec.heightPt - plot.height).coerceAtLeast(0f))
        )
        transformPlotBlock(page, plot, moved)
    }

    fun resizePlotBlock(plotId: ItemId, x: Float, y: Float, width: Float, height: Float) {
        val page = _state.value.page ?: return
        val plot = page.plots.firstOrNull { it.id == plotId } ?: return
        val newWidth = width.coerceIn(PLOT_MIN_WIDTH_PT, page.spec.widthPt)
        val newHeight = height.coerceIn(PLOT_MIN_HEIGHT_PT, page.spec.heightPt)
        val resized = plot.copy(
            x = x.coerceIn(0f, (page.spec.widthPt - newWidth).coerceAtLeast(0f)),
            y = y.coerceIn(0f, (page.spec.heightPt - newHeight).coerceAtLeast(0f)),
            width = newWidth,
            height = newHeight
        )
        transformPlotBlock(page, plot, resized)
    }

    @Suppress("ReturnCount")
    fun rotatePlotBlock(plotId: ItemId, degrees: Float) {
        val page = _state.value.page ?: return
        val plot = page.plots.firstOrNull { it.id == plotId } ?: return
        val normalized = ((degrees % FULL_ROTATION_DEGREES) + FULL_ROTATION_DEGREES) %
            FULL_ROTATION_DEGREES
        if (normalized == plot.rotationDegrees) return
        transformPlotBlock(page, plot, plot.copy(rotationDegrees = normalized))
    }

    private fun transformPlotBlock(page: Page, before: PlotBlock, after: PlotBlock) {
        _state.update { current ->
            if (current.page?.id != page.id) return@update current
            current.copy(
                page = current.page.copy(
                    plots = current.page.plots.map {
                        if (it.id == before.id) after else it
                    }
                )
            )
        }
        viewModelScope.launch {
            runCatching { repository.updatePlotBlock(page.id, after) }
                .onSuccess {
                    historyMutex.withLock {
                        if (_state.value.page?.id == page.id) {
                            history.record(PageEdit.PlotUpdated(before, after))
                            syncHistoryState()
                        }
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure { error ->
                    logger.error("Failed to transform plot", error)
                    _state.update { current ->
                        if (current.page?.id != page.id) return@update current
                        current.copy(
                            page = current.page.copy(
                                plots = current.page.plots.map {
                                    if (it.id == before.id) before else it
                                }
                            ),
                            error = EditorError.SAVE_FAILED
                        )
                    }
                }
        }
    }

    fun deletePlotBlock(plot: PlotBlock) {
        val page = _state.value.page ?: return
        viewModelScope.launch {
            runCatching { repository.deletePlotBlock(page.id, plot.id) }
                .onSuccess {
                    _state.update { current ->
                        if (current.page?.id != page.id) return@update current
                        current.copy(
                            page = current.page.copy(
                                plots = current.page.plots.filterNot { it.id == plot.id }
                            ),
                            error = null
                        )
                    }
                    historyMutex.withLock {
                        if (_state.value.page?.id == page.id) {
                            history.record(PageEdit.PlotRemoved(plot))
                            syncHistoryState()
                        }
                    }
                    invalidateThumbnail(page.id)
                    presentation.notifyContentChanged()
                }
                .onFailure { error ->
                    logger.error("Failed to delete plot", error)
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
        if (tool != DrawingTool.PEN) dismissFormulaGhost()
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
        private const val MATH_MIN_BLOCK_WIDTH_PT = 24f
        private const val MATH_MIN_BLOCK_HEIGHT_PT = 16f
        private const val IMAGE_MIN_WIDTH_PT = 24f
        private const val IMAGE_MIN_HEIGHT_PT = 16f
        private const val PLOT_MIN_WIDTH_PT = 48f
        private const val PLOT_MIN_HEIGHT_PT = 32f
        private const val PLOT_DUPLICATE_OFFSET_PT = 12f
        private const val OBJECT_DUPLICATE_OFFSET_PT = 12f
        private const val KERNEL_RESULT_GAP_PT = 12f
        private const val FULL_ROTATION_DEGREES = 360f
        private const val FORMULA_IDLE_MS = 900L
        private const val FORMULA_MERGE_MARGIN_PT = 16f
        private const val FORMULA_MIN_GHOST_WIDTH_PT = 32f
        private const val FORMULA_MIN_WIDTH_PT = 24f
        private const val FORMULA_MIN_HEIGHT_PT = 18f
        private const val FORMULA_MAX_PAGE_FRACTION = 0.75f
        private const val FORMULA_MAX_STROKES = 24

        fun factory(
            notebookId: NotebookId,
            repository: NotebookRepository,
            pdfExporter: NotebookPdfExporter?,
            pngExporter: PagePngExporter?,
            mathRecognitionService: MathRecognitionService? = null,
            sampleRecorder: RecognitionSampleRecorder? = null,
            settingsRepository: SettingsRepository? = null,
            kernelService: KernelService? = null,
            logger: AppLogger = AndroidAppLogger
        ) = viewModelFactory {
            initializer {
                EditorViewModel(
                    notebookId = notebookId,
                    repository = repository,
                    pdfExporter = pdfExporter,
                    pngExporter = pngExporter,
                    logger = logger,
                    recognitionService = mathRecognitionService,
                    sampleRecorder = sampleRecorder,
                    settingsRepository = settingsRepository,
                    kernelService = kernelService
                )
            }
        }
    }
}
