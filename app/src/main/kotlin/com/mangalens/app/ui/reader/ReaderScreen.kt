package com.mangalens.app.ui.reader

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mangalens.app.data.model.BubbleType
import com.mangalens.app.data.model.GlossaryEntry
import com.mangalens.app.data.model.MangaBubble
import com.mangalens.app.data.model.OverlayDirectionPref
import com.mangalens.app.data.model.PageTranslationStatus
import com.mangalens.app.data.model.ReadingViewMode
import com.mangalens.app.data.model.SentenceStudyBreakdown
import com.mangalens.app.data.model.VocabItem
import com.mangalens.app.data.storage.VocabStore
import com.mangalens.app.ui.MangaLensUiState
import com.mangalens.app.ui.theme.CoralOnTertiaryContainer
import com.mangalens.app.ui.theme.CoralTertiary
import com.mangalens.app.ui.theme.CoralTertiaryContainer
import com.mangalens.app.ui.theme.ErrorContainerRed
import com.mangalens.app.ui.theme.InkOutlineVariant
import com.mangalens.app.ui.theme.InkText
import com.mangalens.app.ui.theme.InkTextMuted
import com.mangalens.app.ui.theme.MatchaOnPrimary
import com.mangalens.app.ui.theme.MatchaOnSecondaryContainer
import com.mangalens.app.ui.theme.MatchaPrimary
import com.mangalens.app.ui.theme.MatchaPrimaryContainer
import com.mangalens.app.ui.theme.MatchaSecondaryContainer
import com.mangalens.app.ui.theme.NightInkBg
import com.mangalens.app.ui.theme.NightInkContainer
import com.mangalens.app.ui.theme.NightInkHigh
import com.mangalens.app.ui.theme.NightInkLow
import com.mangalens.app.ui.theme.NightInkLowest
import com.mangalens.app.ui.theme.OnErrorContainerRose
import com.mangalens.app.ui.theme.PaperCream
import com.mangalens.app.ui.theme.SelectedCardTint
import com.mangalens.app.util.CoordinateMapper
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    uiState: MangaLensUiState,
    backButtonLabel: String,
    isCameraReturn: Boolean,
    historyPageIndex: Int,
    historyTotalPages: Int,
    onNavigateHistoryPage: (Int) -> Unit,
    onBackToCamera: () -> Unit,
    onSetViewMode: (ReadingViewMode) -> Unit,
    onCycleDirection: () -> Unit,
    onSetPeekOriginal: (Boolean) -> Unit,
    onSelectBubble: (Int?) -> Unit,
    onRetranslate: (String?) -> Unit,
    onAcceptGlossary: (List<GlossaryEntry>) -> Unit,
    onSpeakBubble: (Int, String) -> Unit,
    onSpeakJapaneseText: (Int, String) -> Unit,
    onToggleTtsSpeed: () -> Unit,
    onStopSpeaking: () -> Unit,
    onAnalyzeBubble: (MangaBubble, Boolean) -> Unit,
    onToggleSaveVocab: (VocabItem, MangaBubble) -> Unit,
    onOpenVocabNotebook: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var showGlossaryDialog by remember { mutableStateOf(false) }
    var dismissedGlossaryForResult by remember(uiState.translationResult) { mutableStateOf(false) }
    var overlayInspectedBubble by remember { mutableStateOf<MangaBubble?>(null) }

    val result = uiState.translationResult
    val bubbles = result?.bubbles.orEmpty()
    val bitmap = uiState.capturedBitmap

    val pendingGlossarySuggestions = remember(result, uiState.activeBook.glossary) {
        val existingOriginals = uiState.activeBook.glossary.map { it.original.trim() }.toSet()
        result?.newGlossarySuggestions?.filter { it.original.trim() !in existingOriginals }.orEmpty()
    }

    val listState = rememberLazyListState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NightInkBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Stitch Top Toolbar (Screens 2 & 3)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(NightInkLow)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(NightInkContainer)
                    .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
                    .clickable { onBackToCamera() }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Icon(
                    imageVector = if (isCameraReturn) Icons.Default.Add else Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = backButtonLabel,
                    tint = InkText,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = backButtonLabel,
                    color = InkText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            // 1-Click Mode Switcher ("漢化覆蓋" | "編號腳本")
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(NightInkLowest)
                    .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
                    .padding(2.dp),
            ) {
                ModePillTab(
                    label = "漢化覆蓋",
                    selected = uiState.viewMode == ReadingViewMode.OVERLAY,
                    onClick = { onSetViewMode(ReadingViewMode.OVERLAY) },
                )
                ModePillTab(
                    label = "編號腳本",
                    selected = uiState.viewMode == ReadingViewMode.NUMBERED_SCRIPT,
                    onClick = { onSetViewMode(ReadingViewMode.NUMBERED_SCRIPT) },
                )
            }

            // Right utility actions
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (uiState.viewMode == ReadingViewMode.OVERLAY) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(NightInkContainer)
                            .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
                            .clickable { onCycleDirection() }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = uiState.preferences.overlayDirection.displayName,
                            color = InkText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(NightInkContainer)
                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
                        .clickable(enabled = !uiState.isTranslating && bitmap != null) {
                            onRetranslate(null)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "重新翻譯",
                        tint = if (uiState.isTranslating) InkTextMuted else InkText,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (uiState.peekOriginal) MatchaPrimary else NightInkContainer)
                        .border(
                            1.dp,
                            if (uiState.peekOriginal) MatchaPrimary else InkOutlineVariant,
                            RoundedCornerShape(6.dp),
                        )
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    onSetPeekOriginal(true)
                                    tryAwaitRelease()
                                    onSetPeekOriginal(false)
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = "按住看原圖",
                        tint = if (uiState.peekOriginal) MatchaOnPrimary else InkText,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        HorizontalDivider(color = InkOutlineVariant, thickness = 1.dp)

        // Error Banner
        uiState.translationError?.let { errorMsg ->
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = ErrorContainerRed.copy(alpha = 0.85f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .border(1.dp, CoralTertiary.copy(alpha = 0.5f), RoundedCornerShape(6.dp)),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = errorMsg,
                        color = OnErrorContainerRose,
                        fontSize = 13.sp,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onRetranslate(null) },
                            shape = RoundedCornerShape(6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MatchaPrimary,
                                contentColor = MatchaOnPrimary,
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("重試", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onOpenSettings,
                            shape = RoundedCornerShape(6.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(15.dp), tint = InkText)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("設定", fontSize = 12.sp, color = InkText)
                        }
                    }
                }
            }
        }

        // Dismissible glossary suggestion strip (Stitch Screen 2)
        if (pendingGlossarySuggestions.isNotEmpty() && !uiState.isTranslating && !dismissedGlossaryForResult) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MatchaSecondaryContainer)
                    .border(width = 1.dp, color = MatchaPrimaryContainer.copy(alpha = 0.6f))
                    .clickable { showGlossaryDialog = true }
                    .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        tint = MatchaPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "發現 ${pendingGlossarySuggestions.size} 個新專有名詞",
                        color = MatchaOnSecondaryContainer,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MatchaPrimary)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "加入",
                        color = MatchaOnPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                IconButton(
                    onClick = { dismissedGlossaryForResult = true },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "關閉提示",
                        tint = MatchaOnSecondaryContainer,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        // Main Reader Area
        if (bitmap == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("尚未拍攝圖片", color = InkTextMuted)
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    when (uiState.viewMode) {
                        ReadingViewMode.OVERLAY -> {
                            ZoomableMangaViewport(
                                bitmap = bitmap,
                                bubbles = bubbles,
                                directionPref = uiState.preferences.overlayDirection,
                                showSfxBadges = uiState.preferences.showSfxBadges,
                                showNumberedPinsOnly = false,
                                hideOverlay = uiState.peekOriginal || uiState.isTranslating,
                                selectedBubbleId = uiState.selectedBubbleId,
                                onBubbleTapped = { bubble ->
                                    onSelectBubble(bubble.id)
                                    overlayInspectedBubble = bubble
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            )
                        }

                        ReadingViewMode.NUMBERED_SCRIPT -> {
                            ZoomableMangaViewport(
                                bitmap = bitmap,
                                bubbles = bubbles,
                                directionPref = uiState.preferences.overlayDirection,
                                showSfxBadges = uiState.preferences.showSfxBadges,
                                showNumberedPinsOnly = true,
                                hideOverlay = uiState.peekOriginal,
                                selectedBubbleId = uiState.selectedBubbleId,
                                onBubbleTapped = { bubble ->
                                    onSelectBubble(bubble.id)
                                    val targetIdx = bubbles.indexOfFirst { it.id == bubble.id }
                                    if (targetIdx >= 0) {
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(targetIdx)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(0.46f),
                            )

                            HorizontalDivider(color = InkOutlineVariant, thickness = 1.dp)

                            if (bubbles.isEmpty() && !uiState.isTranslating) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(0.54f)
                                        .background(NightInkBg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (uiState.translationError != null) {
                                            "翻譯未完成，請點擊上方重試"
                                        } else {
                                            "這一頁沒有偵測到日文對話框"
                                        },
                                        color = InkTextMuted,
                                        fontSize = 13.sp,
                                    )
                                }
                            } else {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(0.54f)
                                        .background(NightInkBg),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    itemsIndexed(
                                        items = bubbles,
                                        key = { _, b -> b.id },
                                    ) { _, bubble ->
                                        ScriptBubbleCard(
                                            bubble = bubble,
                                            selected = bubble.id == uiState.selectedBubbleId,
                                            isSpeaking = bubble.id == uiState.speakingBubbleId,
                                            hasBreakdown = uiState.currentPageBreakdowns.containsKey(bubble.id),
                                            onClick = { onSelectBubble(bubble.id) },
                                            onSpeak = { onSpeakBubble(bubble.id, bubble.japaneseText) },
                                            onStudy = {
                                                onSelectBubble(bubble.id)
                                                overlayInspectedBubble = bubble
                                                onAnalyzeBubble(bubble, false)
                                            },
                                            onCopy = { copyText(context, bubble.translatedText) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Clean floating loading indicator (zero model names!)
                if (uiState.isTranslating) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = NightInkLow.copy(alpha = 0.94f),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                color = MatchaPrimary,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (uiState.currentPageStatus == PageTranslationStatus.PENDING) {
                                    "排隊翻譯中..."
                                } else {
                                    "翻譯中..."
                                },
                                color = InkText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Compact continuous pager & live background progress bar (Stitch Screen 7)
            val burstProgress = uiState.burstProgress
            if ((historyTotalPages > 1 || burstProgress.isActive) && historyPageIndex >= 0) {
                HorizontalDivider(color = InkOutlineVariant, thickness = 1.dp)
                val pulseTransition = rememberInfiniteTransition(label = "bgDotPulse")
                val dotAlpha by pulseTransition.animateFloat(
                    initialValue = 0.35f,
                    targetValue = 1.0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 850),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "dotAlpha",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NightInkLow)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val hasPrev = historyPageIndex > 0
                    val hasNext = historyPageIndex < historyTotalPages - 1

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(NightInkContainer.copy(alpha = if (hasPrev) 1f else 0.4f))
                            .border(
                                1.dp,
                                if (hasPrev) InkOutlineVariant else InkOutlineVariant.copy(alpha = 0.45f),
                                RoundedCornerShape(6.dp),
                            )
                            .clickable(enabled = hasPrev) { onNavigateHistoryPage(-1) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "上一頁",
                            tint = if (hasPrev) InkText else InkTextMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "上一頁",
                            color = if (hasPrev) InkText else InkTextMuted.copy(alpha = 0.4f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "第 ${historyPageIndex + 1} / $historyTotalPages 頁",
                            color = PaperCream,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (burstProgress.isActive) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(NightInkContainer)
                                    .border(1.dp, InkOutlineVariant, RoundedCornerShape(50))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(MatchaPrimary.copy(alpha = dotAlpha)),
                                )
                                Text(
                                    text = "背景翻譯 ${burstProgress.done}/${burstProgress.total}",
                                    color = InkTextMuted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (hasNext) MatchaPrimary else NightInkContainer.copy(alpha = 0.4f))
                            .border(
                                1.dp,
                                if (hasNext) MatchaPrimary else InkOutlineVariant.copy(alpha = 0.45f),
                                RoundedCornerShape(6.dp),
                            )
                            .clickable(enabled = hasNext) { onNavigateHistoryPage(1) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = "下一頁",
                            color = if (hasNext) MatchaOnPrimary else InkTextMuted.copy(alpha = 0.4f),
                            fontSize = 12.sp,
                            fontWeight = if (hasNext) FontWeight.Bold else FontWeight.Medium,
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "下一頁",
                            tint = if (hasNext) MatchaOnPrimary else InkTextMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }

    // Bubble Detail Bottom Sheet (Stitch Screen 2 + Japanese TTS + Vocab/Grammar Breakdown)
    overlayInspectedBubble?.let { bubble ->
        val isSpeakingThis = uiState.speakingBubbleId == bubble.id
        val breakdown = uiState.currentPageBreakdowns[bubble.id]
        val isAnalyzingThis = uiState.analyzingBubbleId == bubble.id
        val studyError = if (uiState.studyErrorBubbleId == bubble.id) uiState.studyErrorMessage else null
        val savedKeys = uiState.savedVocabKeys
        ModalBottomSheet(
            onDismissRequest = {
                if (isSpeakingThis) onStopSpeaking()
                overlayInspectedBubble = null
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NightInkLow,
            shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MatchaPrimary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${bubble.id}",
                            color = MatchaOnPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (bubble.type == BubbleType.SFX) CoralTertiaryContainer else NightInkHigh,
                    ) {
                        Text(
                            text = bubble.type.displayName,
                            color = if (bubble.type == BubbleType.SFX) CoralOnTertiaryContainer else InkTextMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    if (bubble.speaker.isNotBlank()) {
                        Text(
                            text = bubble.speaker,
                            color = PaperCream,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Text(
                    text = bubble.translatedText,
                    color = InkText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 26.sp,
                )

                if (bubble.japaneseText.isNotBlank()) {
                    Text(
                        text = bubble.japaneseText,
                        color = InkTextMuted,
                        fontSize = 14.sp,
                    )
                    // Japanese TTS audio playback controls for learners
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (isSpeakingThis) MatchaSecondaryContainer else NightInkContainer,
                                )
                                .border(
                                    1.dp,
                                    if (isSpeakingThis) MatchaPrimary else InkOutlineVariant,
                                    RoundedCornerShape(6.dp),
                                )
                                .clickable { onSpeakBubble(bubble.id, bubble.japaneseText) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Icon(
                                imageVector = if (isSpeakingThis) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isSpeakingThis) "停止朗讀" else "朗讀日文",
                                tint = if (isSpeakingThis) MatchaPrimary else InkText,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (isSpeakingThis) "停止朗讀" else "朗讀日文",
                                color = if (isSpeakingThis) MatchaPrimary else InkText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (uiState.ttsSlowSpeed) MatchaPrimary else NightInkContainer,
                                )
                                .border(
                                    1.dp,
                                    if (uiState.ttsSlowSpeed) MatchaPrimary else InkOutlineVariant,
                                    RoundedCornerShape(6.dp),
                                )
                                .clickable { onToggleTtsSpeed() }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = if (uiState.ttsSlowSpeed) "0.75x 慢速" else "1.0x 原速",
                                color = if (uiState.ttsSlowSpeed) MatchaOnPrimary else InkTextMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (breakdown != null) MatchaSecondaryContainer else NightInkContainer,
                                )
                                .border(
                                    1.dp,
                                    if (breakdown != null || isAnalyzingThis) MatchaPrimary else InkOutlineVariant,
                                    RoundedCornerShape(6.dp),
                                )
                                .clickable(enabled = !isAnalyzingThis) {
                                    onAnalyzeBubble(bubble, breakdown != null)
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            if (isAnalyzingThis) {
                                CircularProgressIndicator(
                                    color = MatchaPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "解析中...",
                                    color = MatchaPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.School,
                                    contentDescription = "解析單字文法",
                                    tint = if (breakdown != null) MatchaPrimary else InkText,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = if (breakdown != null) "重新解析" else "單字文法",
                                    color = if (breakdown != null) MatchaPrimary else InkText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                // Error box for study breakdown
                if (studyError != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ErrorContainerRed.copy(alpha = 0.75f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = studyError,
                                color = OnErrorContainerRose,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { onAnalyzeBubble(bubble, true) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text("重試", color = PaperCream, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // On-demand Japanese Vocabulary & Grammar Breakdown Section
                breakdown?.let { study ->
                    StudyBreakdownSection(
                        study = study,
                        bubble = bubble,
                        savedVocabKeys = savedKeys,
                        speakingBubbleId = uiState.speakingBubbleId,
                        savedCount = uiState.savedVocabCards.size,
                        onSpeakWord = onSpeakJapaneseText,
                        onToggleSave = onToggleSaveVocab,
                        onOpenNotebook = {
                            overlayInspectedBubble = null
                            onOpenVocabNotebook()
                        },
                    )
                }

                if (bubble.readingHint.isNotBlank() || bubble.note.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = NightInkContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (bubble.readingHint.isNotBlank()) {
                                Text("讀音：${bubble.readingHint}", color = MatchaPrimary, fontSize = 12.sp)
                            }
                            if (bubble.note.isNotBlank()) {
                                Text(bubble.note, color = InkTextMuted, fontSize = 13.sp)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { copyText(context, bubble.translatedText) },
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MatchaPrimary,
                            contentColor = MatchaOnPrimary,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("複製中文", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { copyText(context, bubble.japaneseText) },
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = InkText, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("複製日文", color = InkText)
                    }
                }
            }
        }
    }

    // Glossary Review Dialog
    if (showGlossaryDialog && pendingGlossarySuggestions.isNotEmpty()) {
        val checkedList = remember(pendingGlossarySuggestions) {
            mutableStateListOf<Boolean>().apply {
                repeat(pendingGlossarySuggestions.size) { add(true) }
            }
        }
        AlertDialog(
            onDismissRequest = { showGlossaryDialog = false },
            containerColor = NightInkLow,
            shape = RoundedCornerShape(6.dp),
            title = { Text("加入新詞彙到「${uiState.activeBook.title}」", color = InkText, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    pendingGlossarySuggestions.forEachIndexed { idx, entry ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { checkedList[idx] = !checkedList[idx] },
                        ) {
                            Checkbox(
                                checked = checkedList[idx],
                                onCheckedChange = { checkedList[idx] = it },
                            )
                            Column {
                                Text(
                                    text = "${entry.original}  →  ${entry.translated}",
                                    color = InkText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                if (entry.note.isNotBlank()) {
                                    Text(entry.note, color = InkTextMuted, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val selected = pendingGlossarySuggestions.filterIndexed { idx, _ -> checkedList[idx] }
                        if (selected.isNotEmpty()) {
                            onAcceptGlossary(selected)
                        }
                        showGlossaryDialog = false
                    },
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MatchaPrimary,
                        contentColor = MatchaOnPrimary,
                    ),
                ) {
                    Text("加入勾選詞彙", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showGlossaryDialog = false }) {
                    Text("取消", color = InkTextMuted)
                }
            },
        )
    }
}

@Composable
private fun ModePillTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) MatchaPrimary else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) MatchaOnPrimary else InkTextMuted,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun ZoomableMangaViewport(
    bitmap: Bitmap,
    bubbles: List<MangaBubble>,
    directionPref: OverlayDirectionPref,
    showSfxBadges: Boolean,
    showNumberedPinsOnly: Boolean,
    hideOverlay: Boolean,
    selectedBubbleId: Int?,
    onBubbleTapped: (MangaBubble) -> Unit,
    modifier: Modifier = Modifier,
) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = modifier
            .clipToBounds()
            .background(NightInkLowest)
            .onSizeChanged { viewportSize = it }
            .pointerInput(bitmap, bubbles, hideOverlay, showSfxBadges) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.4f
                        }
                    },
                    onTap = { tapPos ->
                        if (hideOverlay || viewportSize.width == 0 || viewportSize.height == 0) return@detectTapGestures
                        val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
                        val untransformed = (tapPos - center - offset) / scale + center
                        val imageRect = CoordinateMapper.computeFitRect(
                            containerWidth = viewportSize.width.toFloat(),
                            containerHeight = viewportSize.height.toFloat(),
                            imageWidth = bitmap.width,
                            imageHeight = bitmap.height,
                        )
                        val hit = bubbles.reversed().firstOrNull { bubble ->
                            if (bubble.type == BubbleType.SFX && !showSfxBadges) return@firstOrNull false
                            val mapped = CoordinateMapper.mapNormalizedBox(bubble.box, imageRect)
                            mapped.contains(untransformed.x, untransformed.y, slopPx = 18f)
                        }
                        if (hit != null) {
                            onBubbleTapped(hit)
                        }
                    },
                )
            }
            .pointerInput(bitmap) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = newScale
                    if (newScale <= 1.01f) {
                        offset = Offset.Zero
                    } else {
                        val maxX = (viewportSize.width * (newScale - 1f)) / 2f
                        val maxY = (viewportSize.height * (newScale - 1f)) / 2f
                        offset = Offset(
                            x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                            y = (offset.y + pan.y).coerceIn(-maxY, maxY),
                        )
                    }
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "漫畫頁面",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            if (!hideOverlay && bubbles.isNotEmpty()) {
                MangaOverlayCanvas(
                    bitmap = bitmap,
                    bubbles = bubbles,
                    directionPref = directionPref,
                    showSfxBadges = showSfxBadges,
                    showNumberedPinsOnly = showNumberedPinsOnly,
                    selectedBubbleId = selectedBubbleId,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun StudyBreakdownSection(
    study: SentenceStudyBreakdown,
    bubble: MangaBubble,
    savedVocabKeys: Set<String>,
    speakingBubbleId: Int?,
    savedCount: Int,
    onSpeakWord: (Int, String) -> Unit,
    onToggleSave: (VocabItem, MangaBubble) -> Unit,
    onOpenNotebook: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (study.fullReading.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = NightInkContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("整句讀音", color = MatchaPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(study.fullReading, color = PaperCream, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }

        if (study.vocabulary.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("重點單字", color = InkText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (savedCount > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onOpenNotebook() }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "查看單字本（$savedCount）",
                            color = MatchaPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MatchaPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            study.vocabulary.forEach { item ->
                val key = VocabStore.dedupKey(item.surface, item.baseForm, item.reading)
                val isSaved = key in savedVocabKeys
                val wordAudioId = -(key.hashCode() and 0x3fffffff) - 1000
                val isSpeakingWord = speakingBubbleId == wordAudioId

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = NightInkContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 11.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = item.surface,
                                    color = PaperCream,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (item.reading.isNotBlank() && item.reading != item.surface) {
                                    Text(
                                        text = item.reading,
                                        color = InkTextMuted,
                                        fontSize = 11.sp,
                                    )
                                }
                                if (item.partOfSpeech.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(3.dp),
                                        color = NightInkHigh,
                                    ) {
                                        Text(
                                            text = item.partOfSpeech,
                                            color = InkTextMuted,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                            }
                            if (item.baseForm.isNotBlank() && item.baseForm != item.surface) {
                                Text(
                                    text = "原形：${item.baseForm}",
                                    color = MatchaPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Text(
                                text = item.meaning,
                                color = InkText,
                                fontSize = 13.sp,
                            )
                            if (item.note.isNotBlank()) {
                                Text(
                                    text = item.note,
                                    color = InkTextMuted,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val speakTarget = item.baseForm.ifBlank { item.surface }
                                    onSpeakWord(wordAudioId, speakTarget.ifBlank { item.surface })
                                },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = if (isSpeakingWord) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "唸單字",
                                    tint = if (isSpeakingWord) MatchaPrimary else InkTextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            IconButton(
                                onClick = { onToggleSave(item, bubble) },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = if (isSaved) "取消收藏" else "收藏單字",
                                    tint = if (isSaved) MatchaPrimary else InkTextMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (study.grammar.isNotEmpty() || study.nuanceNote.isNotBlank()) {
            Text("文法與語氣", color = InkText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = NightInkContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    study.grammar.forEachIndexed { idx, gp ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = gp.pattern,
                                color = MatchaPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = gp.explanation,
                                color = InkText,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            )
                        }
                        if (idx < study.grammar.lastIndex || study.nuanceNote.isNotBlank()) {
                            HorizontalDivider(color = InkOutlineVariant, thickness = 1.dp)
                        }
                    }
                    if (study.nuanceNote.isNotBlank()) {
                        Text(
                            text = "語氣：${study.nuanceNote}",
                            color = PaperCream.copy(alpha = 0.9f),
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScriptBubbleCard(
    bubble: MangaBubble,
    selected: Boolean,
    isSpeaking: Boolean,
    hasBreakdown: Boolean,
    onClick: () -> Unit,
    onSpeak: () -> Unit,
    onStudy: () -> Unit,
    onCopy: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (selected) SelectedCardTint else NightInkLow,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) MatchaPrimary else InkOutlineVariant,
                shape = RoundedCornerShape(6.dp),
            )
            .clickable { onClick() },
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (selected) MatchaPrimary else NightInkHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${bubble.id}",
                            color = if (selected) MatchaOnPrimary else InkText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (bubble.type == BubbleType.SFX) CoralTertiaryContainer else NightInkHigh,
                    ) {
                        Text(
                            text = bubble.type.displayName,
                            color = if (bubble.type == BubbleType.SFX) CoralOnTertiaryContainer else InkTextMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (bubble.speaker.isNotBlank()) {
                        Text(
                            text = bubble.speaker,
                            color = if (bubble.type == BubbleType.SFX) CoralTertiary else PaperCream,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (bubble.japaneseText.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (hasBreakdown) MatchaSecondaryContainer else NightInkContainer,
                                )
                                .border(
                                    1.dp,
                                    if (hasBreakdown) MatchaPrimary else InkOutlineVariant,
                                    RoundedCornerShape(4.dp),
                                )
                                .clickable { onStudy() }
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.School,
                                contentDescription = "單字文法",
                                tint = if (hasBreakdown) MatchaPrimary else InkTextMuted,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "文法",
                                color = if (hasBreakdown) MatchaPrimary else InkTextMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        IconButton(
                            onClick = onSpeak,
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isSpeaking) "停止朗讀" else "朗讀日文",
                                tint = if (isSpeaking) MatchaPrimary else InkTextMuted,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "複製台詞",
                            tint = if (selected) MatchaPrimary else InkTextMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            Text(
                text = bubble.translatedText,
                color = InkText,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 22.sp,
            )

            if (bubble.japaneseText.isNotBlank()) {
                Text(
                    text = bubble.japaneseText,
                    color = InkTextMuted,
                    fontSize = 12.sp,
                )
            }
            if (bubble.readingHint.isNotBlank()) {
                Text(
                    text = "讀音：${bubble.readingHint}",
                    color = MatchaPrimary,
                    fontSize = 12.sp,
                )
            }
            if (bubble.note.isNotBlank()) {
                Text(
                    text = "註：${bubble.note}",
                    color = InkTextMuted,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

private fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("MangaLens", text))
    Toast.makeText(context, "已複製到剪貼簿", Toast.LENGTH_SHORT).show()
}
