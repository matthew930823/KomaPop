package com.mangalens.app.data.api

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.mangalens.app.data.model.GrammarPoint
import com.mangalens.app.data.model.SentenceStudyBreakdown
import com.mangalens.app.data.model.VocabItem

sealed interface ParsedStudyResponse {
    data class Success(val breakdown: SentenceStudyBreakdown) : ParsedStudyResponse
    data class Error(val message: String) : ParsedStudyResponse
}

object StudyResponseParser {

    fun parseGenerateContentResponse(rawResponseBody: String): ParsedStudyResponse {
        val root = runCatching { JsonParser.parseString(rawResponseBody).asJsonObject }
            .getOrElse { return ParsedStudyResponse.Error("回應不是合法 JSON") }

        val candidates = root.getAsJsonArray("candidates")
        if (candidates == null || candidates.size() == 0) {
            return ParsedStudyResponse.Error("模型沒有回傳解析內容")
        }

        val parts = candidates[0].asJsonObject
            .getAsJsonObject("content")
            ?.getAsJsonArray("parts")
            ?: return ParsedStudyResponse.Error("模型沒有回傳解析文字")

        val textBuilder = StringBuilder()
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

        val combined = textBuilder.toString().trim()
        if (combined.isEmpty()) {
            return ParsedStudyResponse.Error("模型回傳解析內容為空")
        }

        return parseBreakdownJson(combined)
    }

    fun parseBreakdownJson(rawModelText: String): ParsedStudyResponse {
        val extracted = MangaResponseParser.extractJsonObject(rawModelText)
            ?: return ParsedStudyResponse.Error("無法擷取解析 JSON")

        val obj = runCatching { JsonParser.parseString(extracted).asJsonObject }
            .getOrElse { return ParsedStudyResponse.Error("解析單字文法 JSON 失敗") }

        val fullReading = obj.getStringOrNull("full_reading")?.trim().orEmpty()
        val nuance = obj.getStringOrNull("nuance")?.trim().orEmpty()

        val vocabList = mutableListOf<VocabItem>()
        obj.getAsJsonArray("vocabulary")?.forEach { el ->
            if (!el.isJsonObject) return@forEach
            val v = el.asJsonObject
            val surface = v.getStringOrNull("surface")?.trim().orEmpty()
            val meaning = v.getStringOrNull("meaning")?.trim().orEmpty()
            if (surface.isEmpty() || meaning.isEmpty()) return@forEach
            vocabList += VocabItem(
                surface = surface,
                reading = v.getStringOrNull("reading")?.trim().orEmpty(),
                baseForm = v.getStringOrNull("base_form")?.trim().orEmpty(),
                partOfSpeech = v.getStringOrNull("pos")?.trim().orEmpty(),
                meaning = meaning,
                note = v.getStringOrNull("note")?.trim().orEmpty(),
            )
        }

        val grammarList = mutableListOf<GrammarPoint>()
        obj.getAsJsonArray("grammar")?.forEach { el ->
            if (!el.isJsonObject) return@forEach
            val g = el.asJsonObject
            val pattern = g.getStringOrNull("pattern")?.trim().orEmpty()
            val explanation = g.getStringOrNull("explanation")?.trim().orEmpty()
            if (pattern.isEmpty() || explanation.isEmpty()) return@forEach
            grammarList += GrammarPoint(pattern = pattern, explanation = explanation)
        }

        return ParsedStudyResponse.Success(
            SentenceStudyBreakdown(
                fullReading = fullReading,
                vocabulary = vocabList,
                grammar = grammarList,
                nuanceNote = nuance,
            ),
        )
    }

    private fun JsonObject.getStringOrNull(key: String): String? {
        val el = get(key) ?: return null
        if (el.isJsonNull || !el.isJsonPrimitive) return null
        return runCatching { el.asString }.getOrNull()
    }
}
