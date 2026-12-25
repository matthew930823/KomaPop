package com.mangalens.app.data.api

object StudyPromptBuilder {
    fun build(
        japaneseText: String,
        translatedText: String,
        speaker: String = "",
        bookTitle: String = "",
    ): MangaPromptPair {
        val systemPrompt = buildString {
            appendLine("你是親切且精通日本漫畫口語的台灣繁體中文日文老師。請用淺顯易懂的繁中，拆解一句日本漫畫台詞的讀音、重點單字與文法。")
            appendLine("1. 挑出 2 到 6 個最值得學習的單字或慣用語（略過純標點符號）。")
            appendLine("2. 若遇到漫畫常見口語縮寫或變化（如 知ってる→知っている、～ちゃう→～てしまう、～んだって→～のだそうだ、じゃ→では），請務必在 base_form 填寫辭書原形／還原形，並在 note 用 1 句短話解釋。")
            appendLine("3. 挑出 1 到 3 個本句關鍵文法或句尾語氣（例如 ～と、～んだって、～てあげる、命令形、疑問語尾等）。")
            appendLine("4. 只輸出單行精簡 JSON（勿換行、勿縮排、勿加 Markdown 標記），省略空白或與 surface 相同的欄位。")
        }.trim()

        val userPrompt = buildString {
            if (bookTitle.isNotBlank()) {
                appendLine("作品：《$bookTitle》")
            }
            if (speaker.isNotBlank()) {
                appendLine("角色：$speaker")
            }
            appendLine("日文原文：$japaneseText")
            if (translatedText.isNotBlank()) {
                appendLine("參考中譯：$translatedText")
            }
            appendLine("請嚴格依下列單行 JSON 結構回傳：")
            appendLine("""{"full_reading":"整句平假名讀音（詞間加空格）","vocabulary":[{"surface":"原文寫法","reading":"平假名","base_form":"辭書原形或口語還原（相同可略）","pos":"詞性","meaning":"繁中意思","note":"口語縮寫或用法備註（無可略）"}],"grammar":[{"pattern":"句型或語尾","explanation":"白話繁中說明"}],"nuance":"一句話說明角色語氣或口語習慣（無可略）"}""")
        }.trim()

        return MangaPromptPair(systemPrompt = systemPrompt, userPrompt = userPrompt)
    }
}
