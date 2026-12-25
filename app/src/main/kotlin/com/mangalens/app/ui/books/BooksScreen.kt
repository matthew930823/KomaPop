package com.mangalens.app.ui.books

import android.graphics.Bitmap
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.School
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.mangalens.app.data.catalog.MangaTitleCatalog
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mangalens.app.data.model.AppPreferences
import com.mangalens.app.data.model.GlossaryEntry
import com.mangalens.app.data.model.MangaBook
import com.mangalens.app.data.model.TranslatedPageRecord
import com.mangalens.app.data.model.TranslationStyle
import com.mangalens.app.ui.MangaLensUiState
import com.mangalens.app.ui.theme.ErrorContainerRed
import com.mangalens.app.ui.theme.InkOutlineVariant
import com.mangalens.app.ui.theme.InkText
import com.mangalens.app.ui.theme.InkTextMuted
import com.mangalens.app.ui.theme.MatchaOnPrimary
import com.mangalens.app.ui.theme.MatchaPrimary
import com.mangalens.app.ui.theme.MatchaPrimaryContainer
import com.mangalens.app.ui.theme.NightInkBg
import com.mangalens.app.ui.theme.NightInkContainer
import com.mangalens.app.ui.theme.NightInkLow
import com.mangalens.app.ui.theme.NightInkLowest
import com.mangalens.app.ui.theme.OnErrorContainerRose
import com.mangalens.app.ui.theme.PaperCream
import com.mangalens.app.ui.theme.SelectedCardTint
import com.mangalens.app.util.ImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun BooksScreen(
    uiState: MangaLensUiState,
    onBack: () -> Unit,
    onSelectBook: (String) -> Unit,
    onApplyQuickTitle: (String) -> Unit,
    onUpdateBook: (String, String, TranslationStyle) -> Unit,
    onDeleteBook: (String) -> Unit,
    onAddGlossary: (String, GlossaryEntry) -> Unit,
    onRemoveGlossary: (String, String) -> Unit,
    onClearSummaries: (String) -> Unit,
    resolveImageFile: (TranslatedPageRecord) -> File,
    onOpenBookHistory: (String) -> Unit,
    onOpenHistoryPage: (TranslatedPageRecord) -> Unit,
    onOpenVocabNotebook: () -> Unit,
) {
    val activeBook = uiState.activeBook
    var quickTitleDraft by remember(activeBook.id) {
        mutableStateOf(
            if (activeBook.id == AppPreferences.DEFAULT_BOOK_ID) "" else activeBook.title,
        )
    }
    var showTitleSuggestions by remember { mutableStateOf(false) }
    val titleSuggestions = remember(quickTitleDraft) {
        MangaTitleCatalog.search(quickTitleDraft, limit = 8)
    }
    var editingBook by remember { mutableStateOf<MangaBook?>(null) }
    var showAddGlossaryDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NightInkBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Stitch Screen 4 Top Bar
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
                    text = "書櫃與翻譯記憶",
                    style = MaterialTheme.typography.titleLarge,
                    color = InkText,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(NightInkContainer)
                    .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
                    .clickable { onOpenVocabNotebook() }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.School,
                    contentDescription = "單字本",
                    tint = MatchaPrimary,
                    modifier = Modifier.size(16.dp),
                )
                val vocabCount = uiState.savedVocabCards.size
                Text(
                    text = if (vocabCount > 0) "單字本 ($vocabCount)" else "單字本",
                    color = InkText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        HorizontalDivider(color = InkOutlineVariant, thickness = 1.dp)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Prominent Quick Manga Title Card (Stitch Screen 4)
            item {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = NightInkLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MatchaPrimaryContainer, RoundedCornerShape(6.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "這次要翻譯哪本漫畫？",
                                fontFamily = FontFamily.Serif,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = InkText,
                            )
                            Text(
                                text = "告訴翻譯引擎作品名稱，可自動對齊台灣正版譯名與角色語氣",
                                color = InkTextMuted,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            )
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = quickTitleDraft,
                                onValueChange = {
                                    quickTitleDraft = it
                                    showTitleSuggestions = true
                                },
                                placeholder = {
                                    Text(
                                        text = "輸入漫畫名稱（例：葬送的芙莉蓮、咒術迴戰）",
                                        fontSize = 13.sp,
                                        color = InkTextMuted.copy(alpha = 0.7f),
                                    )
                                },
                                trailingIcon = {
                                    if (quickTitleDraft.isNotEmpty()) {
                                        IconButton(
                                            onClick = {
                                                quickTitleDraft = ""
                                                showTitleSuggestions = true
                                            },
                                            modifier = Modifier.size(32.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "清空書名",
                                                tint = InkTextMuted,
                                                modifier = Modifier.size(16.dp),
                                            )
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused) {
                                            showTitleSuggestions = true
                                        }
                                    },
                            )

                            val trimmedQuery = quickTitleDraft.trim()
                            val hasExactMatch = trimmedQuery.isNotEmpty() && titleSuggestions.any {
                                it.zhTitle.equals(trimmedQuery, ignoreCase = true) ||
                                    it.jpTitle.equals(trimmedQuery, ignoreCase = true)
                            }
                            if (showTitleSuggestions && (titleSuggestions.isNotEmpty() || trimmedQuery.isNotEmpty())) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = NightInkContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 260.dp)
                                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(4.dp)),
                                ) {
                                    Column(
                                        modifier = Modifier.verticalScroll(rememberScrollState()),
                                    ) {
                                        titleSuggestions.forEachIndexed { idx, entry ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        quickTitleDraft = entry.zhTitle
                                                        showTitleSuggestions = false
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = entry.zhTitle,
                                                    color = InkText,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = entry.jpTitle,
                                                    color = InkTextMuted,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                )
                                            }
                                            if (idx < titleSuggestions.lastIndex || (trimmedQuery.isNotEmpty() && !hasExactMatch)) {
                                                HorizontalDivider(color = InkOutlineVariant, thickness = 1.dp)
                                            }
                                        }
                                        if (trimmedQuery.isNotEmpty() && !hasExactMatch) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        showTitleSuggestions = false
                                                        onApplyQuickTitle(trimmedQuery)
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = "直接使用「$trimmedQuery」",
                                                    color = MatchaPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = {
                                showTitleSuggestions = false
                                onApplyQuickTitle(quickTitleDraft)
                            },
                            shape = RoundedCornerShape(6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MatchaPrimary,
                                contentColor = MatchaOnPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                        ) {
                            Text(
                                text = "套用並開始翻譯",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // Saved Books List
            items(uiState.books, key = { it.id }) { book ->
                val isActive = book.id == activeBook.id
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isActive) SelectedCardTint else NightInkLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isActive) 1.5.dp else 1.dp,
                            color = if (isActive) MatchaPrimary else InkOutlineVariant,
                            shape = RoundedCornerShape(6.dp),
                        )
                        .clickable { onSelectBook(book.id) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = book.title,
                                    fontFamily = FontFamily.Serif,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = InkText,
                                )
                                if (isActive) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(MatchaPrimary)
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "使用中",
                                            color = MatchaOnPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            val pageCount = uiState.bookPageCounts[book.id] ?: 0
                            val pagePart = if (pageCount > 0) " · $pageCount 頁紀錄" else ""
                            val glossaryPart = if (book.glossary.isNotEmpty()) " · ${book.glossary.size} 個詞彙" else ""
                            Text(
                                text = "${book.style.displayName}$pagePart$glossaryPart",
                                color = InkTextMuted,
                                fontSize = 12.sp,
                            )
                        }
                        Row {
                            IconButton(
                                onClick = { editingBook = book },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "編輯", tint = InkTextMuted, modifier = Modifier.size(17.dp))
                            }
                            if (book.id != AppPreferences.DEFAULT_BOOK_ID) {
                                IconButton(
                                    onClick = { onDeleteBook(book.id) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "刪除", tint = InkTextMuted, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Active Book Saved Translation History Strip
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "翻譯紀錄（${uiState.activeBookPages.size} 頁）",
                        fontFamily = FontFamily.Serif,
                        color = InkText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (uiState.activeBookPages.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onOpenBookHistory(activeBook.id) }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "查看全部",
                                color = MatchaPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MatchaPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            item {
                if (uiState.activeBookPages.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = NightInkLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp)),
                    ) {
                        Text(
                            text = "拍照翻譯後會自動依書本保存紀錄，方便隨時回看。",
                            color = InkTextMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(uiState.activeBookPages, key = { _, rec -> rec.id }) { idx, record ->
                            BookHistoryThumbCard(
                                pageNumber = idx + 1,
                                imageFile = resolveImageFile(record),
                                onClick = { onOpenHistoryPage(record) },
                            )
                        }
                    }
                }
            }

            // Active Book Glossary Section
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "詞彙與角色表",
                        fontFamily = FontFamily.Serif,
                        color = InkText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    OutlinedButton(
                        onClick = { showAddGlossaryDialog = true },
                        shape = RoundedCornerShape(6.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = MatchaPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("新增詞彙", color = InkText, fontSize = 12.sp)
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = NightInkLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp)),
                ) {
                    if (activeBook.glossary.isEmpty()) {
                        Text(
                            text = "尚未建立詞彙。翻譯時偵測到新名詞會提示一鍵加入，也可點右上角手動新增。",
                            color = InkTextMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(14.dp),
                        )
                    } else {
                        Column {
                            activeBook.glossary.forEachIndexed { idx, entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${entry.original} → ${entry.translated}",
                                            color = InkText,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        if (entry.note.isNotBlank()) {
                                            Text(entry.note, color = InkTextMuted, fontSize = 12.sp)
                                        }
                                    }
                                    IconButton(
                                        onClick = { onRemoveGlossary(activeBook.id, entry.original) },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "刪除詞彙",
                                            tint = InkTextMuted,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                                if (idx < activeBook.glossary.lastIndex) {
                                    HorizontalDivider(color = InkOutlineVariant, thickness = 1.dp)
                                }
                            }
                        }
                    }
                }
            }

            // Cross-page context memory single-row control
            if (activeBook.recentSummaries.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(2.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = NightInkLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = InkTextMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text("跨頁劇情記憶", color = InkText, fontSize = 14.sp)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(ErrorContainerRed)
                                    .clickable { onClearSummaries(activeBook.id) }
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "清除",
                                    color = OnErrorContainerRose,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    editingBook?.let { book ->
        BookEditDialog(
            title = "編輯漫畫設定",
            initialTitle = book.title,
            initialStyle = book.style,
            onDismiss = { editingBook = null },
            onConfirm = { name, style ->
                onUpdateBook(book.id, name, style)
                editingBook = null
            },
        )
    }

    if (showAddGlossaryDialog) {
        var orig by remember { mutableStateOf("") }
        var trans by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddGlossaryDialog = false },
            containerColor = NightInkLow,
            shape = RoundedCornerShape(6.dp),
            title = { Text("新增詞彙／角色譯名", color = InkText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = orig,
                        onValueChange = { orig = it },
                        label = { Text("日文原文（例：五条悟）") },
                        singleLine = true,
                        shape = RoundedCornerShape(4.dp),
                    )
                    OutlinedTextField(
                        value = trans,
                        onValueChange = { trans = it },
                        label = { Text("統一譯名（例：五條悟）") },
                        singleLine = true,
                        shape = RoundedCornerShape(4.dp),
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("備註（選填）") },
                        singleLine = true,
                        shape = RoundedCornerShape(4.dp),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (orig.isNotBlank() && trans.isNotBlank()) {
                            onAddGlossary(activeBook.id, GlossaryEntry(orig.trim(), trans.trim(), note.trim()))
                            showAddGlossaryDialog = false
                        }
                    },
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MatchaPrimary,
                        contentColor = MatchaOnPrimary,
                    ),
                ) {
                    Text("儲存", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddGlossaryDialog = false }) {
                    Text("取消", color = InkTextMuted)
                }
            },
        )
    }
}

