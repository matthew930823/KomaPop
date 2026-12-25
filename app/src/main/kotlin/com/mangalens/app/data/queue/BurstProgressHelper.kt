package com.mangalens.app.data.queue

import com.mangalens.app.data.model.PageTranslationStatus
import com.mangalens.app.data.model.TranslatedPageRecord

data class BurstProgressSummary(
    val total: Int = 0,
    val done: Int = 0,
    val translating: Int = 0,
    val pending: Int = 0,
    val failed: Int = 0,
    val latestPageId: String? = null,
    val firstPageId: String? = null,
) {
    val activeCount: Int get() = translating + pending
    val isActive: Boolean get() = activeCount > 0
    val hasPages: Boolean get() = total > 0
}

fun computeBurstProgress(
    batchPageIds: List<String>,
    bookPages: List<TranslatedPageRecord>,
): BurstProgressSummary {
    val byId = bookPages.associateBy { it.id }
    val resolved = batchPageIds.mapNotNull { byId[it] }
    if (resolved.isEmpty()) return BurstProgressSummary()

    var done = 0
    var translating = 0
    var pending = 0
    var failed = 0
    for (rec in resolved) {
        when (rec.effectiveStatus) {
            PageTranslationStatus.DONE -> done++
            PageTranslationStatus.TRANSLATING -> translating++
            PageTranslationStatus.PENDING -> pending++
            PageTranslationStatus.FAILED -> failed++
        }
    }

    return BurstProgressSummary(
        total = resolved.size,
        done = done,
        translating = translating,
        pending = pending,
        failed = failed,
        latestPageId = resolved.last().id,
        firstPageId = resolved.first().id,
    )
}

fun buildQueuePillSubtitle(summary: BurstProgressSummary): String = when {
    summary.isActive && summary.done > 0 -> "依序翻譯中，可先從第 1 頁閱讀"
    summary.isActive && summary.done == 0 -> "依序翻譯中，可繼續拍攝下一頁"
    !summary.isActive && summary.failed > 0 -> "部分頁面待重試，點擊右側查看"
    else -> "全部翻譯完成，點右側開始閱讀"
}
