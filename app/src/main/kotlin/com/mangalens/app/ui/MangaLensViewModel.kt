package com.mangalens.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mangalens.app.data.api.DiscoveredModel
import com.mangalens.app.data.api.GeminiApiClient
import com.mangalens.app.data.model.AppPreferences
import com.mangalens.app.data.model.CaptureMode
import com.mangalens.app.data.model.GlossaryEntry
import com.mangalens.app.data.model.MangaBook
import com.mangalens.app.data.model.MangaBubble
import com.mangalens.app.data.model.ModelAttempt
import com.mangalens.app.data.model.OverlayDirectionPref
import com.mangalens.app.data.model.PageTranslationStatus
import com.mangalens.app.data.model.ReadingViewMode
import com.mangalens.app.data.model.SavedVocabCard
import com.mangalens.app.data.model.SentenceStudyBreakdown
import com.mangalens.app.data.model.TranslatedPageRecord
import com.mangalens.app.data.model.TranslationResult
import com.mangalens.app.data.model.TranslationStyle
import com.mangalens.app.data.model.VocabItem
import com.mangalens.app.data.queue.BurstProgressSummary
import com.mangalens.app.data.queue.computeBurstProgress
import com.mangalens.app.data.router.DefaultModelCatalog
import com.mangalens.app.data.router.ModelAvailability
import com.mangalens.app.data.router.ModelConfig
import com.mangalens.app.data.router.ModelFallbackRouter
import com.mangalens.app.data.router.ModelRuntimeState
import com.mangalens.app.data.router.RouterResult
import com.mangalens.app.data.router.StudyRequest
import com.mangalens.app.data.router.StudyRouterResult
import com.mangalens.app.data.router.TranslationRequest
import com.mangalens.app.data.router.computeAvailability
import com.mangalens.app.data.storage.HistoryStore
import com.mangalens.app.data.storage.LocalStore
import com.mangalens.app.data.storage.VocabStore
import com.mangalens.app.util.ImageProcessor
import com.mangalens.app.util.JapaneseTtsManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class AppScreen {
    CAMERA,
    READER,
    BOOKS,
    HISTORY,
    VOCAB,
    SETTINGS,
}

data class MangaLensUiState(
    val currentScreen: AppScreen = AppScreen.CAMERA,
    val preferences: AppPreferences = AppPreferences(),
    val books: List<MangaBook> = emptyList(),
    val modelConfigs: List<ModelConfig> = emptyList(),
    val modelStates: Map<String, ModelRuntimeState> = emptyMap(),
    val capturedBitmap: Bitmap? = null,
    val isTranslating: Boolean = false,
    val currentPageStatus: PageTranslationStatus = PageTranslationStatus.DONE,
    val activeTryingModelName: String? = null,
    val translationResult: TranslationResult? = null,
    val translationError: String? = null,
    val lastAttemptsLog: List<ModelAttempt> = emptyList(),
    val lastModelUsed: String? = null,
    val lastLatencyMs: Long? = null,
    val viewMode: ReadingViewMode = ReadingViewMode.OVERLAY,
    val selectedBubbleId: Int? = null,
    val peekOriginal: Boolean = false,
    val discoveredModels: List<DiscoveredModel> = emptyList(),
    val isFetchingModels: Boolean = false,
    val modelsFetchMessage: String? = null,
    val statusBanner: String? = null,
    val speakingBubbleId: Int? = null,
    val ttsSlowSpeed: Boolean = false,
    val bookPageCounts: Map<String, Int> = emptyMap(),
    val activeBookPages: List<TranslatedPageRecord> = emptyList(),
    val currentHistoryPageId: String? = null,
    val readerReturnScreen: AppScreen = AppScreen.CAMERA,
    val vocabReturnScreen: AppScreen = AppScreen.BOOKS,
    val burstBatchBookId: String? = null,
    val burstBatchPageIds: List<String> = emptyList(),
    val savedVocabCards: List<SavedVocabCard> = emptyList(),
    val currentPageBreakdowns: Map<Int, SentenceStudyBreakdown> = emptyMap(),
    val analyzingBubbleId: Int? = null,
    val studyErrorBubbleId: Int? = null,
    val studyErrorMessage: String? = null,
) {
    val savedVocabKeys: Set<String>
        get() = savedVocabCards.map { VocabStore.dedupKey(it.surface, it.baseForm, it.reading) }.toSet()
    val activeBook: MangaBook
        get() = books.firstOrNull { it.id == preferences.activeBookId }
            ?: books.firstOrNull()
            ?: MangaBook(id = AppPreferences.DEFAULT_BOOK_ID, title = "快速閱讀（未分類）")

    val burstProgress: BurstProgressSummary
        get() {
            val activeId = activeBook.id
            if (burstBatchBookId == activeId && burstBatchPageIds.isNotEmpty()) {
                val computed = computeBurstProgress(burstBatchPageIds, activeBookPages)
                if (computed.hasPages) return computed
            }
            val activeRecords = activeBookPages.filter {
                it.effectiveStatus == PageTranslationStatus.PENDING ||
                    it.effectiveStatus == PageTranslationStatus.TRANSLATING
            }
            return if (activeRecords.isNotEmpty()) {
                computeBurstProgress(activeRecords.map { it.id }, activeBookPages)
            } else {
                BurstProgressSummary()
            }
        }

    val latestBurstRecord: TranslatedPageRecord?
        get() {
            val id = burstProgress.latestPageId ?: return null
            return activeBookPages.firstOrNull { it.id == id }
        }
}

private data class QueuedTranslationJob(
    val bookId: String,
    val pageId: String,
    val forcedModelId: String? = null,
)

class MangaLensViewModel(application: Application) : AndroidViewModel(application) {
    private val store = LocalStore(application)
    private val historyStore = HistoryStore(File(application.filesDir, "history"))
    private val vocabStore = VocabStore(application.filesDir)
    private val apiClient = GeminiApiClient()
    private val router = ModelFallbackRouter(invoker = apiClient, studyInvoker = apiClient)
    private val ttsManager = JapaneseTtsManager(application)

