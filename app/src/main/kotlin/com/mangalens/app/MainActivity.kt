package com.mangalens.app

import android.app.NotificationManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import com.mangalens.app.service.TranslationForegroundService
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.mangalens.app.ui.AppScreen
import com.mangalens.app.ui.MangaLensViewModel
import com.mangalens.app.ui.books.BooksScreen
import com.mangalens.app.ui.camera.CameraScreen
import com.mangalens.app.ui.history.BookHistoryScreen
import com.mangalens.app.ui.reader.ReaderScreen
import com.mangalens.app.ui.settings.SettingsScreen
import com.mangalens.app.ui.theme.MangaLensTheme
import com.mangalens.app.ui.vocab.VocabNotebookScreen

class MainActivity : ComponentActivity() {
    private val viewModel: MangaLensViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        handleNotificationIntent(intent)

        setContent {
            MangaLensTheme {
                val uiState by viewModel.uiState.collectAsState()
                val todayPacific = viewModel.currentPacificDate()

                LaunchedEffect(uiState.statusBanner) {
                    val msg = uiState.statusBanner
                    if (!msg.isNullOrBlank()) {
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                        viewModel.clearStatusBanner()
                    }
                }

                BackHandler(enabled = uiState.currentScreen != AppScreen.CAMERA) {
                    val target = when (uiState.currentScreen) {
                        AppScreen.READER -> uiState.readerReturnScreen
                        AppScreen.HISTORY -> AppScreen.BOOKS
                        AppScreen.VOCAB -> uiState.vocabReturnScreen
                        else -> AppScreen.CAMERA
                    }
                    viewModel.navigateTo(target)
                }

                when (uiState.currentScreen) {
                    AppScreen.CAMERA -> {
                        CameraScreen(
                            uiState = uiState,
                            resolveImageFile = viewModel::resolveHistoryImageFile,
                            onRegisterShutter = viewModel::registerShutterAction,
                            onCapturedFile = viewModel::onImageCaptured,
                            onGalleryImagesPicked = viewModel::onGalleryImagesPicked,
                            onSetCaptureMode = viewModel::setCaptureMode,
                            onOpenBurstReader = viewModel::openBurstReader,
                            onToggleDoublePage = viewModel::toggleDoublePageMode,
                            onOpenBooks = { viewModel.navigateTo(AppScreen.BOOKS) },
                            onOpenSettings = { viewModel.navigateTo(AppScreen.SETTINGS) },
                            shouldRequestNotificationPermission = viewModel::shouldRequestNotificationPermission,
                            onNotificationPermissionRequested = viewModel::markNotificationPermissionRequested,
                        )
                    }

                    AppScreen.READER -> {
                        val currentPageIndex = uiState.currentHistoryPageId?.let { id ->
                            uiState.activeBookPages.indexOfFirst { it.id == id }
                        } ?: -1
                        val isCameraReturn = uiState.readerReturnScreen == AppScreen.CAMERA
                        val backLabel = if (isCameraReturn) "續拍" else "返回紀錄"
                        ReaderScreen(
                            uiState = uiState,
                            backButtonLabel = backLabel,
                            isCameraReturn = isCameraReturn,
                            historyPageIndex = currentPageIndex,
                            historyTotalPages = uiState.activeBookPages.size,
                            onNavigateHistoryPage = viewModel::navigateHistoryPage,
                            onBackToCamera = { viewModel.navigateTo(uiState.readerReturnScreen) },
                            onSetViewMode = viewModel::setViewMode,
                            onCycleDirection = viewModel::cycleOverlayDirection,
                            onSetPeekOriginal = viewModel::setPeekOriginal,
                            onSelectBubble = viewModel::selectBubble,
                            onRetranslate = viewModel::retranslateWithModel,
                            onAcceptGlossary = viewModel::acceptGlossarySuggestions,
                            onSpeakBubble = viewModel::speakBubble,
                            onSpeakJapaneseText = viewModel::speakJapaneseText,
                            onToggleTtsSpeed = viewModel::toggleTtsSpeed,
                            onStopSpeaking = viewModel::stopSpeaking,
                            onAnalyzeBubble = viewModel::analyzeBubbleStudy,
                            onToggleSaveVocab = viewModel::toggleSaveVocab,
                            onOpenVocabNotebook = { viewModel.openVocabNotebook(AppScreen.READER) },
                            onOpenSettings = { viewModel.navigateTo(AppScreen.SETTINGS) },
                        )
                    }

                    AppScreen.BOOKS -> {
                        BooksScreen(
                            uiState = uiState,
                            onBack = { viewModel.navigateTo(AppScreen.CAMERA) },
                            onSelectBook = viewModel::setActiveBook,
                            onApplyQuickTitle = viewModel::applyQuickMangaTitle,
                            onUpdateBook = viewModel::updateBookMeta,
                            onDeleteBook = viewModel::deleteBook,
                            onAddGlossary = viewModel::addOrUpdateGlossaryEntry,
                            onRemoveGlossary = viewModel::removeGlossaryEntry,
                            onClearSummaries = viewModel::clearBookSummaries,
                            resolveImageFile = viewModel::resolveHistoryImageFile,
                            onOpenBookHistory = viewModel::openBookHistory,
                            onOpenHistoryPage = { rec -> viewModel.openHistoryPage(rec, returnTo = AppScreen.BOOKS) },
                            onOpenVocabNotebook = { viewModel.openVocabNotebook(AppScreen.BOOKS) },
                        )
                    }

                    AppScreen.VOCAB -> {
                        VocabNotebookScreen(
                            uiState = uiState,
                            onBack = { viewModel.navigateTo(uiState.vocabReturnScreen) },
                            onSpeakText = viewModel::speakJapaneseText,
                            onToggleTtsSpeed = viewModel::toggleTtsSpeed,
                            onDeleteCard = viewModel::deleteSavedVocab,
                            onClearAll = viewModel::clearAllSavedVocab,
                        )
                    }

                    AppScreen.HISTORY -> {
                        BookHistoryScreen(
                            uiState = uiState,
                            resolveImageFile = viewModel::resolveHistoryImageFile,
                            onBack = { viewModel.navigateTo(AppScreen.BOOKS) },
                            onGoCamera = { viewModel.navigateTo(AppScreen.CAMERA) },
                            onOpenPage = { rec -> viewModel.openHistoryPage(rec, returnTo = AppScreen.HISTORY) },
                            onDeletePage = viewModel::deleteHistoryPage,
                        )
                    }

                    AppScreen.SETTINGS -> {
                        SettingsScreen(
                            uiState = uiState,
                            todayPacificDate = todayPacific,
                            onBack = { viewModel.navigateTo(AppScreen.CAMERA) },
                            onSaveApiKey = viewModel::updateApiKey,
                            onFetchModels = viewModel::fetchAvailableModels,
                            onMoveModel = viewModel::moveModel,
                            onToggleModelEnabled = viewModel::toggleModelEnabled,
                            onAddCustomModel = viewModel::addCustomModel,
                            onRemoveCustomModel = viewModel::removeCustomModel,
                            onResetModelStates = viewModel::resetAllModelStates,
                            onRestoreDefaultModels = viewModel::restoreDefaultModels,
                            onUpdatePrefs = viewModel::updatePreferences,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val bookId = intent?.getStringExtra(TranslationForegroundService.EXTRA_OPEN_BOOK_ID) ?: return
        val pageId = intent.getStringExtra(TranslationForegroundService.EXTRA_OPEN_PAGE_ID)
        intent.removeExtra(TranslationForegroundService.EXTRA_OPEN_BOOK_ID)
        intent.removeExtra(TranslationForegroundService.EXTRA_OPEN_PAGE_ID)
        getSystemService(NotificationManager::class.java)?.cancel(TranslationForegroundService.NOTIF_ID_DONE)
        viewModel.openPageFromNotification(bookId, pageId)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (event?.repeatCount == 0 && viewModel.triggerVolumeShutter()) {
                return true
            }
            if (viewModel.uiState.value.currentScreen == AppScreen.CAMERA &&
                viewModel.uiState.value.preferences.volumeKeyShutter
            ) {
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
