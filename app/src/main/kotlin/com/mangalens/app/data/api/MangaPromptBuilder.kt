package com.mangalens.app.data.api

import com.mangalens.app.data.catalog.MangaTitleCatalog
import com.mangalens.app.data.model.AppPreferences
import com.mangalens.app.data.model.MangaBook

data class MangaPromptPair(
    val systemPrompt: String,
    val userPrompt: String,
)

object MangaPromptBuilder {
    fun build(
        book: MangaBook,
        isDoublePage: Boolean,
        includeSfx: Boolean = true,
    ): MangaPromptPair {
        val systemPrompt = buildString {
            appendLine("你是資深台灣繁體中文日本漫畫單行本翻譯師與嵌字助理。請依照片中的分鏡、角色表情與動作翻譯。")
            appendLine("1. 風格：${book.style.promptGuidance} 譯文精簡自然、盡量貼合原框字數，避免冗長擠爆氣泡。")
            appendLine("2. 順序：日本漫畫由右到左、由上到下編號 id（從 1 開始）。")
            if (isDoublePage) {
                appendLine("   ※ 跨頁雙頁：請先完整閱讀並編號「右頁」所有氣泡，再接著編號「左頁」。")
            }
            appendLine("3. 振假名：忽略單純標示讀音的小假名；若為雙關／当て字才在 reading 與 note 簡短補充。")
            appendLine("4. 主詞與口吻：依畫面補全省略主詞，維持角色年齡與個性語氣。")
            if (includeSfx) {
                appendLine("5. 類別（type）：DIALOGUE（預設可省略）、THOUGHT、NARRATION、HANDWRITTEN、SFX（SFX 僅收錄關鍵具劇情意義的擬聲詞，勿過度雜亂）。")
            } else {
                appendLine("5. 略過背景擬聲詞／狀聲詞（SFX），只翻譯對話、內心、旁白與手寫文字。類別（type）：DIALOGUE（預設可省略）、THOUGHT、NARRATION、HANDWRITTEN。")
            }
            appendLine("6. 座標 box_2d：[ymin,xmin,ymax,xmax]（0~1000 整數，左緣 xmin=0、右緣 xmax=1000、頂緣 ymin=0、底緣 ymax=1000），必須精準對應圖片中該段日文實際位置並完整包住文字與振假名；跨越多分格時，左側分格的 xmin 必小於右側分格，切勿把不同分格的氣泡重疊在同一區座標，也勿包入黑框線或人臉。方向 orientation 填 VERTICAL 或 HORIZONTAL。")
            appendLine("7. 只輸出單行精簡 JSON（勿換行、勿縮排、勿加 Markdown 標記），省略空白或預設欄位以加速輸出。")
        }.trim()

        val userPrompt = buildString {
            appendLine("書名：${book.title}｜模式：${if (isDoublePage) "跨頁雙頁" else "單頁"}")
            if (book.id != AppPreferences.DEFAULT_BOOK_ID && book.title.isNotBlank()) {
                val matchedEntry = MangaTitleCatalog.findEntryForBookTitle(book.title)
                val jpSuffix = if (matchedEntry != null) "（日文原名：${matchedEntry.jpTitle}）" else ""
                appendLine("※ 本次翻譯作品為《${book.title}》$jpSuffix。請優先採用台灣正版單行本（東立／尖端／青文等）慣用的角色譯名、專有名詞、招式名稱與角色語氣。")
            }
            if (book.glossary.isNotEmpty()) {
                appendLine("詞彙表（維持一致）：")
                book.glossary.take(60).forEach { entry ->
                    val noteSuffix = if (entry.note.isNotBlank()) "（${entry.note}）" else ""
                    appendLine("- ${entry.original} => ${entry.translated}$noteSuffix")
                }
            }
            if (book.recentSummaries.isNotEmpty()) {
                appendLine("前幾頁摘要：")
                book.recentSummaries.forEachIndexed { idx, summary ->
                    appendLine("${idx + 1}. $summary")
                }
            }
            appendLine("回傳格式（單行精簡 JSON）：")
            appendLine("""{"page_summary":"20字內單句簡述","bubbles":[{"id":1,"box_2d":["ymin","xmin","ymax","xmax"],"orientation":"VERTICAL","jp":"乾淨日文原文","zh":"自然台灣繁中翻譯"}]}""")
            appendLine("※ box_2d 請填入實際 0~1000 整數座標（嚴格依每個氣泡在原圖中的真實位置，不可照抄範例或把多個分格堆在一起）。")
            appendLine("欄位省略規則：")
            appendLine("- type：一般對話（DIALOGUE）請直接省略；僅 THOUGHT/NARRATION/HANDWRITTEN${if (includeSfx) "/SFX" else ""} 才輸出。")
            appendLine("- speaker、reading、note：無明確內容時直接省略，勿輸出空字串（note 僅在雙關或關鍵文化梗時填寫且限 15 字內）。")
            appendLine("- new_glossary：本頁無重要新角色名或專有名詞時直接省略（若有則回傳 [{\"original\":\"日文\",\"translated\":\"繁中譯名\",\"note\":\"簡短特徵\"}]）。")
            appendLine("- page_summary 限 1 句 20 字以內；jp 務必保留乾淨日文原文（供語音朗讀）。無文字時回傳 {\"page_summary\":\"\",\"bubbles\":[]}。")
        }.trim()

        return MangaPromptPair(systemPrompt = systemPrompt, userPrompt = userPrompt)
    }
}
