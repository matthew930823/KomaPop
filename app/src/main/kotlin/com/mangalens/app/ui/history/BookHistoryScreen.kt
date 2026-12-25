package com.mangalens.app.ui.history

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mangalens.app.data.model.PageTranslationStatus
import com.mangalens.app.data.model.TranslatedPageRecord
import com.mangalens.app.ui.MangaLensUiState
import com.mangalens.app.ui.theme.CoralTertiary
import com.mangalens.app.ui.theme.ErrorContainerRed
import com.mangalens.app.ui.theme.InkOutlineVariant
import com.mangalens.app.ui.theme.InkText
import com.mangalens.app.ui.theme.InkTextMuted
import com.mangalens.app.ui.theme.MatchaOnPrimary
import com.mangalens.app.ui.theme.MatchaPrimary
import com.mangalens.app.ui.theme.NightInkBg
import com.mangalens.app.ui.theme.NightInkContainer
import com.mangalens.app.ui.theme.NightInkLow
import com.mangalens.app.ui.theme.NightInkLowest
import com.mangalens.app.ui.theme.OnErrorContainerRose
import com.mangalens.app.ui.theme.PaperCream
import com.mangalens.app.util.ImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BookHistoryScreen(
    uiState: MangaLensUiState,
    resolveImageFile: (TranslatedPageRecord) -> File,
    onBack: () -> Unit,
    onGoCamera: () -> Unit,
    onOpenPage: (TranslatedPageRecord) -> Unit,
    onDeletePage: (String, String) -> Unit,
) {
    val activeBook = uiState.activeBook
    val pages = uiState.activeBookPages
    var pendingDelete by remember { mutableStateOf<Pair<Int, TranslatedPageRecord>?>(null) }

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
                    text = activeBook.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = InkText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(NightInkContainer)
                    .border(1.dp, InkOutlineVariant, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "共 ${pages.size} 頁",
                    color = MatchaPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        HorizontalDivider(color = InkOutlineVariant, thickness = 1.dp)

        if (pages.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = null,
                    tint = MatchaPrimary.copy(alpha = 0.7f),
                    modifier = Modifier.size(56.dp),
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "這本漫畫還沒有翻譯紀錄",
                    color = InkText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "拍照或選圖翻譯完成後，會自動保存在這本漫畫集裡。",
                    color = InkTextMuted,
                    fontSize = 13.sp,
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onGoCamera,
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MatchaPrimary,
                        contentColor = MatchaOnPrimary,
                    ),
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("回到相機拍照", fontWeight = FontWeight.Bold)
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(pages, key = { _, rec -> rec.id }) { index, record ->
                    HistoryPageCard(
                        pageNumber = index + 1,
                        record = record,
                        imageFile = resolveImageFile(record),
                        onClick = { onOpenPage(record) },
                        onDeleteClick = { pendingDelete = (index + 1) to record },
                    )
                }
            }
        }
    }

    pendingDelete?.let { (pageNum, rec) ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = NightInkLow,
            shape = RoundedCornerShape(6.dp),
            title = { Text("刪除第 $pageNum 頁紀錄？", color = InkText) },
            text = { Text("刪除後這頁圖片與翻譯內容將無法復原。", color = InkTextMuted, fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePage(rec.bookId, rec.id)
                        pendingDelete = null
                    },
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ErrorContainerRed,
                        contentColor = OnErrorContainerRose,
                    ),
                ) {
                    Text("刪除", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消", color = InkTextMuted)
                }
            },
        )
    }
}

@Composable
private fun HistoryPageCard(
    pageNumber: Int,
    record: TranslatedPageRecord,
    imageFile: File,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val thumb by produceState<Bitmap?>(initialValue = null, key1 = imageFile.absolutePath) {
        value = withContext(Dispatchers.IO) {
            ImageProcessor.decodeThumbnail(imageFile, maxDimension = 420)
        }
    }
    val dateLabel = remember(record.createdAtMillis) {
        SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(record.createdAtMillis))
    }

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = NightInkLow,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, InkOutlineVariant, RoundedCornerShape(6.dp))
            .clickable { onClick() },
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
                    .background(NightInkLowest),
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
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(NightInkBg.copy(alpha = 0.86f))
                        .border(1.dp, InkOutlineVariant, RoundedCornerShape(4.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "第 $pageNumber 頁",
                        color = PaperCream,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = dateLabel,
                        color = InkText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    val (statusText, statusColor) = when (record.effectiveStatus) {
                        PageTranslationStatus.PENDING,
                        PageTranslationStatus.TRANSLATING,
                        -> "翻譯中..." to MatchaPrimary
                        PageTranslationStatus.FAILED -> "待重試" to CoralTertiary
                        PageTranslationStatus.DONE -> "${record.bubbles.size} 句" to InkTextMuted
                    }
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontSize = 11.sp,
                        fontWeight = if (record.effectiveStatus == PageTranslationStatus.DONE) {
                            FontWeight.Normal
                        } else {
                            FontWeight.SemiBold
                        },
                    )
                }
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "刪除",
                        tint = InkTextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
