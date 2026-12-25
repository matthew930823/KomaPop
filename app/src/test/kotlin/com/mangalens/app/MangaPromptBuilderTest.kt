package com.mangalens.app

import com.mangalens.app.data.api.MangaPromptBuilder
import com.mangalens.app.data.model.AppPreferences
import com.mangalens.app.data.model.GlossaryEntry
import com.mangalens.app.data.model.MangaBook
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaPromptBuilderTest {

    @Test
    fun injectsOfficialTaiwanLocalizationGuidanceForNamedMangaBook() {
        val book = MangaBook(
            id = "jjk-1",
            title = "咒術迴戰 第1集",
            glossary = listOf(GlossaryEntry("五条悟", "五條悟", "最強術師")),
            recentSummaries = listOf("虎杖撿到了詛咒手指。"),
        )
        val prompt = MangaPromptBuilder.build(book, isDoublePage = false)
        assertTrue(prompt.userPrompt.contains("《咒術迴戰 第1集》"))
        assertTrue(prompt.userPrompt.contains("台灣正版單行本"))
        assertTrue(prompt.userPrompt.contains("五条悟 => 五條悟"))
        assertTrue(prompt.userPrompt.contains("虎杖撿到了詛咒手指。"))
    }

    @Test
    fun omitsSpecificSeriesGuidanceForDefaultUncategorizedBook() {
        val defaultBook = MangaBook(
            id = AppPreferences.DEFAULT_BOOK_ID,
            title = "快速閱讀（未分類）",
        )
        val prompt = MangaPromptBuilder.build(defaultBook, isDoublePage = false)
        assertFalse(prompt.userPrompt.contains("本次翻譯作品為《"))
    }

    @Test
    fun doublePageModeInstructsReadingRightPageBeforeLeftPage() {
        val book = MangaBook(id = "frieren", title = "葬送的芙莉蓮")
        val prompt = MangaPromptBuilder.build(book, isDoublePage = true)
        assertTrue(prompt.systemPrompt.contains("右頁"))
        assertTrue(prompt.systemPrompt.contains("左頁"))
        assertTrue(prompt.userPrompt.contains("跨頁雙頁"))
    }

    @Test
    fun disablingSfxInstructsSkippingBackgroundSoundEffects() {
        val book = MangaBook(id = "hanako", title = "地縛少年花子君")
        val prompt = MangaPromptBuilder.build(book, isDoublePage = false, includeSfx = false)
        assertTrue(prompt.systemPrompt.contains("略過背景擬聲詞"))
        assertFalse(prompt.userPrompt.contains("/SFX"))
    }

    @Test
    fun instructsCompactSingleLineJsonAndOmissionOfEmptyFields() {
        val book = MangaBook(id = "hanako", title = "地縛少年花子君")
        val prompt = MangaPromptBuilder.build(book, isDoublePage = false)
        assertTrue(prompt.systemPrompt.contains("單行精簡 JSON"))
        assertTrue(prompt.userPrompt.contains("省略規則"))
        assertTrue(prompt.userPrompt.contains("直接省略"))
    }

    @Test
    fun avoidsHardcodedNumericCoordinatesInSchemaExample() {
        val book = MangaBook(id = "hanako", title = "地縛少年花子君")
        val prompt = MangaPromptBuilder.build(book, isDoublePage = false)
        assertTrue(prompt.userPrompt.contains("""["ymin","xmin","ymax","xmax"]"""))
        assertFalse(prompt.userPrompt.contains("680,290,810"))
    }
}
