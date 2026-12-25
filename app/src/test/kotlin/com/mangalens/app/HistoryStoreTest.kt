package com.mangalens.app

import com.mangalens.app.data.model.BubbleType
import com.mangalens.app.data.model.GlossaryEntry
import com.mangalens.app.data.model.GrammarPoint
import com.mangalens.app.data.model.MangaBubble
import com.mangalens.app.data.model.NormalizedBox
import com.mangalens.app.data.model.PageTranslationStatus
import com.mangalens.app.data.model.SentenceStudyBreakdown
import com.mangalens.app.data.model.TextOrientation
import com.mangalens.app.data.model.VocabItem
import com.mangalens.app.data.storage.HistoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HistoryStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sampleBubble(id: Int, zh: String) = MangaBubble(
        id = id,
        box = NormalizedBox(100, 100, 250, 300),
        type = BubbleType.DIALOGUE,
        orientation = TextOrientation.VERTICAL,
        speaker = "花子君",
        japaneseText = "テスト",
        readingHint = "",
        translatedText = zh,
        note = "",
    )

    @Test
    fun savesPagesChronologicallyAndIsolatesPerBook() {
        val store = HistoryStore(tempFolder.newFolder("history"))
        val p2 = store.saveNewPage(
            bookId = "hanako",
            jpegBytes = byteArrayOf(2, 2, 2),
            isDoublePage = false,
            pageSummary = "第二頁",
            bubbles = listOf(sampleBubble(1, "第二頁台詞")),
            newGlossarySuggestions = emptyList(),
            createdAtMillis = 2000L,
        )
        val p1 = store.saveNewPage(
            bookId = "hanako",
            jpegBytes = byteArrayOf(1, 1, 1),
            isDoublePage = false,
            pageSummary = "第一頁",
            bubbles = listOf(sampleBubble(1, "第一頁台詞")),
            newGlossarySuggestions = listOf(GlossaryEntry("花子くん", "花子君")),
            createdAtMillis = 1000L,
        )
        store.saveNewPage(
            bookId = "jjk",
            jpegBytes = byteArrayOf(3, 3, 3),
            isDoublePage = true,
            pageSummary = "咒術頁",
            bubbles = listOf(sampleBubble(1, "咒術台詞")),
            newGlossarySuggestions = emptyList(),
            createdAtMillis = 3000L,
        )

        val hanakoPages = store.loadPages("hanako")
        assertEquals(2, hanakoPages.size)
        assertEquals(p1.id, hanakoPages[0].id)
        assertEquals(p2.id, hanakoPages[1].id)
        assertTrue(store.resolveImageFile("hanako", p1.imageFileName).exists())

        val counts = store.loadPageCounts(listOf("hanako", "jjk", "empty"))
        assertEquals(2, counts["hanako"])
        assertEquals(1, counts["jjk"])
        assertEquals(0, counts["empty"])
    }

    @Test
    fun updatePageTranslationModifiesInPlaceWithoutDuplicating() {
        val store = HistoryStore(tempFolder.newFolder("history_upd"))
        val saved = store.saveNewPage(
            bookId = "hanako",
            jpegBytes = byteArrayOf(9, 8, 7),
            isDoublePage = false,
            pageSummary = "舊摘要",
            bubbles = listOf(sampleBubble(1, "舊翻譯")),
            newGlossarySuggestions = emptyList(),
            createdAtMillis = 1000L,
        )
        val updated = store.updatePageTranslation(
            bookId = "hanako",
            pageId = saved.id,
            pageSummary = "新摘要",
            bubbles = listOf(sampleBubble(1, "新翻譯")),
            newGlossarySuggestions = emptyList(),
        )
        assertNotNull(updated)
        val pages = store.loadPages("hanako")
        assertEquals(1, pages.size)
        assertEquals("新摘要", pages[0].pageSummary)
        assertEquals("新翻譯", pages[0].bubbles[0].translatedText)
        assertTrue(store.resolveImageFile("hanako", saved.imageFileName).exists())
    }

    @Test
    fun deletePageAndDeleteAllPagesCleanUpFiles() {
        val store = HistoryStore(tempFolder.newFolder("history_del"))
        val p1 = store.saveNewPage(
            bookId = "hanako",
            jpegBytes = byteArrayOf(1, 2, 3),
            isDoublePage = false,
            pageSummary = "s1",
            bubbles = emptyList(),
            newGlossarySuggestions = emptyList(),
            createdAtMillis = 1000L,
        )
        val p2 = store.saveNewPage(
            bookId = "hanako",
            jpegBytes = byteArrayOf(4, 5, 6),
            isDoublePage = false,
            pageSummary = "s2",
            bubbles = emptyList(),
            newGlossarySuggestions = emptyList(),
            createdAtMillis = 2000L,
        )

        val remaining = store.deletePage("hanako", p1.id)
        assertEquals(1, remaining.size)
        assertEquals(p2.id, remaining[0].id)
        assertFalse(store.resolveImageFile("hanako", p1.imageFileName).exists())
        assertTrue(store.resolveImageFile("hanako", p2.imageFileName).exists())

        store.deleteAllPagesForBook("hanako")
        assertEquals(0, store.loadPages("hanako").size)
        assertFalse(store.resolveImageFile("hanako", p2.imageFileName).exists())
    }

    @Test
    fun burstPendingPagesKeepOrderAndResetStuckStates() {
        val store = HistoryStore(tempFolder.newFolder("history_queue"))
        val p1 = store.saveNewPage(
            bookId = "hanako",
            jpegBytes = byteArrayOf(1),
            isDoublePage = false,
            pageSummary = "",
            bubbles = emptyList(),
            newGlossarySuggestions = emptyList(),
            createdAtMillis = 5000L,
            status = PageTranslationStatus.PENDING,
        )
        val p2 = store.saveNewPage(
            bookId = "hanako",
            jpegBytes = byteArrayOf(2),
            isDoublePage = false,
            pageSummary = "",
            bubbles = emptyList(),
            newGlossarySuggestions = emptyList(),
            createdAtMillis = 5000L,
            status = PageTranslationStatus.PENDING,
        )
        assertTrue(p2.createdAtMillis > p1.createdAtMillis)
        assertEquals(PageTranslationStatus.PENDING, p1.effectiveStatus)

        store.updatePageStatus("hanako", p1.id, PageTranslationStatus.TRANSLATING)
        val afterReset = store.resetStuckTranslatingPages("hanako")
        assertEquals(PageTranslationStatus.FAILED, afterReset[0].effectiveStatus)
        assertEquals(PageTranslationStatus.FAILED, afterReset[1].effectiveStatus)
        assertNotNull(afterReset[0].errorMessage)

        store.updatePageTranslation(
            bookId = "hanako",
            pageId = p1.id,
            pageSummary = "完成",
            bubbles = listOf(sampleBubble(1, "好耶")),
            newGlossarySuggestions = emptyList(),
        )
        val afterDone = store.loadPages("hanako")
        assertEquals(PageTranslationStatus.DONE, afterDone[0].effectiveStatus)
        assertNull(afterDone[0].errorMessage)
    }

    @Test
    fun legacyJsonWithoutStatusDefaultsToDone() {
        val root = tempFolder.newFolder("history_legacy")
        val bookDir = File(root, "hanako").apply { mkdirs() }
        val legacyJson = """
            [
              {
                "id": "legacy-1",
                "bookId": "hanako",
                "imageFileName": "legacy-1.jpg",
                "createdAtMillis": 1234,
                "isDoublePage": false,
                "pageSummary": "舊紀錄",
                "bubbles": [],
                "newGlossarySuggestions": []
              }
            ]
        """.trimIndent()
        File(bookDir, "pages.json").writeText(legacyJson, Charsets.UTF_8)

        val store = HistoryStore(root)
        val loaded = store.loadPages("hanako")
        assertEquals(1, loaded.size)
        assertEquals(PageTranslationStatus.DONE, loaded[0].effectiveStatus)
        assertNull(loaded[0].breakdownFor(1))
    }

    @Test
    fun savesAndLoadsStudyBreakdownPerBubble() {
        val store = HistoryStore(tempFolder.newFolder("history_study"))
        val p = store.saveNewPage(
            bookId = "hanako",
            jpegBytes = byteArrayOf(7),
            isDoublePage = false,
            pageSummary = "開場",
            bubbles = listOf(sampleBubble(1, "妳知道嗎？")),
            newGlossarySuggestions = emptyList(),
            createdAtMillis = 1000L,
        )
        val breakdown = SentenceStudyBreakdown(
            fullReading = "しってる？",
            vocabulary = listOf(VocabItem("知ってる", "しってる", "知っている", "動詞", "知道")),
            grammar = listOf(GrammarPoint("～てる", "口語縮略")),
            nuanceNote = "輕鬆口語",
        )
        val updated = store.saveStudyBreakdown("hanako", p.id, 1, breakdown)
        assertNotNull(updated)

        val reloaded = store.loadPages("hanako").first()
        val loadedStudy = reloaded.breakdownFor(1)
        assertNotNull(loadedStudy)
        assertEquals("しってる？", loadedStudy!!.fullReading)
        assertEquals("知っている", loadedStudy.vocabulary[0].baseForm)
        assertNull(reloaded.breakdownFor(2))
    }
}
