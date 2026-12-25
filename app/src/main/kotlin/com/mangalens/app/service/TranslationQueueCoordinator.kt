package com.mangalens.app.service

import android.content.Context
import com.mangalens.app.data.api.GeminiApiClient
import com.mangalens.app.data.model.MangaBook
import com.mangalens.app.data.model.ModelAttempt
import com.mangalens.app.data.model.PageTranslationStatus
import com.mangalens.app.data.model.TranslationResult
import com.mangalens.app.data.router.ModelFallbackRouter
import com.mangalens.app.data.router.ModelRuntimeState
import com.mangalens.app.data.router.RouterResult
import com.mangalens.app.data.router.TranslationRequest
import com.mangalens.app.data.storage.HistoryStore
import com.mangalens.app.data.storage.LocalStore
import com.mangalens.app.data.storage.VocabStore
import com.mangalens.app.util.ImageProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface QueueEvent {
    data class PageTranslating(val bookId: String, val pageId: String) : QueueEvent
    data class PageCompleted(
        val bookId: String,
        val pageId: String,
        val result: TranslationResult,
        val updatedBooks: List<MangaBook>,
        val updatedStates: Map<String, ModelRuntimeState>,
    ) : QueueEvent

    data class PageFailed(
        val bookId: String,
        val pageId: String,
        val message: String,
        val attemptsLog: List<ModelAttempt>,
        val updatedStates: Map<String, ModelRuntimeState>,
    ) : QueueEvent

    data class QueueFinished(
        val finalStatus: BackgroundQueueStatus,
        val wasCanceled: Boolean,
    ) : QueueEvent
}

private data class QueuedTranslationJob(
    val bookId: String,
    val pageId: String,
    val forcedModelId: String? = null,
)

class TranslationQueueCoordinator(context: Context) {
    private val appContext: Context = context.applicationContext

    val store = LocalStore(appContext)
    val historyStore = HistoryStore(File(appContext.filesDir, "history"))
    val vocabStore = VocabStore(appContext.filesDir)
    val apiClient = GeminiApiClient()
    val router = ModelFallbackRouter(invoker = apiClient, studyInvoker = apiClient)

    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val queueLock = Any()
    private val translationQueue = ArrayDeque<QueuedTranslationJob>()
    private val queueSignal = Channel<Unit>(Channel.CONFLATED)

    private var activeJobBookAndPage: Pair<String, String>? = null
    private var activeWorkerTranslateJob: Job? = null

    private var batchActive = false
    private var batchBookId = ""
    private var batchBookTitle = ""
    private val batchPageIds = mutableListOf<String>()
    private val batchDoneIds = mutableSetOf<String>()
    private val batchFailedIds = mutableSetOf<String>()
    private var canceledFlag = false

    private val _queueStatus = MutableStateFlow(BackgroundQueueStatus())
    val queueStatus: StateFlow<BackgroundQueueStatus> = _queueStatus.asStateFlow()

    private val _events = MutableSharedFlow<QueueEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<QueueEvent> = _events.asSharedFlow()

    init {
        // Recover stale PENDING/TRANSLATING records ONCE per process cold start
        val books = store.loadBooks()
        books.forEach { book ->
            historyStore.resetStuckTranslatingPages(book.id)
        }
        val states = router.refreshStatesForToday(store.loadModelStates())
        store.saveModelStates(states)

        coordinatorScope.launch {
            runWorkerLoop()
        }
    }

    fun enqueue(
        bookId: String,
        pageId: String,
        forcedModelId: String? = null,
        front: Boolean = false,
    ) {
        val bookTitle = store.loadBooks().firstOrNull { it.id == bookId }?.title.orEmpty()
        synchronized(queueLock) {
            if (activeJobBookAndPage == (bookId to pageId)) {
                return
            }
            translationQueue.removeAll { it.bookId == bookId && it.pageId == pageId }
            val job = QueuedTranslationJob(bookId, pageId, forcedModelId)
            if (front) {
                translationQueue.addFirst(job)
            } else {
                translationQueue.addLast(job)
            }

            if (!batchActive) {
                batchActive = true
                batchBookId = bookId
                batchBookTitle = bookTitle
                batchPageIds.clear()
                batchDoneIds.clear()
                batchFailedIds.clear()
                canceledFlag = false
            } else if (batchBookId != bookId) {
                // Focus notification on the most recently enqueued book while preserving page progress
                batchBookId = bookId
                batchBookTitle = bookTitle
            }
            if (pageId !in batchPageIds) {
                batchPageIds.add(pageId)
            }
            batchDoneIds.remove(pageId)
            batchFailedIds.remove(pageId)
            publishStatusLocked(isRunning = true)
        }

        TranslationForegroundService.start(appContext)
        queueSignal.trySend(Unit)
    }

