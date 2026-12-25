package com.mangalens.app.ui.vocab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mangalens.app.data.model.SavedVocabCard
import com.mangalens.app.ui.MangaLensUiState
import com.mangalens.app.ui.theme.ErrorContainerRed
import com.mangalens.app.ui.theme.InkOutlineVariant
import com.mangalens.app.ui.theme.InkText
import com.mangalens.app.ui.theme.InkTextMuted
import com.mangalens.app.ui.theme.MatchaOnPrimary
import com.mangalens.app.ui.theme.MatchaPrimary
import com.mangalens.app.ui.theme.MatchaSecondaryContainer
import com.mangalens.app.ui.theme.NightInkBg
import com.mangalens.app.ui.theme.NightInkContainer
import com.mangalens.app.ui.theme.NightInkHigh
import com.mangalens.app.ui.theme.NightInkHighest
import com.mangalens.app.ui.theme.NightInkLow
import com.mangalens.app.ui.theme.NightInkLowest
import com.mangalens.app.ui.theme.OnErrorContainerRose
import com.mangalens.app.ui.theme.PaperCream

@Composable
fun VocabNotebookScreen(
    uiState: MangaLensUiState,
    onBack: () -> Unit,
    onSpeakText: (Int, String) -> Unit,
    onToggleTtsSpeed: () -> Unit,
    onDeleteCard: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var quizMode by remember { mutableStateOf(false) }
    val revealedMap = remember { mutableStateMapOf<String, Boolean>() }
    var showClearDialog by remember { mutableStateOf(false) }

    val allCards = uiState.savedVocabCards
    val filtered = remember(allCards, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            allCards
        } else {
            allCards.filter { card ->
                card.surface.lowercase().contains(q) ||
                    card.reading.lowercase().contains(q) ||
                    card.baseForm.lowercase().contains(q) ||
                    card.meaning.lowercase().contains(q) ||
                    card.bookTitle.lowercase().contains(q) ||
                    card.exampleJp.lowercase().contains(q)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NightInkBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(NightInkLow)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(NightInkContainer)
                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = InkText,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = "日文單字本",
                    style = MaterialTheme.typography.titleLarge,
                    color = InkText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (uiState.ttsSlowSpeed) MatchaPrimary else NightInkContainer)
                        .border(
                            1.dp,
                            if (uiState.ttsSlowSpeed) MatchaPrimary else InkOutlineVariant,
                            RoundedCornerShape(4.dp),
                        )
                        .clickable { onToggleTtsSpeed() }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = if (uiState.ttsSlowSpeed) "0.75x" else "1.0x",
                        color = if (uiState.ttsSlowSpeed) MatchaOnPrimary else InkTextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(NightInkContainer)
                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "共 ${allCards.size} 詞",
                        color = MatchaPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        HorizontalDivider(color = InkOutlineVariant, thickness = 1.dp)

        if (allCards.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Default.School,
                    contentDescription = null,
                    tint = MatchaPrimary.copy(alpha = 0.75f),
                    modifier = Modifier.size(56.dp),
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "還沒有收藏任何單字",
                    color = InkText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "在閱讀頁點開氣泡 → 按「單字文法」解析後，點單字旁邊的 ★ 就能存到這裡複習。",
                    color = InkTextMuted,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                )
            }
        } else {
            // Search & Flashcard Quiz controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NightInkLow)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text("搜尋單字、讀音、意思或漫畫書名", fontSize = 13.sp, color = InkTextMuted.copy(alpha = 0.7f))
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = InkTextMuted, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "清除", tint = InkTextMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(4.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = NightInkLowest,
                        unfocusedContainerColor = NightInkLowest,
                        focusedBorderColor = MatchaPrimary,
                        unfocusedBorderColor = InkOutlineVariant,
                        focusedTextColor = InkText,
                        unfocusedTextColor = InkText,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Switch(
                            checked = quizMode,
                            onCheckedChange = { enabled ->
                                quizMode = enabled
                                if (enabled) revealedMap.clear()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MatchaOnPrimary,
                                checkedTrackColor = MatchaPrimary,
                                uncheckedTrackColor = NightInkHighest,
                                uncheckedThumbColor = InkTextMuted,
                            ),
                        )
                        Text(
                            text = "遮住中文複習",
                            color = if (quizMode) MatchaPrimary else InkText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    TextButton(onClick = { showClearDialog = true }) {
                        Text("全部清空", color = InkTextMuted, fontSize = 12.sp)
                    }
                }
            }
            HorizontalDivider(color = InkOutlineVariant, thickness = 1.dp)

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("找不到符合「$searchQuery」的單字", color = InkTextMuted, fontSize = 13.sp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filtered, key = { it.id }) { card ->
                        val isRevealed = !quizMode || revealedMap[card.id] == true
                        SavedVocabCardRow(
                            card = card,
                            isRevealed = isRevealed,
                            speakingBubbleId = uiState.speakingBubbleId,
                            onReveal = { revealedMap[card.id] = !(revealedMap[card.id] ?: false) },
                            onSpeak = onSpeakText,
                            onDelete = { onDeleteCard(card.id) },
                        )
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = NightInkLow,
            shape = RoundedCornerShape(6.dp),
            title = { Text("清空單字本？", color = InkText) },
            text = { Text("確定要刪除全部 ${allCards.size} 個已收藏單字嗎？", color = InkTextMuted, fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAll()
                        showClearDialog = false
                    },
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ErrorContainerRed,
                        contentColor = OnErrorContainerRose,
                    ),
                ) {
                    Text("清空", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("取消", color = InkTextMuted)
                }
            },
        )
    }
}

