package com.rymbuds.app.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

class RymTranslator(
    private val context: Context,
    private val onResult: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    val supportedLanguages = listOf(
        "id-ID" to "Bahasa Indonesia",
        "en-US" to "English (US)",
        "ja-JP" to "Japanese (日本語)",
        "ko-KR" to "Korean (한국어)",
        "zh-CN" to "Mandarin (中文)",
        "ar-SA" to "Arabic (العربية)",
        "es-ES" to "Spanish (Español)",
        "fr-FR" to "French (Français)",
        "de-DE" to "German (Deutsch)",
        "th-TH" to "Thai (ไทย)",
        "vi-VN" to "Vietnamese (Tiếng Việt)",
        "ms-MY" to "Malay (Bahasa Melayu)"
    )

    init {
        tts = TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
        }
    }

    fun startListening(languageTag: String) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onResult("SpeechRecognizer tidak tersedia di perangkat ini.")
            onListeningChanged(false)
            return
        }
        stopListening()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = onListeningChanged(true)
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() = onListeningChanged(false)
                override fun onError(error: Int) = onListeningChanged(false)
                override fun onResults(results: Bundle?) {
                    onListeningChanged(false)
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!text.isNullOrBlank()) onResult(text)
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            startListening(intent)
        }
    }

    fun stopListening() {
        runCatching { recognizer?.stopListening() }
        runCatching { recognizer?.destroy() }
        recognizer = null
        onListeningChanged(false)
    }

    fun speak(text: String, languageTag: String) {
        if (!ttsReady) return
        val locale = Locale.forLanguageTag(languageTag)
        tts?.language = locale
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "rymbuds_tts")
    }

    fun release() {
        stopListening()
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
    }
}
