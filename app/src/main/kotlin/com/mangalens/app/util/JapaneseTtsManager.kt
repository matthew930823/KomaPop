package com.mangalens.app.util

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class TtsPlaybackState(
    val isReady: Boolean = false,
    val japaneseSupported: Boolean = true,
    val speakingBubbleId: Int? = null,
    val isSlowSpeed: Boolean = false,
)

object JapaneseTtsSanitizer {
    private val bracketRegex = Regex("[「」『』（）()【】《》〈〉\\[\\]［］]")
    private val pauseRegex = Regex("[…‥─—―ー～~]{2,}|\\.{2,}")
    private val singlePauseRegex = Regex("[…‥]")
    private val multiCommaRegex = Regex("、{2,}")
    private val multiSpaceRegex = Regex("\\s+")

    fun cleanForSpeech(rawJapanese: String): String {
        val stripped = rawJapanese
            .replace("\r\n", "、")
            .replace("\n", "、")
            .replace(bracketRegex, "")
            .replace(pauseRegex, "、")
            .replace(singlePauseRegex, "、")
            .replace(multiCommaRegex, "、")
            .replace(multiSpaceRegex, " ")
            .trim()
            .trim('、', ' ', '　')
        return stripped
    }
}

class JapaneseTtsManager(context: Context) {
    private val _state = MutableStateFlow(TtsPlaybackState())
    val state: StateFlow<TtsPlaybackState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private val utteranceToBubble = mutableMapOf<String, Int>()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            val engine = tts ?: return@TextToSpeech
            if (status == TextToSpeech.SUCCESS) {
                var langResult = engine.isLanguageAvailable(Locale.JAPANESE)
                var chosenLocale = Locale.JAPANESE
                if (langResult < TextToSpeech.LANG_AVAILABLE) {
                    langResult = engine.isLanguageAvailable(Locale.JAPAN)
                    chosenLocale = Locale.JAPAN
                }
                val supported = langResult >= TextToSpeech.LANG_AVAILABLE
                if (supported) {
                    engine.language = chosenLocale
                }
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        val id = utteranceId?.let { utteranceToBubble[it] } ?: return
                        _state.update { it.copy(speakingBubbleId = id) }
                    }

                    override fun onDone(utteranceId: String?) {
                        val id = utteranceId?.let { utteranceToBubble.remove(it) }
                        _state.update { curr ->
                            if (id == null || curr.speakingBubbleId == id) {
                                curr.copy(speakingBubbleId = null)
                            } else {
                                curr
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        val id = utteranceId?.let { utteranceToBubble.remove(it) }
                        _state.update { curr ->
                            if (id == null || curr.speakingBubbleId == id) {
                                curr.copy(speakingBubbleId = null)
                            } else {
                                curr
                            }
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        val id = utteranceId?.let { utteranceToBubble.remove(it) }
                        _state.update { curr ->
                            if (id == null || curr.speakingBubbleId == id) {
                                curr.copy(speakingBubbleId = null)
                            } else {
                                curr
                            }
                        }
                    }
                })
                _state.update { it.copy(isReady = true, japaneseSupported = supported) }
            } else {
                _state.update { it.copy(isReady = true, japaneseSupported = false) }
            }
        }
    }

    fun speak(bubbleId: Int, japaneseText: String): Boolean {
        val current = _state.value
        if (current.speakingBubbleId == bubbleId) {
            stop()
            return true
        }
        val engine = tts ?: return false
        if (!current.isReady || !current.japaneseSupported) {
            return false
        }
        val cleaned = JapaneseTtsSanitizer.cleanForSpeech(japaneseText)
        if (cleaned.isEmpty()) {
            return false
        }
        val utteranceId = "bubble_${bubbleId}_${System.nanoTime()}"
        utteranceToBubble.clear()
        utteranceToBubble[utteranceId] = bubbleId
        engine.setSpeechRate(if (current.isSlowSpeed) 0.75f else 1.0f)
        val result = engine.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.SUCCESS) {
            _state.update { it.copy(speakingBubbleId = bubbleId) }
            return true
        }
        utteranceToBubble.remove(utteranceId)
        return false
    }

    fun toggleSlowSpeed() {
        _state.update { it.copy(isSlowSpeed = !it.isSlowSpeed) }
    }

    fun stop() {
        utteranceToBubble.clear()
        runCatching { tts?.stop() }
        _state.update { it.copy(speakingBubbleId = null) }
    }

    fun shutdown() {
        utteranceToBubble.clear()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }
}
