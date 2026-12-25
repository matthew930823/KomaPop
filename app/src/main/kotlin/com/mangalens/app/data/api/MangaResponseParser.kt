package com.mangalens.app.data.api

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.mangalens.app.data.model.BubbleType
import com.mangalens.app.data.model.GlossaryEntry
import com.mangalens.app.data.model.MangaBubble
import com.mangalens.app.data.model.NormalizedBox
import com.mangalens.app.data.model.ParsedMangaPage
import com.mangalens.app.data.model.TextOrientation

sealed interface ParsedApiResponse {
    data class Success(val page: ParsedMangaPage) : ParsedApiResponse
    data class Blocked(val finishReason: String, val message: String) : ParsedApiResponse
    data class ParseError(val message: String) : ParsedApiResponse
}

object MangaResponseParser {

    fun parseGenerateContentResponse(rawResponseBody: String): ParsedApiResponse {
        val root = runCatching { JsonParser.parseString(rawResponseBody).asJsonObject }
            .getOrElse { return ParsedApiResponse.ParseError("回應不是合法 JSON：${it.message}") }

        val promptFeedback = root.getAsJsonObject("promptFeedback")
        val blockReason = promptFeedback?.getStringOrNull("blockReason")
        if (!blockReason.isNullOrBlank()) {
            return ParsedApiResponse.Blocked(
                finishReason = blockReason,
                message = "模型安全過濾阻擋了此圖片（$blockReason），可嘗試重拍局部或切換其他模型。",
            )
        }

        val candidates = root.getAsJsonArray("candidates")
        if (candidates == null || candidates.size() == 0) {
            return ParsedApiResponse.ParseError("模型沒有回傳任何候選結果（candidates 為空）。")
        }

        val firstCandidate = candidates[0].asJsonObject
        val finishReason = firstCandidate.getStringOrNull("finishReason") ?: ""
        val content = firstCandidate.getAsJsonObject("content")
        val parts = content?.getAsJsonArray("parts")

        val textBuilder = StringBuilder()
        if (parts != null) {
            for (el in parts) {
                if (!el.isJsonObject) continue
                val partObj = el.asJsonObject
                val isThought = partObj.get("thought")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
                if (isThought) continue
                val text = partObj.getStringOrNull("text")
                if (!text.isNullOrEmpty()) {
                    textBuilder.append(text)
                }
            }
        }

        val combinedText = textBuilder.toString().trim()
        if (combinedText.isEmpty()) {
            if (finishReason in setOf("SAFETY", "PROHIBITED_CONTENT", "RECITATION", "BLOCKLIST", "SPII")) {
                return ParsedApiResponse.Blocked(
                    finishReason = finishReason,
                    message = "此頁漫畫觸發了模型安全過濾（$finishReason），可改用其他模型或調整構圖重試。",
                )
            }
            return ParsedApiResponse.ParseError("模型回傳內容為空（finishReason=$finishReason）。")
        }

        return parseMangaPayloadJson(combinedText)
    }

    fun parseMangaPayloadJson(rawModelText: String): ParsedApiResponse {
        val extracted = extractJsonObject(rawModelText)
            ?: return ParsedApiResponse.ParseError("無法從模型回覆中擷取 JSON 區塊。")

        val obj = runCatching { JsonParser.parseString(extracted).asJsonObject }
            .getOrElse { return ParsedApiResponse.ParseError("解析漫畫翻譯 JSON 失敗：${it.message}") }

        val pageSummary = obj.getStringOrNull("page_summary")?.trim().orEmpty()

        val bubblesRaw = obj.getAsJsonArray("bubbles")
        val parsedBubbles = mutableListOf<MangaBubble>()
        if (bubblesRaw != null) {
            bubblesRaw.forEachIndexed { idx, element ->
                if (!element.isJsonObject) return@forEachIndexed
                val b = element.asJsonObject
                val box = parseBox(b.get("box_2d")) ?: return@forEachIndexed
                if (!box.isValid()) return@forEachIndexed

                val zh = b.getStringOrNull("zh")?.trim().orEmpty()
                val jp = b.getStringOrNull("jp")?.trim().orEmpty()
                if (zh.isEmpty() && jp.isEmpty()) return@forEachIndexed

                val id = b.getIntOrNull("id") ?: (idx + 1)
                val type = parseBubbleType(b.getStringOrNull("type"))
                val orientation = parseOrientation(b.getStringOrNull("orientation"), box)
                val speaker = b.getStringOrNull("speaker")?.trim().orEmpty()
                val reading = b.getStringOrNull("reading")?.trim().orEmpty()
                val note = b.getStringOrNull("note")?.trim().orEmpty()

                parsedBubbles += MangaBubble(
                    id = id,
                    box = box.clamped(),
                    type = type,
                    orientation = orientation,
                    speaker = speaker,
                    japaneseText = jp,
                    readingHint = reading,
                    translatedText = zh.ifEmpty { jp },
                    note = note,
                )
            }
        }

        val sortedBubbles = parsedBubbles
            .sortedBy { it.id }
            .mapIndexed { index, bubble -> bubble.copy(id = index + 1) }

        val glossaryList = mutableListOf<GlossaryEntry>()
        val glossaryRaw = obj.getAsJsonArray("new_glossary")
        if (glossaryRaw != null) {
            for (el in glossaryRaw) {
                if (!el.isJsonObject) continue
                val g = el.asJsonObject
                val orig = g.getStringOrNull("original")?.trim().orEmpty()
                val trans = g.getStringOrNull("translated")?.trim().orEmpty()
                val note = g.getStringOrNull("note")?.trim().orEmpty()
                if (orig.isNotEmpty() && trans.isNotEmpty()) {
                    glossaryList += GlossaryEntry(original = orig, translated = trans, note = note)
                }
            }
        }

        return ParsedApiResponse.Success(
            ParsedMangaPage(
                pageSummary = pageSummary,
                bubbles = sortedBubbles,
                newGlossarySuggestions = glossaryList.distinctBy { it.original },
            ),
        )
    }