    fun removePage(bookId: String, pageId: String) {
        synchronized(queueLock) {
            translationQueue.removeAll { it.bookId == bookId && it.pageId == pageId }
            batchPageIds.remove(pageId)
            batchDoneIds.remove(pageId)
            batchFailedIds.remove(pageId)
            if (activeJobBookAndPage == (bookId to pageId)) {
                activeWorkerTranslateJob?.cancel()
            }
            if (batchActive) {
                publishStatusLocked(isRunning = true)
            }
        }
    }

    fun removeBook(bookId: String) {
        synchronized(queueLock) {
            translationQueue.removeAll { it.bookId == bookId }
            if (activeJobBookAndPage?.first == bookId) {
                activeWorkerTranslateJob?.cancel()
            }
            if (batchBookId == bookId) {
                batchPageIds.clear()
                batchDoneIds.clear()
                batchFailedIds.clear()
                if (batchActive) {
                    publishStatusLocked(isRunning = true)
                }
            }
        }
    }

    fun cancelAllQueued() {
        val droppedJobs: List<QueuedTranslationJob>
        val activePair: Pair<String, String>?
        val finalSnapshot: BackgroundQueueStatus

        synchronized(queueLock) {
            canceledFlag = true
            droppedJobs = translationQueue.toList()
            translationQueue.clear()
            activePair = activeJobBookAndPage
            activeWorkerTranslateJob?.cancel()
            finalSnapshot = BackgroundQueueStatus(
                isRunning = false,
                bookId = batchBookId,
                bookTitle = batchBookTitle,
                total = batchPageIds.size,
                done = batchDoneIds.size,
                failed = batchFailedIds.size + droppedJobs.size + (if (activePair != null) 1 else 0),
                firstPageId = batchPageIds.firstOrNull(),
            )
            batchActive = false
            batchPageIds.clear()
            batchDoneIds.clear()
            batchFailedIds.clear()
        }

        coordinatorScope.launch(Dispatchers.IO) {
            val allCanceled = droppedJobs.map { it.bookId to it.pageId } + listOfNotNull(activePair)
            for ((bId, pId) in allCanceled) {
                historyStore.updatePageStatus(
                    bookId = bId,
                    pageId = pId,
                    status = PageTranslationStatus.FAILED,
                    errorMessage = "已停止背景翻譯，可點擊重試",
                )
                _events.tryEmit(
                    QueueEvent.PageFailed(
                        bookId = bId,
                        pageId = pId,
                        message = "已停止背景翻譯，可點擊重試",
                        attemptsLog = emptyList(),
                        updatedStates = store.loadModelStates(),
                    ),
                )
            }
            _queueStatus.value = finalSnapshot
            _events.tryEmit(QueueEvent.QueueFinished(finalSnapshot, wasCanceled = true))
        }
    }

    private suspend fun runWorkerLoop() {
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
                }

                if (job == null) {
                    val finished = synchronized(queueLock) {
                        if (!batchActive) {
                            null
                        } else {
                            val wasCanceled = canceledFlag
                            val snapshot = BackgroundQueueStatus(
                                isRunning = false,
                                bookId = batchBookId,
                                bookTitle = batchBookTitle,
                                total = batchPageIds.size,
                                done = batchDoneIds.size,
                                failed = batchFailedIds.size,
                                firstPageId = batchPageIds.firstOrNull(),
                            )
                            batchActive = false
                            batchPageIds.clear()
                            batchDoneIds.clear()
                            batchFailedIds.clear()
                            canceledFlag = false
                            snapshot to wasCanceled
                        }
                    }
                    if (finished != null) {
                        _queueStatus.value = finished.first
                        _events.tryEmit(QueueEvent.QueueFinished(finished.first, finished.second))
                    }
                    break
                }

