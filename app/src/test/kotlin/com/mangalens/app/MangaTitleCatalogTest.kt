package com.mangalens.app

import com.mangalens.app.data.api.MangaPromptBuilder
import com.mangalens.app.data.catalog.MangaTitleCatalog
import com.mangalens.app.data.model.MangaBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaTitleCatalogTest {

    @Test
    fun catalogHasAtLeast280UniqueEntries() {
        val entries = MangaTitleCatalog.entries
        assertTrue("Expected >= 280 entries, got ${entries.size}", entries.size >= 280)
        assertEquals(entries.size, entries.map { it.zhTitle }.toSet().size)
    }

    @Test
    fun findsHanakoKunAndEnrichesPrompt() {
        val results = MangaTitleCatalog.search("花子君")
        assertTrue(results.any { it.zhTitle == "地縛少年花子君" })
        assertEquals("地縛少年花子君", results.first().zhTitle)

        val prompt = MangaPromptBuilder.build(
            MangaBook(id = "hanako", title = "地縛少年花子君 第1集"),
            isDoublePage = false,
        )
        assertTrue(prompt.userPrompt.contains("日文原名：地縛少年花子くん"))
    }

    @Test
    fun searchesByChinesePrefixAliasAndJapaneseVariant() {
        val frieren = MangaTitleCatalog.search("葬送")
        assertTrue(frieren.any { it.zhTitle == "葬送的芙莉蓮" })

        val onePiece = MangaTitleCatalog.search("海賊王")
        assertEquals("航海王", onePiece.first().zhTitle)

        val chainsaw = MangaTitleCatalog.search("電鋸人")
        assertEquals("鏈鋸人", chainsaw.first().zhTitle)

        val jjkAlias = MangaTitleCatalog.search("JJK")
        assertEquals("咒術迴戰", jjkAlias.first().zhTitle)

        val jjkJp = MangaTitleCatalog.search("呪術")
        assertEquals("咒術迴戰", jjkJp.first().zhTitle)

        val conanJp = MangaTitleCatalog.search("コナン")
        assertEquals("名偵探柯南", conanJp.first().zhTitle)
    }

    @Test
    fun findEntryForBookTitleAndPromptEnrichment() {
        val entry = MangaTitleCatalog.findEntryForBookTitle("咒術迴戰 第1集")
        assertNotNull(entry)
        assertEquals("呪術廻戦", entry?.jpTitle)

        val prompt = MangaPromptBuilder.build(
            MangaBook(id = "jjk", title = "咒術迴戰 第1集"),
            isDoublePage = false,
        )
        assertTrue(prompt.userPrompt.contains("日文原名：呪術廻戦"))
    }
}
