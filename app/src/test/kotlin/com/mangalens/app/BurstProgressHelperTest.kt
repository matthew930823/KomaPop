package com.mangalens.app

import com.mangalens.app.data.model.PageTranslationStatus
import com.mangalens.app.data.model.TranslatedPageRecord
import com.mangalens.app.data.queue.buildQueuePillSubtitle
import com.mangalens.app.data.queue.computeBurstProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BurstProgressHelperTest {

    private fun rec(id: String, status: PageTranslationStatus?) = TranslatedPageRecord(
        id = id,
        bookId = "hanako",
        imageFileName = "$id.jpg",
        createdAtMillis = 1000L,
        isDoublePage = false,
        pageSummary = "",
        bubbles = emptyList(),
        status = status,
    )

    @Test
    fun emptyBatchProducesInactiveEmptySummary() {
        val summary = computeBurstProgress(emptyList(), emptyList())
        assertFalse(summary.hasPages)
        assertFalse(summary.isActive)
        assertEquals(0, summary.total)
        assertNull(summary.firstPageId)
        assertNull(summary.latestPageId)
    }

    @Test
    fun countsActivePartialAndIgnoresDeletedPages() {
        val bookPages = listOf(
            rec("p1", PageTranslationStatus.DONE),
            rec("p2", PageTranslationStatus.DONE),
            rec("p3", PageTranslationStatus.TRANSLATING),
            rec("p4", PageTranslationStatus.PENDING),
            // p5 was deleted
        )
        val summary = computeBurstProgress(listOf("p1", "p2", "p3", "p4", "p5"), bookPages)
        assertTrue(summary.hasPages)
        assertTrue(summary.isActive)
        assertEquals(4, summary.total)
        assertEquals(2, summary.done)
        assertEquals(1, summary.translating)
        assertEquals(1, summary.pending)
        assertEquals(0, summary.failed)
        assertEquals("p1", summary.firstPageId)
        assertEquals("p4", summary.latestPageId)
        assertEquals("依序翻譯中，可先從第 1 頁閱讀", buildQueuePillSubtitle(summary))
    }

    @Test
    fun zeroDoneActiveShowsKeepShootingSubtitle() {
        val bookPages = listOf(
            rec("p1", PageTranslationStatus.TRANSLATING),
            rec("p2", PageTranslationStatus.PENDING),
        )
        val summary = computeBurstProgress(listOf("p1", "p2"), bookPages)
        assertTrue(summary.isActive)
        assertEquals("依序翻譯中，可繼續拍攝下一頁", buildQueuePillSubtitle(summary))
    }

    @Test
    fun completedAndPartialFailedSubtitles() {
        val allDone = computeBurstProgress(
            listOf("p1", "p2"),
            listOf(rec("p1", null), rec("p2", PageTranslationStatus.DONE)),
        )
        assertFalse(allDone.isActive)
        assertEquals(2, allDone.done)
        assertEquals("全部翻譯完成，點右側開始閱讀", buildQueuePillSubtitle(allDone))

        val partialFail = computeBurstProgress(
            listOf("p1", "p2"),
            listOf(rec("p1", PageTranslationStatus.DONE), rec("p2", PageTranslationStatus.FAILED)),
        )
        assertFalse(partialFail.isActive)
        assertEquals(1, partialFail.failed)
        assertEquals("部分頁面待重試，點擊右側查看", buildQueuePillSubtitle(partialFail))
    }
}
