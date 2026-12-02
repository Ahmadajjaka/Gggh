package com.example.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * Arabic TextToSpeech output engine for reading accounting summaries, amounts, confirmations, and clarifications aloud.
 */
class ArabicTtsSpeaker(context: Context?) {
    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private var tts: TextToSpeech? = null
    private var currentSpeechRate: Float = 1.0f

    init {
        if (context != null) {
            runCatching {
                var engine: TextToSpeech? = null
                engine = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS && engine != null) {
                        val candidates = listOf(Locale("ar", "SA"), Locale("ar", "EG"), Locale("ar"))
                        var selected = false
                        for (loc in candidates) {
                            val res = engine!!.setLanguage(loc)
                            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                                selected = true
                                break
                            }
                        }
                        if (!selected) {
                            runCatching { engine!!.setLanguage(Locale("ar")) }
                        }
                        engine!!.setSpeechRate(currentSpeechRate)
                        engine!!.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                _isSpeaking.value = true
                            }

                            override fun onDone(utteranceId: String?) {
                                _isSpeaking.value = false
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                _isSpeaking.value = false
                            }
                        })
                        _isReady.value = true
                    }
                }
                tts = engine
            }
        }
    }

    fun setSpeechRate(rate: Float) {
        currentSpeechRate = rate.coerceIn(0.6f, 1.5f)
        runCatching { tts?.setSpeechRate(currentSpeechRate) }
    }

    fun speak(rawText: String) {
        val clean = sanitizeForSpeech(rawText)
        if (clean.isBlank()) return
        val engine = tts ?: return
        if (!_isReady.value) return
        val params = Bundle()
        runCatching {
            engine.speak(clean, TextToSpeech.QUEUE_FLUSH, params, "mamo_tts_${UUID.randomUUID()}")
        }
    }

    fun stop() {
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    fun shutdown() {
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        _isReady.value = false
        _isSpeaking.value = false
    }

    internal fun sanitizeForSpeech(rawText: String): String {
        return rawText
            .replace("•", "، ")
            .replace("|", "، ")
            .replace("←", " ")
            .replace("«", " ")
            .replace("»", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(550)
    }
}