                try {
                    processJob(job)
                } catch (_: CancellationException) {
                    // Canceled page (deleted or user pressed Stop); continue loop cleanly
                } catch (err: Exception) {
                    val msg = err.message?.takeIf { it.isNotBlank() } ?: "翻譯過程發生錯誤，請點擊重試"
                    markJobFailed(job, msg, emptyList(), store.loadModelStates())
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

    private suspend fun processJob(job: QueuedTranslationJob) {
        val targetRecord = withContext(Dispatchers.IO) {
            historyStore.loadPages(job.bookId).firstOrNull { it.id == job.pageId }
        } ?: return

        val updatedRecord = withContext(Dispatchers.IO) {
            historyStore.updatePageStatus(
                bookId = job.bookId,
                pageId = job.pageId,
                status = PageTranslationStatus.TRANSLATING,
                errorMessage = null,
            )
        } ?: return

        _events.tryEmit(QueueEvent.PageTranslating(job.bookId, job.pageId))

        val prefs = store.loadPreferences()
        val jpegBytes = withContext(Dispatchers.IO) {
            val imgFile = historyStore.resolveImageFile(job.bookId, updatedRecord.imageFileName)
            ImageProcessor.prepareFileForApiUpload(
                file = imgFile,
                isDoublePage = targetRecord.isDoublePage,
                enhanceLowLight = prefs.enhanceLowLight,
            )
        }

        if (jpegBytes == null) {
            markJobFailed(job, "找不到這頁的圖片檔案", emptyList(), store.loadModelStates())
            return
        }

        // Always read the LATEST book snapshot so Page N+1 receives Page N's summary
        val latestBooks = store.loadBooks()
        val bookSnapshot = latestBooks.firstOrNull { it.id == job.bookId } ?: return
        val modelConfigs = store.loadModelConfigs()
        val modelStates = store.loadModelStates()

        val req = TranslationRequest(
            apiKey = prefs.apiKey,
            jpegBytes = jpegBytes,
            book = bookSnapshot,
            isDoublePage = targetRecord.isDoublePage,
            includeSfx = prefs.showSfxBadges,
        )

        var routerResult: RouterResult? = null
        val childJob = coordinatorScope.launch(Dispatchers.IO) {
            routerResult = router.translate(
                models = modelConfigs,
                stateMap = modelStates,
                request = req,
                forcedModelId = job.forcedModelId,
                onStateChanged = { updatedStates ->
                    store.saveModelStates(updatedStates)
                },
            )
        }
        synchronized(queueLock) {
            activeWorkerTranslateJob = childJob
        }
        childJob.join()

        val result = routerResult ?: return
        val stillExists = withContext(Dispatchers.IO) {
            historyStore.loadPages(job.bookId).any { it.id == job.pageId }
        }
        if (!stillExists) return

        when (result) {
            is RouterResult.Success -> {
                val updatedBooks = if (result.result.pageSummary.isNotBlank()) {
                    store.appendPageSummary(
                        books = store.loadBooks(),
                        bookId = job.bookId,
                        summary = result.result.pageSummary,
                    )
                } else {
                    store.loadBooks()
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
                synchronized(queueLock) {
                    batchDoneIds.add(job.pageId)
                    batchFailedIds.remove(job.pageId)
                    if (batchActive) publishStatusLocked(isRunning = true)
                }
                _events.tryEmit(
                    QueueEvent.PageCompleted(
                        bookId = job.bookId,
                        pageId = job.pageId,
                        result = result.result,
                        updatedBooks = updatedBooks,
                        updatedStates = result.updatedStates,
                    ),
                )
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
        synchronized(queueLock) {
            batchFailedIds.add(job.pageId)
            if (batchActive) publishStatusLocked(isRunning = true)
        }
        _events.tryEmit(
            QueueEvent.PageFailed(
                bookId = job.bookId,
                pageId = job.pageId,
                message = message,
                attemptsLog = attemptsLog,
                updatedStates = updatedStates,
            ),
        )
    }

    private fun publishStatusLocked(isRunning: Boolean) {
        _queueStatus.value = BackgroundQueueStatus(
            isRunning = isRunning,
            bookId = batchBookId,
            bookTitle = batchBookTitle,
            total = batchPageIds.size,
            done = batchDoneIds.size,
            failed = batchFailedIds.size,
            firstPageId = batchPageIds.firstOrNull(),
        )
    }
}
