package com.mangalens.app

import com.mangalens.app.service.BackgroundNotificationFormatter
import com.mangalens.app.service.BackgroundQueueStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class BackgroundNotificationFormatterTest {

    @Test
    fun formatsSingleAndMultiPageProgressWithoutTechnicalJargon() {
        val single = BackgroundQueueStatus(isRunning = true, total = 1, done = 0)
        assertEquals("KomaPop 背景翻譯中", BackgroundNotificationFormatter.formatProgressTitle(single))
        assertEquals("正在翻譯漫畫頁面...", BackgroundNotificationFormatter.formatProgressText(single))

        val multi = BackgroundQueueStatus(isRunning = true, total = 8, done = 3)
        val multiText = BackgroundNotificationFormatter.formatProgressText(multi)
        assertEquals("已完成 3 / 8 頁（逐頁依序翻譯中）", multiText)
        assertFalse(multiText.contains("gemini", ignoreCase = true))
        assertFalse(multiText.contains("gemma", ignoreCase = true))
    }

    @Test
    fun formatsCompletionForNamedAndUncategorizedBooks() {
        val namedDone = BackgroundQueueStatus(
            isRunning = false,
            bookTitle = "地縛少年花子君",
            total = 5,
            done = 5,
            failed = 0,
        )
        assertEquals("翻譯完成（共 5 頁）", BackgroundNotificationFormatter.formatCompletionTitle(namedDone))
        assertEquals("《地縛少年花子君》已準備好，點擊開始閱讀", BackgroundNotificationFormatter.formatCompletionText(namedDone))

        val defaultDone = BackgroundQueueStatus(
            isRunning = false,
            bookTitle = "快速閱讀（未分類）",
            total = 2,
            done = 2,
            failed = 0,
        )
        assertEquals("已準備好，點擊開始閱讀", BackgroundNotificationFormatter.formatCompletionText(defaultDone))
    }

    @Test
    fun formatsPartialAndTotalFailureStatuses() {
        val partial = BackgroundQueueStatus(
            isRunning = false,
            bookTitle = "葬送的芙莉蓮",
            total = 4,
            done = 3,
            failed = 1,
        )
        assertEquals("翻譯結束（已完成 3 / 4 頁）", BackgroundNotificationFormatter.formatCompletionTitle(partial))
        assertEquals("《葬送的芙莉蓮》有 1 頁待重試，點擊查看", BackgroundNotificationFormatter.formatCompletionText(partial))

        val allFailed = BackgroundQueueStatus(
            isRunning = false,
            bookTitle = "",
            total = 2,
            done = 0,
            failed = 2,
        )
        assertEquals("背景翻譯未完成", BackgroundNotificationFormatter.formatCompletionTitle(allFailed))
        assertEquals("有 2 頁待重試，點擊查看", BackgroundNotificationFormatter.formatCompletionText(allFailed))
    }
}
