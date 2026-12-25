package com.mangalens.app.service

data class BackgroundQueueStatus(
    val isRunning: Boolean = false,
    val bookId: String = "",
    val bookTitle: String = "",
    val total: Int = 0,
    val done: Int = 0,
    val failed: Int = 0,
    val firstPageId: String? = null,
)

object BackgroundNotificationFormatter {
    fun formatProgressTitle(status: BackgroundQueueStatus): String = "KomaPop 背景翻譯中"

    fun formatProgressText(status: BackgroundQueueStatus): String {
        return if (status.total > 1) {
            "已完成 ${status.done} / ${status.total} 頁（逐頁依序翻譯中）"
        } else {
            "正在翻譯漫畫頁面..."
        }
    }

    fun formatCompletionTitle(status: BackgroundQueueStatus): String {
        return when {
            status.failed > 0 && status.done > 0 ->
                "翻譯結束（已完成 ${status.done} / ${status.total} 頁）"
            status.failed > 0 && status.done == 0 ->
                "背景翻譯未完成"
            else ->
                "翻譯完成（共 ${status.total} 頁）"
        }
    }

    fun formatCompletionText(status: BackgroundQueueStatus): String {
        val prefix = if (status.bookTitle.isNotBlank() && status.bookTitle != "快速閱讀（未分類）") {
            "《${status.bookTitle}》"
        } else {
            ""
        }
        return if (status.failed > 0) {
            "${prefix}有 ${status.failed} 頁待重試，點擊查看"
        } else {
            "${prefix}已準備好，點擊開始閱讀"
        }
    }
}
