package com.mangalens.app

import com.mangalens.app.data.api.ParsedStudyResponse
import com.mangalens.app.data.api.StudyPromptBuilder
import com.mangalens.app.data.api.StudyResponseParser
import com.mangalens.app.data.model.SavedVocabCard
import com.mangalens.app.data.storage.VocabStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StudyBreakdownTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun studyPromptIncludesContractionRuleAndSentence() {
        val pair = StudyPromptBuilder.build(
            japaneseText = "ねえ知ってる？",
            translatedText = "吶，妳知道嗎？",
            speaker = "少女",
            bookTitle = "地縛少年花子君",
        )
        assertTrue(pair.systemPrompt.contains("base_form"))
        assertTrue(pair.systemPrompt.contains("單行精簡 JSON"))
        assertTrue(pair.userPrompt.contains("ねえ知ってる？"))
        assertTrue(pair.userPrompt.contains("地縛少年花子君"))
        assertTrue(pair.userPrompt.contains("吶，妳知道嗎？"))
    }

    @Test
    fun studyResponseParserSkipsThoughtAndParsesVocabAndGrammar() {
        val apiJson = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "thought": true, "text": "thinking {bad}" },
                      {
                        "text": "{\"full_reading\":\"ねぇ しってる？\",\"vocabulary\":[{\"surface\":\"知ってる\",\"reading\":\"しってる\",\"base_form\":\"知っている\",\"pos\":\"動詞\",\"meaning\":\"知道\",\"note\":\"口語省略 い\"},{\"surface\":\"ねぇ\",\"reading\":\"ねぇ\",\"pos\":\"感嘆詞\",\"meaning\":\"吶、欸\"}],\"grammar\":[{\"pattern\":\"～てる（←～ている）\",\"explanation\":\"漫畫常見口語縮略，表示持續狀態。\"}],\"nuance\":\"女生輕鬆發問的語氣。\"}"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = StudyResponseParser.parseGenerateContentResponse(apiJson)
        assertTrue(parsed is ParsedStudyResponse.Success)
        val b = (parsed as ParsedStudyResponse.Success).breakdown
        assertEquals("ねぇ しってる？", b.fullReading)
        assertEquals(2, b.vocabulary.size)
        assertEquals("知っている", b.vocabulary[0].baseForm)
        assertEquals("口語省略 い", b.vocabulary[0].note)
        assertEquals("", b.vocabulary[1].baseForm)
        assertEquals(1, b.grammar.size)
        assertEquals("女生輕鬆發問的語氣。", b.nuanceNote)
    }

    @Test
    fun vocabStoreTogglesDedupOrderDeleteAndClear() {
        val store = VocabStore(tempFolder.newFolder("vocab"))
        val c1 = SavedVocabCard(
            id = "id-1",
            surface = "知ってる",
            reading = "しってる",
            baseForm = "知っている",
            partOfSpeech = "動詞",
            meaning = "知道",
            exampleJp = "ねえ知ってる？",
            exampleZh = "妳知道嗎？",
            bookTitle = "地縛少年花子君",
            createdAtMillis = 1000L,
        )
        val c2 = SavedVocabCard(
            id = "id-2",
            surface = "不思議",
            reading = "ふしぎ",
            baseForm = "不思議",
            partOfSpeech = "な形容詞",
            meaning = "不可思議",
            createdAtMillis = 2000L,
        )

        val (after1, saved1) = store.toggleSave(c1)
        assertTrue(saved1)
        assertEquals(1, after1.size)

        val (after2, saved2) = store.toggleSave(c2)
        assertTrue(saved2)
        assertEquals(2, after2.size)
        // Newest first
        assertEquals("id-2", after2[0].id)
        assertEquals("id-1", after2[1].id)

        // Toggling same word (matching baseForm + reading) unsaves it
        val dupOfC1 = c1.copy(id = "id-new-dup")
        val (afterUnsave, savedDup) = store.toggleSave(dupOfC1)
        assertFalse(savedDup)
        assertEquals(1, afterUnsave.size)
        assertEquals("id-2", afterUnsave[0].id)

        val afterDelete = store.delete("id-2")
        assertTrue(afterDelete.isEmpty())

        store.toggleSave(c2)
        assertTrue(store.clearAll().isEmpty())
    }
}
