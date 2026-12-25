package com.mangalens.app

import com.mangalens.app.data.api.MangaResponseParser
import com.mangalens.app.data.api.ParsedApiResponse
import com.mangalens.app.data.model.BubbleType
import com.mangalens.app.data.model.TextOrientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaResponseParserTest {

    @Test
    fun skipsThoughtPartsAndParsesFinalJsonBlock() {
        val apiJson = """
            {
              "candidates": [
                {
                  "finishReason": "STOP",
                  "content": {
                    "parts": [
                      {
                        "thought": true,
                        "text": "Let me analyze the manga bubbles carefully: { \"fake\": true }"
                      },
                      {
                        "text": "```json\n{\"page_summary\":\"兩人相遇\",\"bubbles\":[{\"id\":2,\"box_2d\":[500,100,650,250],\"type\":\"THOUGHT\",\"orientation\":\"VERTICAL\",\"speaker\":\"主角\",\"jp\":\"まさか…\",\"reading\":\"\",\"zh\":\"難道說…\",\"note\":\"驚訝\"},{\"id\":1,\"box_2d\":[100,700,300,850],\"type\":\"DIALOGUE\",\"orientation\":\"VERTICAL\",\"speaker\":\"對手\",\"jp\":\"来たな\",\"reading\":\"\",\"zh\":\"你終於來了\",\"note\":\"\"}],\"new_glossary\":[{\"original\":\"黒崎\",\"translated\":\"黑崎\",\"note\":\"主角姓氏\"}]}\n```"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = MangaResponseParser.parseGenerateContentResponse(apiJson)
        assertTrue(parsed is ParsedApiResponse.Success)
        val page = (parsed as ParsedApiResponse.Success).page
        assertEquals("兩人相遇", page.pageSummary)
        assertEquals(2, page.bubbles.size)
        assertEquals(1, page.bubbles[0].id)
        assertEquals("你終於來了", page.bubbles[0].translatedText)
        assertEquals(BubbleType.DIALOGUE, page.bubbles[0].type)
        assertEquals(2, page.bubbles[1].id)
        assertEquals(BubbleType.THOUGHT, page.bubbles[1].type)
        assertEquals(TextOrientation.VERTICAL, page.bubbles[1].orientation)
        assertEquals(1, page.newGlossarySuggestions.size)
        assertEquals("黑崎", page.newGlossarySuggestions[0].translated)
    }

    @Test
    fun clampsOutOfRangeBoxesAndDropsDegenerateEntries() {
        val rawText = """
            以下是翻譯結果：
            {
              "page_summary": "測試頁",
              "bubbles": [
                {
                  "id": 1,
                  "box_2d": [-20, 950, 120, 1080],
                  "type": "SFX",
                  "orientation": "HORIZONTAL",
                  "jp": "ドン",
                  "zh": "轟！"
                },
                {
                  "id": 2,
                  "box_2d": [300, 300, 302, 400],
                  "type": "DIALOGUE",
                  "jp": "無效高度",
                  "zh": "應被過濾"
                }
              ],
              "new_glossary": []
            }
            希望有幫助！
        """.trimIndent()

        val parsed = MangaResponseParser.parseMangaPayloadJson(rawText)
        assertTrue(parsed is ParsedApiResponse.Success)
        val page = (parsed as ParsedApiResponse.Success).page
        assertEquals(1, page.bubbles.size)
        val box = page.bubbles[0].box
        assertEquals(0, box.ymin)
        assertEquals(950, box.xmin)
        assertEquals(120, box.ymax)
        assertEquals(1000, box.xmax)
        assertEquals(BubbleType.SFX, page.bubbles[0].type)
        assertEquals(TextOrientation.HORIZONTAL, page.bubbles[0].orientation)
    }

    @Test
    fun reportsSafetyBlockWhenContentIsEmpty() {
        val apiJson = """
            {
              "candidates": [
                {
                  "finishReason": "SAFETY",
                  "content": { "parts": [] }
                }
              ]
            }
        """.trimIndent()

        val parsed = MangaResponseParser.parseGenerateContentResponse(apiJson)
        assertTrue(parsed is ParsedApiResponse.Blocked)
        assertEquals("SAFETY", (parsed as ParsedApiResponse.Blocked).finishReason)
    }

    @Test
    fun parsesCompactSingleLineJsonWithOmittedOptionalFields() {
        val compact = """{"page_summary":"主角驚覺異狀","bubbles":[{"id":1,"box_2d":[100,600,300,800],"orientation":"VERTICAL","jp":"なんだって!?","zh":"你說什麼！？"}]}"""
        val parsed = MangaResponseParser.parseMangaPayloadJson(compact)
        assertTrue(parsed is ParsedApiResponse.Success)
        val page = (parsed as ParsedApiResponse.Success).page
        assertEquals("主角驚覺異狀", page.pageSummary)
        assertEquals(1, page.bubbles.size)
        val bubble = page.bubbles[0]
        assertEquals(BubbleType.DIALOGUE, bubble.type)
        assertEquals("", bubble.speaker)
        assertEquals("", bubble.readingHint)
        assertEquals("", bubble.note)
        assertEquals("なんだって!?", bubble.japaneseText)
        assertEquals("你說什麼！？", bubble.translatedText)
        assertTrue(page.newGlossarySuggestions.isEmpty())
    }
}