    private val _uiState = MutableStateFlow(MangaLensUiState())
    val uiState: StateFlow<MangaLensUiState> = _uiState.asStateFlow()

    private var shutterAction: (() -> Unit)? = null

    private val queueLock = Any()
    private val translationQueue = ArrayDeque<QueuedTranslationJob>()
    private val queueSignal = Channel<Unit>(Channel.CONFLATED)
    private var activeJobBookAndPage: Pair<String, String>? = null
    private var activeWorkerTranslateJob: Job? = null

    init {
        val prefs = store.loadPreferences()
        val books = store.loadBooks()
        val models = store.loadModelConfigs()
        val states = router.refreshStatesForToday(store.loadModelStates())
        store.saveModelStates(states)

        // Reset any stale PENDING / TRANSLATING records left over from a previous process kill
        books.forEach { book -> historyStore.resetStuckTranslatingPages(book.id) }

        val activeId = books.firstOrNull { it.id == prefs.activeBookId }?.id
            ?: books.firstOrNull()?.id
            ?: AppPreferences.DEFAULT_BOOK_ID
        val counts = historyStore.loadPageCounts(books.map { it.id })
        val activePages = historyStore.loadPages(activeId)
        val vocabCards = vocabStore.loadAll()

        _uiState.value = MangaLensUiState(
            preferences = prefs,
            books = books,
            modelConfigs = models,
            modelStates = states,
            viewMode = prefs.defaultViewMode,
            bookPageCounts = counts,
            activeBookPages = activePages,
            savedVocabCards = vocabCards,
        )

        viewModelScope.launch {
            ttsManager.state.collect { ttsState ->
                _uiState.update { curr ->
                    curr.copy(
                        speakingBubbleId = ttsState.speakingBubbleId,
                        ttsSlowSpeed = ttsState.isSlowSpeed,
                    )
                }
            }
        }

        // Single strictly sequential background translation consumer
        viewModelScope.launch {
            runTranslationWorker()
        }
    }

    private suspend fun runTranslationWorker() {
        for (signal in queueSignal) {
            while (true) {
                val job = synchronized(queueLock) {
                    if (translationQueue.isEmpty()) {
                        activeJobBookAndPage = null
                        null
                    } else {
                        translationQueue.removeFirst().also {
                            activeJobBookAndPage = it.bookId to it.pageId
                        }
                    }
                } ?: break

                try {
                    processQueuedJob(job)
                } catch (_: CancellationException) {
                    // Single page was canceled (e.g., deleted); continue loop cleanly
                } catch (err: Exception) {
                    val msg = err.message?.takeIf { it.isNotBlank() } ?: "翻譯過程發生錯誤，請點擊重試"
                    markJobFailed(job, msg, emptyList(), _uiState.value.modelStates)
                } finally {
                    synchronized(queueLock) {
                        activeWorkerTranslateJob = null
                        if (activeJobBookAndPage == (job.bookId to job.pageId)) {
                            activeJobBookAndPage = null
                        }
                    }
                }
            }
        }
    }

