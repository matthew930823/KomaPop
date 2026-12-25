package com.mangalens.app.data.model

enum class BubbleType(val displayName: String) {
    DIALOGUE("對話"),
    THOUGHT("內心"),
    NARRATION("旁白"),
    SFX("擬聲"),
    HANDWRITTEN("手寫"),
}

enum class TextOrientation(val displayName: String) {
    VERTICAL("直排"),
    HORIZONTAL("橫排"),
}

enum class ReadingViewMode(val displayName: String) {
    OVERLAY("漢化覆蓋"),
    NUMBERED_SCRIPT("編號腳本"),
}

enum class CaptureMode(val displayName: String) {
    SINGLE("單拍"),
    BURST("連拍"),
}

enum class PageTranslationStatus {
    PENDING,
    TRANSLATING,
    DONE,
    FAILED,
}

enum class OverlayDirectionPref(val displayName: String) {
    FOLLOW_ORIGINAL("自動"),
    FORCE_VERTICAL("直排"),
    FORCE_HORIZONTAL("橫排"),
}

enum class TranslationStyle(
    val displayName: String,
    val promptGuidance: String,
) {
    TAIWAN_MANGA(
        displayName = "台灣漫畫口語",
        promptGuidance = "請採用台灣正版單行本（東立／尖端／青文）的翻譯語感，使用道地台灣繁體中文用語與自然口語節奏，依角色年齡、性別、個性、表情調整語氣與句尾語助詞，絕對避免大陸用語與死板直譯腔。",
    ),
    LITERAL_STUDY(
        displayName = "忠實直譯（學日文）",
        promptGuidance = "請使用台灣繁體中文，在保持通順的前提下盡量貼近原文語序與詞意，不要過度意譯省略資訊。對重要單字、文法或雙關語，在 note 欄位簡短補充原意與解釋。",
    ),
    CASUAL_COMEDY(
        displayName = "輕鬆吐槽強化",
        promptGuidance = "請採用台灣繁體中文，強化日本漫畫的吐槽節奏、喜劇反差與自然口語張力，讓搞笑橋段與內心戲更生動好笑，但仍忠實於角色人設與劇情意思。",
    ),
}

data class NormalizedBox(
    val ymin: Int,
    val xmin: Int,
    val ymax: Int,
    val xmax: Int,
) {
    fun clamped(): NormalizedBox {
        val cYmin = ymin.coerceIn(0, 1000)
        val cXmin = xmin.coerceIn(0, 1000)
        val cYmax = ymax.coerceIn(0, 1000)
        val cXmax = xmax.coerceIn(0, 1000)
        return NormalizedBox(cYmin, cXmin, cYmax, cXmax)
    }

    fun isValid(): Boolean {
        val c = clamped()
        return (c.ymax - c.ymin) >= 6 && (c.xmax - c.xmin) >= 6
    }

    val widthFraction: Float get() = (xmax - xmin).coerceAtLeast(0) / 1000f
    val heightFraction: Float get() = (ymax - ymin).coerceAtLeast(0) / 1000f
    val aspectRatio: Float
        get() {
            val h = (ymax - ymin).coerceAtLeast(1)
            val w = (xmax - xmin).coerceAtLeast(1)
            return w.toFloat() / h.toFloat()
        }
}

data class MangaBubble(
    val id: Int,
    val box: NormalizedBox,
    val type: BubbleType,
    val orientation: TextOrientation,
    val speaker: String,
    val japaneseText: String,
    val readingHint: String,
    val translatedText: String,
    val note: String,
)

data class GlossaryEntry(
    val original: String,
    val translated: String,
    val note: String = "",
)

data class MangaBook(
    val id: String,
    val title: String,
    val style: TranslationStyle = TranslationStyle.TAIWAN_MANGA,
    val glossary: List<GlossaryEntry> = emptyList(),
    val recentSummaries: List<String> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class ModelAttempt(
    val modelId: String,
    val status: String,
    val detail: String,
)

data class ParsedMangaPage(
    val pageSummary: String,
    val bubbles: List<MangaBubble>,
    val newGlossarySuggestions: List<GlossaryEntry>,
)

data class TranslationResult(
    val pageSummary: String,
    val bubbles: List<MangaBubble>,
    val newGlossarySuggestions: List<GlossaryEntry>,
    val modelUsed: String,
    val latencyMs: Long,
    val attemptsLog: List<ModelAttempt>,
)

data class VocabItem(
    val surface: String,
    val reading: String = "",
    val baseForm: String = "",
    val partOfSpeech: String = "",
    val meaning: String = "",
    val note: String = "",
)

data class GrammarPoint(
    val pattern: String,
    val explanation: String,
)

data class SentenceStudyBreakdown(
    val fullReading: String = "",
    val vocabulary: List<VocabItem> = emptyList(),
    val grammar: List<GrammarPoint> = emptyList(),
    val nuanceNote: String = "",
)

data class SavedVocabCard(
    val id: String,
    val surface: String,
    val reading: String,
    val baseForm: String,
    val partOfSpeech: String,
    val meaning: String,
    val note: String = "",
    val exampleJp: String = "",
    val exampleZh: String = "",
    val bookTitle: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
)

data class TranslatedPageRecord(
    val id: String,
    val bookId: String,
    val imageFileName: String,
    val createdAtMillis: Long,
    val isDoublePage: Boolean,
    val pageSummary: String,
    val bubbles: List<MangaBubble>,
    val newGlossarySuggestions: List<GlossaryEntry> = emptyList(),
    val status: PageTranslationStatus? = PageTranslationStatus.DONE,
    val errorMessage: String? = null,
    val studyBreakdowns: Map<String, SentenceStudyBreakdown>? = null,
) {
    val effectiveStatus: PageTranslationStatus
        get() = status ?: PageTranslationStatus.DONE

    fun breakdownFor(bubbleId: Int): SentenceStudyBreakdown? =
        studyBreakdowns?.get(bubbleId.toString())
}

data class AppPreferences(
    val apiKey: String = "",
    val defaultViewMode: ReadingViewMode = ReadingViewMode.OVERLAY,
    val overlayDirection: OverlayDirectionPref = OverlayDirectionPref.FOLLOW_ORIGINAL,
    val volumeKeyShutter: Boolean = true,
    val showSfxBadges: Boolean = true,
    val enhanceLowLight: Boolean = true,
    val doublePageMode: Boolean = false,
    val captureMode: CaptureMode = CaptureMode.SINGLE,
    val activeBookId: String = DEFAULT_BOOK_ID,
) {
    companion object {
        const val DEFAULT_BOOK_ID = "default"
    }
}