@Composable
private fun BookHistoryThumbCard(
    pageNumber: Int,
    imageFile: File,
    onClick: () -> Unit,
) {
    val thumb by produceState<Bitmap?>(initialValue = null, key1 = imageFile.absolutePath) {
        value = withContext(Dispatchers.IO) {
            ImageProcessor.decodeThumbnail(imageFile, maxDimension = 300)
        }
    }
    Box(
        modifier = Modifier
            .width(86.dp)
            .height(118.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(NightInkLowest)
            .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
            .clickable { onClick() },
    ) {
        thumb?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "第 $pageNumber 頁",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(NightInkBg.copy(alpha = 0.84f))
                .padding(vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "第 $pageNumber 頁",
                color = PaperCream,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun BookEditDialog(
    title: String,
    initialTitle: String,
    initialStyle: TranslationStyle,
    onDismiss: () -> Unit,
    onConfirm: (String, TranslationStyle) -> Unit,
) {
    var name by remember { mutableStateOf(initialTitle) }
    var style by remember { mutableStateOf(initialStyle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NightInkLow,
        shape = RoundedCornerShape(6.dp),
        title = { Text(title, color = InkText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("漫畫名稱") },
                    singleLine = true,
                    shape = RoundedCornerShape(4.dp),
                )
                Text("翻譯口吻", color = InkTextMuted, fontSize = 12.sp)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TranslationStyle.entries.forEach { preset ->
                        FilterChip(
                            selected = style == preset,
                            onClick = { style = preset },
                            label = { Text(preset.displayName) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) onConfirm(name.trim(), style)
                },
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MatchaPrimary,
                    contentColor = MatchaOnPrimary,
                ),
            ) {
                Text("確定", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = InkTextMuted)
            }
        },
    )
}