    private suspend fun processQueuedJob(job: QueuedTranslationJob) {
        val targetRecord = withContext(Dispatchers.IO) {
            historyStore.loadPages(job.bookId).firstOrNull { it.id == job.pageId }
        } ?: return

        val updatedTranslatingRecord = withContext(Dispatchers.IO) {
            historyStore.updatePageStatus(
                bookId = job.bookId,
                pageId = job.pageId,
                status = PageTranslationStatus.TRANSLATING,
                errorMessage = null,
            )
        } ?: return

        val pagesAfterStart = withContext(Dispatchers.IO) {
            historyStore.loadPages(job.bookId)
        }
        _uiState.update { state ->
            val isCurrentActiveBook = state.activeBook.id == job.bookId
            val isViewingPage = state.currentHistoryPageId == job.pageId && state.currentScreen == AppScreen.READER
            state.copy(
                activeBookPages = if (isCurrentActiveBook) pagesAfterStart else state.activeBookPages,
                isTranslating = if (isViewingPage) true else state.isTranslating,
                currentPageStatus = if (isViewingPage) PageTranslationStatus.TRANSLATING else state.currentPageStatus,
                translationError = if (isViewingPage) null else state.translationError,
            )
        }

        val prefsSnapshot = _uiState.value.preferences
        val jpegBytes = withContext(Dispatchers.IO) {
            val imgFile = historyStore.resolveImageFile(job.bookId, updatedTranslatingRecord.imageFileName)
            ImageProcessor.prepareFileForApiUpload(
                file = imgFile,
                isDoublePage = targetRecord.isDoublePage,
                enhanceLowLight = prefsSnapshot.enhanceLowLight,
            )
        }

        if (jpegBytes == null) {
            markJobFailed(job, "找不到這頁的圖片檔案", emptyList(), _uiState.value.modelStates)
            return
        }

        // Always read the LATEST book snapshot so page N+1 receives page N's freshly appended summary
        val latestState = _uiState.value
        val activeBookSnapshot = latestState.books.firstOrNull { it.id == job.bookId } ?: return
        val req = TranslationRequest(
            apiKey = latestState.preferences.apiKey,
            jpegBytes = jpegBytes,
            book = activeBookSnapshot,
            isDoublePage = targetRecord.isDoublePage,
            includeSfx = latestState.preferences.showSfxBadges,
        )

        var routerResult: RouterResult? = null
        val childJob = viewModelScope.launch(Dispatchers.IO) {
            routerResult = router.translate(
                models = latestState.modelConfigs,
                stateMap = latestState.modelStates,
                request = req,
                forcedModelId = job.forcedModelId,
                onModelTrying = { model ->
                    _uiState.update { st ->
                        if (st.currentHistoryPageId == job.pageId) {
                            st.copy(activeTryingModelName = model.displayName)
                        } else {
                            st
                        }
                    }
                },
                onStateChanged = { updatedStates ->
                    store.saveModelStates(updatedStates)
                    _uiState.update { it.copy(modelStates = updatedStates) }
                },
            )
        }
        synchronized(queueLock) {
            activeWorkerTranslateJob = childJob
        }
        childJob.join()

        val result = routerResult ?: return
        // Ensure page wasn't deleted while translating
        val stillExists = withContext(Dispatchers.IO) {
            historyStore.loadPages(job.bookId).any { it.id == job.pageId }
        }
        if (!stillExists) return

        when (result) {
            is RouterResult.Success -> {
                val updatedBooks = if (result.result.pageSummary.isNotBlank()) {
                    store.appendPageSummary(
                        books = _uiState.value.books,
                        bookId = job.bookId,
                        summary = result.result.pageSummary,
                    )
                } else {
                    _uiState.value.books
                }

                withContext(Dispatchers.IO) {
                    historyStore.updatePageTranslation(
                        bookId = job.bookId,
                        pageId = job.pageId,
                        pageSummary = result.result.pageSummary,
                        bubbles = result.result.bubbles,
                        newGlossarySuggestions = result.result.newGlossarySuggestions,
                    )
                }
                val updatedPages = withContext(Dispatchers.IO) { historyStore.loadPages(job.bookId) }
                val updatedCounts = withContext(Dispatchers.IO) {
                    historyStore.loadPageCounts(updatedBooks.map { it.id })
                }

                _uiState.update { state ->
                    val isCurrentActiveBook = state.activeBook.id == job.bookId
                    val isViewingPage = state.currentHistoryPageId == job.pageId
                    state.copy(
                        books = updatedBooks,
                        modelStates = result.updatedStates,
                        lastAttemptsLog = result.result.attemptsLog,
                        lastModelUsed = result.result.modelUsed,
                        lastLatencyMs = result.result.latencyMs,
                        activeBookPages = if (isCurrentActiveBook) updatedPages else state.activeBookPages,
                        bookPageCounts = updatedCounts,
                        isTranslating = if (isViewingPage) false else state.isTranslating,
                        currentPageStatus = if (isViewingPage) PageTranslationStatus.DONE else state.currentPageStatus,
                        activeTryingModelName = if (isViewingPage) null else state.activeTryingModelName,
                        translationResult = if (isViewingPage) result.result else state.translationResult,
                        translationError = if (isViewingPage) null else state.translationError,
                        selectedBubbleId = if (isViewingPage) null else state.selectedBubbleId,
                        currentPageBreakdowns = if (isViewingPage) emptyMap() else state.currentPageBreakdowns,
                        analyzingBubbleId = if (isViewingPage) null else state.analyzingBubbleId,
                        studyErrorBubbleId = if (isViewingPage) null else state.studyErrorBubbleId,
                        studyErrorMessage = if (isViewingPage) null else state.studyErrorMessage,
                    )
                }
            }

            is RouterResult.Failure -> {
                markJobFailed(job, result.message, result.attemptsLog, result.updatedStates)
            }
        }
    }

    private suspend fun markJobFailed(
        job: QueuedTranslationJob,
        message: String,
        attemptsLog: List<ModelAttempt>,
        updatedStates: Map<String, ModelRuntimeState>,
    ) {
        withContext(Dispatchers.IO) {
            historyStore.updatePageStatus(
                bookId = job.bookId,
                pageId = job.pageId,
                status = PageTranslationStatus.FAILED,
                errorMessage = message,
            )
        }
        val updatedPages = withContext(Dispatchers.IO) { historyStore.loadPages(job.bookId) }
        _uiState.update { state ->
            val isCurrentActiveBook = state.activeBook.id == job.bookId
            val isViewingPage = state.currentHistoryPageId == job.pageId
            state.copy(
                modelStates = updatedStates,
                lastAttemptsLog = if (attemptsLog.isNotEmpty()) attemptsLog else state.lastAttemptsLog,
                activeBookPages = if (isCurrentActiveBook) updatedPages else state.activeBookPages,
                isTranslating = if (isViewingPage) false else state.isTranslating,
                currentPageStatus = if (isViewingPage) PageTranslationStatus.FAILED else state.currentPageStatus,
                activeTryingModelName = if (isViewingPage) null else state.activeTryingModelName,
                translationError = if (isViewingPage) message else state.translationError,
            )
        }
    }

    private fun enqueueJob(job: QueuedTranslationJob, front: Boolean) {
        synchronized(queueLock) {
            if (activeJobBookAndPage == (job.bookId to job.pageId)) {
                return
            }
            translationQueue.removeAll { it.bookId == job.bookId && it.pageId == job.pageId }
            if (front) {
                translationQueue.addFirst(job)
            } else {
                translationQueue.addLast(job)
            }
        }
        queueSignal.trySend(Unit)
    }

    fun speakBubble(bubbleId: Int, japaneseText: String) {
        val ok = ttsManager.speak(bubbleId, japaneseText)
        if (!ok) {
            _uiState.update {
                it.copy(statusBanner = "手機尚未安裝日文語音包，請到系統設定 → 語言與語音輸出下載日文語音")
            }
        }
    }

    fun speakJapaneseText(keyId: Int, japaneseText: String) {
        speakBubble(keyId, japaneseText)
    }

    fun openVocabNotebook(returnTo: AppScreen) {
        ttsManager.stop()
        _uiState.update {
            it.copy(
                vocabReturnScreen = returnTo,
                currentScreen = AppScreen.VOCAB,
                statusBanner = null,
            )
        }
    }