@Composable
private fun SavedVocabCardRow(
    card: SavedVocabCard,
    isRevealed: Boolean,
    speakingBubbleId: Int?,
    onReveal: () -> Unit,
    onSpeak: (Int, String) -> Unit,
    onDelete: () -> Unit,
) {
    val wordAudioId = -(card.id.hashCode() and 0x3fffffff) - 2000
    val lineAudioId = -(card.id.hashCode() and 0x3fffffff) - 3000
    val isSpeakingWord = speakingBubbleId == wordAudioId
    val isSpeakingLine = speakingBubbleId == lineAudioId

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = NightInkLow,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
            .clickable { onReveal() },
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Text(
                            text = card.surface,
                            color = PaperCream,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (card.reading.isNotBlank() && card.reading != card.surface) {
                            Text(
                                text = card.reading,
                                color = InkTextMuted,
                                fontSize = 12.sp,
                            )
                        }
                        if (card.partOfSpeech.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(3.dp),
                                color = NightInkHigh,
                            ) {
                                Text(
                                    text = card.partOfSpeech,
                                    color = InkTextMuted,
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                    if (card.baseForm.isNotBlank() && card.baseForm != card.surface) {
                        Text(
                            text = "原形：${card.baseForm}",
                            color = MatchaPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            val target = card.baseForm.ifBlank { card.surface }
                            onSpeak(wordAudioId, target.ifBlank { card.surface })
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = if (isSpeakingWord) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "唸單字",
                            tint = if (isSpeakingWord) MatchaPrimary else InkTextMuted,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "移除",
                            tint = InkTextMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            if (isRevealed) {
                Text(
                    text = card.meaning,
                    color = InkText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (card.note.isNotBlank()) {
                    Text(
                        text = card.note,
                        color = InkTextMuted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(MatchaSecondaryContainer)
                        .border(1.dp, MatchaPrimary.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "點擊顯示中文",
                        color = MatchaPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            if (card.exampleJp.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = NightInkContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(4.dp)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (card.bookTitle.isNotBlank()) {
                                Text(
                                    text = "《${card.bookTitle}》",
                                    color = MatchaPrimary.copy(alpha = 0.9f),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                text = card.exampleJp,
                                color = PaperCream,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            )
                            if (isRevealed && card.exampleZh.isNotBlank()) {
                                Text(
                                    text = card.exampleZh,
                                    color = InkTextMuted,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                        }
                        IconButton(
                            onClick = { onSpeak(lineAudioId, card.exampleJp) },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = if (isSpeakingLine) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "朗讀原句",
                                tint = if (isSpeakingLine) MatchaPrimary else InkTextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