    internal fun extractJsonObject(text: String): String? {
        var cleaned = text.trim()
        if (cleaned.startsWith("```")) {
            val firstNewline = cleaned.indexOf('\n')
            if (firstNewline != -1) {
                cleaned = cleaned.substring(firstNewline + 1)
            }
            val lastFence = cleaned.lastIndexOf("```")
            if (lastFence != -1) {
                cleaned = cleaned.substring(0, lastFence)
            }
            cleaned = cleaned.trim()
        }

        val start = cleaned.indexOf('{')
        if (start == -1) return null

        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until cleaned.length) {
            val c = cleaned[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\' && inString) {
                escaped = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (c == '{') {
                    depth++
                } else if (c == '}') {
                    depth--
                    if (depth == 0) {
                        return cleaned.substring(start, i + 1)
                    }
                }
            }
        }

        val lastBrace = cleaned.lastIndexOf('}')
        return if (lastBrace > start) cleaned.substring(start, lastBrace + 1) else null
    }

    private fun parseBox(element: JsonElement?): NormalizedBox? {
        if (element == null || !element.isJsonArray) return null
        val arr = element.asJsonArray
        if (arr.size() < 4) return null
        val nums = (0 until 4).map { idx ->
            runCatching { arr[idx].asDouble.toInt() }.getOrNull() ?: return null
        }
        val ymin = minOf(nums[0], nums[2])
        val ymax = maxOf(nums[0], nums[2])
        val xmin = minOf(nums[1], nums[3])
        val xmax = maxOf(nums[1], nums[3])
        return NormalizedBox(ymin = ymin, xmin = xmin, ymax = ymax, xmax = xmax).clamped()
    }

    private fun parseBubbleType(raw: String?): BubbleType {
        return when (raw?.trim()?.uppercase()) {
            "DIALOGUE" -> BubbleType.DIALOGUE
            "THOUGHT" -> BubbleType.THOUGHT
            "NARRATION" -> BubbleType.NARRATION
            "SFX" -> BubbleType.SFX
            "HANDWRITTEN" -> BubbleType.HANDWRITTEN
            else -> BubbleType.DIALOGUE
        }
    }

    private fun parseOrientation(raw: String?, box: NormalizedBox): TextOrientation {
        return when (raw?.trim()?.uppercase()) {
            "VERTICAL" -> TextOrientation.VERTICAL
            "HORIZONTAL" -> TextOrientation.HORIZONTAL
            else -> if (box.aspectRatio > 1.35f) TextOrientation.HORIZONTAL else TextOrientation.VERTICAL
        }
    }

    private fun JsonObject.getStringOrNull(key: String): String? {
        val el = get(key) ?: return null
        if (el.isJsonNull || !el.isJsonPrimitive) return null
        return runCatching { el.asString }.getOrNull()
    }

    private fun JsonObject.getIntOrNull(key: String): Int? {
        val el = get(key) ?: return null
        if (el.isJsonNull || !el.isJsonPrimitive) return null
        return runCatching { el.asInt }.getOrNull()
    }
}