    fun analyzeBubbleStudy(bubble: MangaBubble, forceRefresh: Boolean = false) {
        val jp = bubble.japaneseText.trim()
        if (jp.isEmpty()) return
        val snapshot = _uiState.value
        if (!forceRefresh && snapshot.currentPageBreakdowns.containsKey(bubble.id)) return
        if (snapshot.analyzingBubbleId == bubble.id) return

        val bookId = snapshot.activeBook.id
        val pageId = snapshot.currentHistoryPageId
        val bookTitle = if (snapshot.activeBook.id == AppPreferences.DEFAULT_BOOK_ID) "" else snapshot.activeBook.title

        _uiState.update {
            it.copy(
                analyzingBubbleId = bubble.id,
                studyErrorBubbleId = null,
                studyErrorMessage = null,
            )
        }

        viewModelScope.launch {
            val req = StudyRequest(
                apiKey = snapshot.preferences.apiKey,
                japaneseText = jp,
                translatedText = bubble.translatedText,
                speaker = bubble.speaker,
                bookTitle = bookTitle,
            )
            val result = withContext(Dispatchers.IO) {
                router.analyzeSentence(
                    models = _uiState.value.modelConfigs,
                    stateMap = _uiState.value.modelStates,
                    request = req,
                    onStateChanged = { updatedStates ->
                        store.saveModelStates(updatedStates)
                        _uiState.update { st -> st.copy(modelStates = updatedStates) }
                    },
                )
            }
            when (result) {
                is StudyRouterResult.Success -> {
                    var updatedPages: List<TranslatedPageRecord>? = null
                    if (pageId != null) {
                        withContext(Dispatchers.IO) {
                            historyStore.saveStudyBreakdown(bookId, pageId, bubble.id, result.breakdown)
                            updatedPages = historyStore.loadPages(bookId)
                        }
                    }
                    _uiState.update { state ->
                        val isSamePage = state.currentHistoryPageId == pageId
                        val refreshedPages = updatedPages
                        state.copy(
                            modelStates = result.updatedStates,
                            activeBookPages = if (refreshedPages != null && state.activeBook.id == bookId) {
                                refreshedPages
                            } else {
                                state.activeBookPages
                            },
                            currentPageBreakdowns = if (isSamePage) {
                                state.currentPageBreakdowns + (bubble.id to result.breakdown)
                            } else {
                                state.currentPageBreakdowns
                            },
                            analyzingBubbleId = if (state.analyzingBubbleId == bubble.id) null else state.analyzingBubbleId,
                            studyErrorBubbleId = null,
                            studyErrorMessage = null,
                        )
                    }
                }

                is StudyRouterResult.Failure -> {
                    _uiState.update { state ->
                        state.copy(
                            modelStates = result.updatedStates,
                            analyzingBubbleId = if (state.analyzingBubbleId == bubble.id) null else state.analyzingBubbleId,
                            studyErrorBubbleId = bubble.id,
                            studyErrorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun toggleSaveVocab(item: VocabItem, bubble: MangaBubble) {
        val activeBook = _uiState.value.activeBook
        val card = SavedVocabCard(
            id = UUID.randomUUID().toString(),
            surface = item.surface,
            reading = item.reading,
            baseForm = item.baseForm,
            partOfSpeech = item.partOfSpeech,
            meaning = item.meaning,
            note = item.note,
            exampleJp = bubble.japaneseText,
            exampleZh = bubble.translatedText,
            bookTitle = if (activeBook.id == AppPreferences.DEFAULT_BOOK_ID) "" else activeBook.title,
        )
        viewModelScope.launch {
            val (updated, saved) = withContext(Dispatchers.IO) { vocabStore.toggleSave(card) }
            _uiState.update {
                it.copy(
                    savedVocabCards = updated,
                    statusBanner = if (saved) {
                        "已收藏「${item.surface}」到單字本"
                    } else {
                        "已從單字本移除「${item.surface}」"
                    },
                )
            }
        }
    }

    fun deleteSavedVocab(cardId: String) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) { vocabStore.delete(cardId) }
            _uiState.update { it.copy(savedVocabCards = updated) }
        }
    }

    fun clearAllSavedVocab() {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) { vocabStore.clearAll() }
            _uiState.update { it.copy(savedVocabCards = updated, statusBanner = "已清空單字本") }
        }
    }

    fun toggleTtsSpeed() {
        ttsManager.toggleSlowSpeed()
    }

    fun stopSpeaking() {
        ttsManager.stop()
    }

    override fun onCleared() {
        ttsManager.shutdown()
        super.onCleared()
    }

    fun registerShutterAction(action: (() -> Unit)?) {
        shutterAction = action
    }

    fun triggerVolumeShutter(): Boolean {
        val state = _uiState.value
        if (state.currentScreen != AppScreen.CAMERA || !state.preferences.volumeKeyShutter) {
            return false
        }
        val action = shutterAction ?: return false
        action()
        return true
    }

    fun resolveHistoryImageFile(record: TranslatedPageRecord): File {
        return historyStore.resolveImageFile(record.bookId, record.imageFileName)
    }

    fun setCaptureMode(mode: CaptureMode) {
        updatePreferences { it.copy(captureMode = mode) }
    }

    fun openBurstReader() {
        val state = _uiState.value
        val firstId = state.burstProgress.firstPageId ?: return
        val record = state.activeBookPages.firstOrNull { it.id == firstId } ?: return
        openHistoryPage(record, returnTo = AppScreen.CAMERA)
    }

    fun openBookHistory(bookId: String) {
        val current = _uiState.value
        val nextPrefs = if (current.preferences.activeBookId != bookId) {
            current.preferences.copy(activeBookId = bookId).also { store.savePreferences(it) }
        } else {
            current.preferences
        }
        viewModelScope.launch {
            val pages = withContext(Dispatchers.IO) { historyStore.loadPages(bookId) }
            val counts = withContext(Dispatchers.IO) {
                historyStore.loadPageCounts(_uiState.value.books.map { it.id })
            }
            _uiState.update {
                it.copy(
                    preferences = nextPrefs,
                    activeBookPages = pages,
                    bookPageCounts = counts,
                    currentScreen = AppScreen.HISTORY,
                    statusBanner = null,
                )
            }
        }
    }

    fun openHistoryPage(record: TranslatedPageRecord, returnTo: AppScreen) {
        ttsManager.stop()
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                val imgFile = historyStore.resolveImageFile(record.bookId, record.imageFileName)
                ImageProcessor.decodeAndOrientBitmap(imgFile)
            }
            if (bitmap == null) {
                _uiState.update { it.copy(statusBanner = "找不到這頁的圖片檔案") }
                return@launch
            }
            // Refresh latest record from disk so status is 100% up-to-date
            val latestRecord = withContext(Dispatchers.IO) {
                historyStore.loadPages(record.bookId).firstOrNull { it.id == record.id }
            } ?: record

            val status = latestRecord.effectiveStatus
            val savedResult = if (status == PageTranslationStatus.DONE) {
                TranslationResult(
                    pageSummary = latestRecord.pageSummary,
                    bubbles = latestRecord.bubbles,
                    newGlossarySuggestions = latestRecord.newGlossarySuggestions,
                    modelUsed = "saved",
                    latencyMs = 0L,
                    attemptsLog = emptyList(),
                )
            } else {
                null
            }
            val isBusy = status == PageTranslationStatus.PENDING || status == PageTranslationStatus.TRANSLATING
            val errMsg = if (status == PageTranslationStatus.FAILED) {
                latestRecord.errorMessage ?: "翻譯失敗，請點擊重試"
            } else {
                null
            }

            val loadedBreakdowns = latestRecord.studyBreakdowns
                ?.mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v } }
                ?.toMap()
                .orEmpty()

            _uiState.update { state ->
                state.copy(
                    currentScreen = AppScreen.READER,
                    readerReturnScreen = returnTo,
                    capturedBitmap = bitmap,
                    isTranslating = isBusy,
                    currentPageStatus = status,
                    translationError = errMsg,
                    translationResult = savedResult,
                    currentHistoryPageId = latestRecord.id,
                    selectedBubbleId = null,
                    peekOriginal = false,
                    currentPageBreakdowns = loadedBreakdowns,
                    analyzingBubbleId = null,
                    studyErrorBubbleId = null,
                    studyErrorMessage = null,
                )
            }
        }
    }

    fun navigateHistoryPage(delta: Int) {
        val state = _uiState.value
        val currentId = state.currentHistoryPageId ?: return
        val pages = state.activeBookPages
        val idx = pages.indexOfFirst { it.id == currentId }
        if (idx < 0) return
        val target = pages.getOrNull(idx + delta) ?: return
        openHistoryPage(target, returnTo = state.readerReturnScreen)
    }

    fun deleteHistoryPage(bookId: String, pageId: String) {
        synchronized(queueLock) {
            translationQueue.removeAll { it.bookId == bookId && it.pageId == pageId }
            if (activeJobBookAndPage == (bookId to pageId)) {
                activeWorkerTranslateJob?.cancel()
            }
        }
        viewModelScope.launch {
            val remaining = withContext(Dispatchers.IO) {
                historyStore.deletePage(bookId, pageId)
            }
            val counts = withContext(Dispatchers.IO) {
                historyStore.loadPageCounts(_uiState.value.books.map { it.id })
            }
            _uiState.update { state ->
                val isViewingDeleted = state.currentHistoryPageId == pageId
                val updatedBatchIds = if (state.burstBatchBookId == bookId) {
                    state.burstBatchPageIds.filterNot { it == pageId }
                } else {
                    state.burstBatchPageIds
                }
                state.copy(
                    activeBookPages = if (state.activeBook.id == bookId) remaining else state.activeBookPages,
                    bookPageCounts = counts,
                    burstBatchPageIds = updatedBatchIds,
                    burstBatchBookId = if (updatedBatchIds.isEmpty()) null else state.burstBatchBookId,
                    currentHistoryPageId = if (isViewingDeleted) null else state.currentHistoryPageId,
                    currentScreen = if (isViewingDeleted && state.currentScreen == AppScreen.READER) {
                        state.readerReturnScreen
                    } else {
                        state.currentScreen
                    },
                    statusBanner = "已刪除該頁紀錄",
                )
            }
        }
    }

    fun navigateTo(screen: AppScreen) {
        if (screen != AppScreen.READER) {
            ttsManager.stop()
        }
        _uiState.update { it.copy(currentScreen = screen, statusBanner = null) }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun currentPacificDate(): String = router.pacificDateString()

    fun topReadyModel(): ModelConfig? {
        val st = _uiState.value
        val now = System.currentTimeMillis()
        val today = router.pacificDateString(now)
        return st.modelConfigs.firstOrNull { cfg ->
            computeAvailability(cfg, st.modelStates[cfg.id], now, today).availability == ModelAvailability.READY
        }
    }

    fun toggleDoublePageMode() {
        updatePreferences { it.copy(doublePageMode = !it.doublePageMode) }
    }

    fun toggleViewMode() {
        _uiState.update { state ->
            val next = if (state.viewMode == ReadingViewMode.OVERLAY) {
                ReadingViewMode.NUMBERED_SCRIPT
            } else {
                ReadingViewMode.OVERLAY
            }
            state.copy(viewMode = next)
        }
    }

    fun setViewMode(mode: ReadingViewMode) {
        _uiState.update { it.copy(viewMode = mode) }
    }

    fun cycleOverlayDirection() {
        updatePreferences { prefs ->
            val next = when (prefs.overlayDirection) {
                OverlayDirectionPref.FOLLOW_ORIGINAL -> OverlayDirectionPref.FORCE_VERTICAL
                OverlayDirectionPref.FORCE_VERTICAL -> OverlayDirectionPref.FORCE_HORIZONTAL
                OverlayDirectionPref.FORCE_HORIZONTAL -> OverlayDirectionPref.FOLLOW_ORIGINAL
            }
            prefs.copy(overlayDirection = next)
        }
    }

    fun setPeekOriginal(peek: Boolean) {
        _uiState.update { it.copy(peekOriginal = peek) }
    }

    fun selectBubble(bubbleId: Int?) {
        _uiState.update { it.copy(selectedBubbleId = bubbleId) }
    }

    fun onImageCaptured(file: File) {
        val snapshot = _uiState.value
        val bookId = snapshot.activeBook.id
        val prefs = snapshot.preferences
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                val bitmap = ImageProcessor.decodeAndOrientBitmap(file)
                file.delete()
                if (bitmap == null) return@withContext null
                val effectiveDouble = prefs.doublePageMode || (bitmap.width > bitmap.height * 1.25f)
                val storageBytes = ImageProcessor.encodeForHistoryStorage(bitmap)
                val record = historyStore.saveNewPage(
                    bookId = bookId,
                    jpegBytes = storageBytes,
                    isDoublePage = effectiveDouble,
                    pageSummary = "",
                    bubbles = emptyList(),
                    newGlossarySuggestions = emptyList(),
                    status = PageTranslationStatus.PENDING,
                )
                bitmap to record
            }
            if (saved == null) {
                _uiState.update { it.copy(statusBanner = "讀取照片失敗，請重新拍攝") }
                return@launch
            }
            val (bitmap, record) = saved
            val updatedPages = withContext(Dispatchers.IO) { historyStore.loadPages(bookId) }
            val updatedCounts = withContext(Dispatchers.IO) {
                historyStore.loadPageCounts(_uiState.value.books.map { it.id })
            }

            if (prefs.captureMode == CaptureMode.BURST) {
                bitmap.recycle()
                _uiState.update { state ->
                    val existingIds = if (state.burstBatchBookId == bookId && state.burstProgress.isActive) {
                        state.burstBatchPageIds
                    } else if (state.burstBatchBookId == bookId) {
                        state.burstBatchPageIds
                    } else {
                        emptyList()
                    }
                    state.copy(
                        activeBookPages = if (state.activeBook.id == bookId) updatedPages else state.activeBookPages,
                        bookPageCounts = updatedCounts,
                        burstBatchBookId = bookId,
                        burstBatchPageIds = existingIds + record.id,
                    )
                }
                enqueueJob(QueuedTranslationJob(bookId, record.id), front = false)
            } else {
                ttsManager.stop()
                _uiState.update { state ->
                    state.copy(
                        currentScreen = AppScreen.READER,
                        readerReturnScreen = AppScreen.CAMERA,
                        capturedBitmap = bitmap,
                        isTranslating = true,
                        currentPageStatus = PageTranslationStatus.PENDING,
                        activeTryingModelName = null,
                        translationError = null,
                        translationResult = null,
                        selectedBubbleId = null,
                        peekOriginal = false,
                        currentHistoryPageId = record.id,
                        activeBookPages = if (state.activeBook.id == bookId) updatedPages else state.activeBookPages,
                        bookPageCounts = updatedCounts,
                    )
                }
                enqueueJob(QueuedTranslationJob(bookId, record.id), front = true)
            }
        }
    }

    fun onGalleryImagesPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val snapshot = _uiState.value
        val bookId = snapshot.activeBook.id
        val prefs = snapshot.preferences
        val context = getApplication<Application>()

        // Single photo in Single mode keeps the smooth instant-open Reader flow
        if (uris.size == 1 && prefs.captureMode == CaptureMode.SINGLE) {
            val uri = uris.first()
            viewModelScope.launch {
                val saved = withContext(Dispatchers.IO) {
                    val bitmap = ImageProcessor.decodeAndOrientBitmap(context, uri) ?: return@withContext null
                    val effectiveDouble = prefs.doublePageMode || (bitmap.width > bitmap.height * 1.25f)
                    val storageBytes = ImageProcessor.encodeForHistoryStorage(bitmap)
                    val record = historyStore.saveNewPage(
                        bookId = bookId,
                        jpegBytes = storageBytes,
                        isDoublePage = effectiveDouble,
                        pageSummary = "",
                        bubbles = emptyList(),
                        newGlossarySuggestions = emptyList(),
                        status = PageTranslationStatus.PENDING,
                    )
                    bitmap to record
                }
                if (saved == null) {
                    _uiState.update { it.copy(statusBanner = "無法讀取所選圖片") }
                    return@launch
                }
                val (bitmap, record) = saved
                val updatedPages = withContext(Dispatchers.IO) { historyStore.loadPages(bookId) }
                val updatedCounts = withContext(Dispatchers.IO) {
                    historyStore.loadPageCounts(_uiState.value.books.map { it.id })
                }
                ttsManager.stop()
                _uiState.update { state ->
                    state.copy(
                        currentScreen = AppScreen.READER,
                        readerReturnScreen = AppScreen.CAMERA,
                        capturedBitmap = bitmap,
                        isTranslating = true,
                        currentPageStatus = PageTranslationStatus.PENDING,
                        activeTryingModelName = null,
                        translationError = null,
                        translationResult = null,
                        selectedBubbleId = null,
                        peekOriginal = false,
                        currentHistoryPageId = record.id,
                        activeBookPages = if (state.activeBook.id == bookId) updatedPages else state.activeBookPages,
                        bookPageCounts = updatedCounts,
                    )
                }
                enqueueJob(QueuedTranslationJob(bookId, record.id), front = true)
            }
            return
        }

        // Batch import (multiple photos OR Burst mode): decode & recycle one by one to stay low-memory
        viewModelScope.launch {
            val (savedIds, failedCount) = withContext(Dispatchers.IO) {
                val ids = mutableListOf<String>()
                var failed = 0
                for (uri in uris) {
                    val bitmap = ImageProcessor.decodeAndOrientBitmap(context, uri)
                    if (bitmap == null) {
                        failed++
                        continue
                    }
                    try {
                        val effectiveDouble = prefs.doublePageMode || (bitmap.width > bitmap.height * 1.25f)
                        val storageBytes = ImageProcessor.encodeForHistoryStorage(bitmap)
                        val record = historyStore.saveNewPage(
                            bookId = bookId,
                            jpegBytes = storageBytes,
                            isDoublePage = effectiveDouble,
                            pageSummary = "",
                            bubbles = emptyList(),
                            newGlossarySuggestions = emptyList(),
                            status = PageTranslationStatus.PENDING,
                        )
                        ids.add(record.id)
                    } finally {
                        bitmap.recycle()
                    }
                }
                ids to failed
            }

            if (savedIds.isEmpty()) {
                _uiState.update { it.copy(statusBanner = "無法讀取所選圖片") }
                return@launch
            }

            val updatedPages = withContext(Dispatchers.IO) { historyStore.loadPages(bookId) }
            val updatedCounts = withContext(Dispatchers.IO) {
                historyStore.loadPageCounts(_uiState.value.books.map { it.id })
            }
            val notice = if (failedCount > 0) {
                "已加入 ${savedIds.size} 頁排隊翻譯（$failedCount 張無法讀取）"
            } else {
                null
            }

            _uiState.update { state ->
                val existingIds = if (state.burstBatchBookId == bookId) {
                    state.burstBatchPageIds
                } else {
                    emptyList()
                }
                state.copy(
                    activeBookPages = if (state.activeBook.id == bookId) updatedPages else state.activeBookPages,
                    bookPageCounts = updatedCounts,
                    burstBatchBookId = bookId,
                    burstBatchPageIds = existingIds + savedIds,
                    statusBanner = notice,
                )
            }
            for (pageId in savedIds) {
                enqueueJob(QueuedTranslationJob(bookId, pageId), front = false)
            }
        }
    }

    fun retranslateWithModel(modelId: String?) {
        val state = _uiState.value
        val pageId = state.currentHistoryPageId ?: return
        val bookId = state.activeBook.id
        ttsManager.stop()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                historyStore.updatePageStatus(
                    bookId = bookId,
                    pageId = pageId,
                    status = PageTranslationStatus.PENDING,
                    errorMessage = null,
                )
            }
            val updatedPages = withContext(Dispatchers.IO) { historyStore.loadPages(bookId) }
            _uiState.update { curr ->
                val isViewing = curr.currentHistoryPageId == pageId
                curr.copy(
                    activeBookPages = if (curr.activeBook.id == bookId) updatedPages else curr.activeBookPages,
                    isTranslating = if (isViewing) true else curr.isTranslating,
                    currentPageStatus = if (isViewing) PageTranslationStatus.PENDING else curr.currentPageStatus,
                    translationError = if (isViewing) null else curr.translationError,
                )
            }
            enqueueJob(QueuedTranslationJob(bookId, pageId, forcedModelId = modelId), front = true)
        }
    }

    fun updateApiKey(apiKey: String) {
        updatePreferences { it.copy(apiKey = apiKey.trim()) }
    }

    fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        val next = transform(_uiState.value.preferences)
        store.savePreferences(next)
        _uiState.update { it.copy(preferences = next) }
    }

    fun setActiveBook(bookId: String) {
        updatePreferences { it.copy(activeBookId = bookId) }
        val pages = historyStore.loadPages(bookId)
        _uiState.update { it.copy(activeBookPages = pages) }
    }

    fun applyQuickMangaTitle(rawTitle: String) {
        val trimmed = rawTitle.trim()
        if (trimmed.isEmpty()) {
            navigateTo(AppScreen.CAMERA)
            return
        }
        val existing = _uiState.value.books.firstOrNull {
            it.id != AppPreferences.DEFAULT_BOOK_ID && it.title.equals(trimmed, ignoreCase = true)
        }
        if (existing != null) {
            val nextPrefs = _uiState.value.preferences.copy(activeBookId = existing.id)
            store.savePreferences(nextPrefs)
            val pages = historyStore.loadPages(existing.id)
            _uiState.update {
                it.copy(
                    preferences = nextPrefs,
                    activeBookPages = pages,
                    currentScreen = AppScreen.CAMERA,
                    statusBanner = "已切換至「${existing.title}」",
                )
            }
            return
        }
        val newBook = MangaBook(
            id = UUID.randomUUID().toString(),
            title = trimmed,
            style = TranslationStyle.TAIWAN_MANGA,
        )
        val nextBooks = _uiState.value.books + newBook
        store.saveBooks(nextBooks)
        val nextPrefs = _uiState.value.preferences.copy(activeBookId = newBook.id)
        store.savePreferences(nextPrefs)
        val updatedCounts = _uiState.value.bookPageCounts + (newBook.id to 0)
        _uiState.update {
            it.copy(
                books = nextBooks,
                preferences = nextPrefs,
                activeBookPages = emptyList(),
                bookPageCounts = updatedCounts,
                currentScreen = AppScreen.CAMERA,
                statusBanner = "已套用「${newBook.title}」",
            )
        }
    }

    fun createBook(title: String, style: TranslationStyle) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        val newBook = MangaBook(
            id = UUID.randomUUID().toString(),
            title = trimmed,
            style = style,
        )
        val nextBooks = _uiState.value.books + newBook
        store.saveBooks(nextBooks)
        val nextPrefs = _uiState.value.preferences.copy(activeBookId = newBook.id)
        store.savePreferences(nextPrefs)
        _uiState.update { it.copy(books = nextBooks, preferences = nextPrefs) }
    }

    fun updateBookMeta(bookId: String, title: String, style: TranslationStyle) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        val nextBooks = _uiState.value.books.map { book ->
            if (book.id == bookId) {
                book.copy(title = trimmed, style = style, updatedAtMillis = System.currentTimeMillis())
            } else {
                book
            }
        }
        store.saveBooks(nextBooks)
        _uiState.update { it.copy(books = nextBooks) }
    }

    fun deleteBook(bookId: String) {
        if (bookId == AppPreferences.DEFAULT_BOOK_ID) return
        synchronized(queueLock) {
            translationQueue.removeAll { it.bookId == bookId }
            if (activeJobBookAndPage?.first == bookId) {
                activeWorkerTranslateJob?.cancel()
            }
        }
        historyStore.deleteAllPagesForBook(bookId)
        val nextBooks = _uiState.value.books.filterNot { it.id == bookId }
        store.saveBooks(nextBooks)
        val nextActiveId = if (_uiState.value.preferences.activeBookId == bookId) {
            AppPreferences.DEFAULT_BOOK_ID
        } else {
            _uiState.value.preferences.activeBookId
        }
        val nextPrefs = _uiState.value.preferences.copy(activeBookId = nextActiveId)
        store.savePreferences(nextPrefs)
        val counts = _uiState.value.bookPageCounts - bookId
        val activePages = historyStore.loadPages(nextActiveId)
        _uiState.update { state ->
            state.copy(
                books = nextBooks,
                preferences = nextPrefs,
                bookPageCounts = counts,
                activeBookPages = activePages,
                burstBatchBookId = if (state.burstBatchBookId == bookId) null else state.burstBatchBookId,
                burstBatchPageIds = if (state.burstBatchBookId == bookId) emptyList() else state.burstBatchPageIds,
            )
        }
    }

    fun acceptGlossarySuggestions(entries: List<GlossaryEntry>) {
        val activeId = _uiState.value.activeBook.id
        val nextBooks = store.mergeGlossaryEntries(_uiState.value.books, activeId, entries)
        _uiState.update { state ->
            val currentRes = state.translationResult
            val remaining = currentRes?.newGlossarySuggestions?.filterNot { sugg ->
                entries.any { it.original.trim() == sugg.original.trim() }
            }.orEmpty()
            state.copy(
                books = nextBooks,
                translationResult = currentRes?.copy(newGlossarySuggestions = remaining),
                statusBanner = "已加入 ${entries.size} 筆詞彙到「${state.activeBook.title}」",
            )
        }
    }

    fun addOrUpdateGlossaryEntry(bookId: String, entry: GlossaryEntry) {
        val nextBooks = store.mergeGlossaryEntries(_uiState.value.books, bookId, listOf(entry))
        _uiState.update { it.copy(books = nextBooks) }
    }

    fun removeGlossaryEntry(bookId: String, original: String) {
        val nextBooks = _uiState.value.books.map { book ->
            if (book.id == bookId) {
                book.copy(
                    glossary = book.glossary.filterNot { it.original == original },
                    updatedAtMillis = System.currentTimeMillis(),
                )
            } else {
                book
            }
        }
        store.saveBooks(nextBooks)
        _uiState.update { it.copy(books = nextBooks) }
    }

    fun clearBookSummaries(bookId: String) {
        val nextBooks = _uiState.value.books.map { book ->
            if (book.id == bookId) {
                book.copy(recentSummaries = emptyList(), updatedAtMillis = System.currentTimeMillis())
            } else {
                book
            }
        }
        store.saveBooks(nextBooks)
        _uiState.update { it.copy(books = nextBooks) }
    }

    fun moveModel(index: Int, direction: Int) {
        val current = _uiState.value.modelConfigs.toMutableList()
        val target = index + direction
        if (index !in current.indices || target !in current.indices) return
        val item = current.removeAt(index)
        current.add(target, item)
        store.saveModelConfigs(current)
        _uiState.update { it.copy(modelConfigs = current) }
    }

    fun toggleModelEnabled(modelId: String) {
        val next = _uiState.value.modelConfigs.map { cfg ->
            if (cfg.id == modelId) cfg.copy(enabled = !cfg.enabled) else cfg
        }
        store.saveModelConfigs(next)
        _uiState.update { it.copy(modelConfigs = next) }
    }

    fun addCustomModel(modelId: String, displayName: String = "") {
        val cleanId = modelId.trim().removePrefix("models/")
        if (cleanId.isEmpty()) return
        val existing = _uiState.value.modelConfigs
        if (existing.any { it.id == cleanId }) {
            _uiState.update { it.copy(statusBanner = "$cleanId 已在接力鏈中") }
            return
        }
        val newCfg = DefaultModelCatalog.guessConfigForDiscoveredModel(cleanId, displayName)
        val next = existing + newCfg
        store.saveModelConfigs(next)
        _uiState.update { it.copy(modelConfigs = next, statusBanner = "已加入 $cleanId 到接力鏈") }
    }

    fun removeCustomModel(modelId: String) {
        val next = _uiState.value.modelConfigs.filterNot { it.id == modelId && it.isCustom }
        store.saveModelConfigs(next)
        _uiState.update { it.copy(modelConfigs = next) }
    }

    fun resetAllModelStates() {
        val cleared = emptyMap<String, ModelRuntimeState>()
        store.saveModelStates(cleared)
        _uiState.update { it.copy(modelStates = cleared, statusBanner = "已重置所有模型冷卻與休眠狀態") }
    }

    fun restoreDefaultModels() {
        val defaults = DefaultModelCatalog.defaultModels
        store.saveModelConfigs(defaults)
        _uiState.update { it.copy(modelConfigs = defaults, statusBanner = "已恢復預設由強到弱接力順序") }
    }

    fun fetchAvailableModels() {
        val key = _uiState.value.preferences.apiKey.trim()
        if (key.isEmpty()) {
            _uiState.update { it.copy(modelsFetchMessage = "請先填入並儲存 API Key") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingModels = true, modelsFetchMessage = null) }
            val result = apiClient.listAvailableModels(key)
            result.onSuccess { list ->
                _uiState.update {
                    it.copy(
                        isFetchingModels = false,
                        discoveredModels = list,
                        modelsFetchMessage = "API 金鑰驗證成功，可以開始翻譯",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isFetchingModels = false,
                        modelsFetchMessage = "驗證失敗：${err.message}",
                    )
                }
            }
        }
    }
}
