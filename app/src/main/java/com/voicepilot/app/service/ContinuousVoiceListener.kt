package com.voicepilot.app.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

class ContinuousVoiceListener(
    private val context: Context,
    private val parser: VoiceCommandParser,
    private val dispatcher: VoiceCommandDispatcher,
    private val onFeedback: (String) -> Unit
) {
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private val mainHandler = Handler(Looper.getMainLooper())

    fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onFeedback("Speech recognition is unavailable. Install or enable Google's speech recognition service.")
            return
        }

        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer?.setRecognitionListener(recognitionListener)
        }

        isListening = true
        startRecognition()
    }

    private fun startRecognition() {
        if (!isListening) return

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }

        try {
            // Use Android's standard microphone path. The experimental
            // EXTRA_AUDIO_SOURCE pipe was not accepted reliably by this
            // device's recognition service.
            speechRecognizer?.startListening(intent)
        } catch (error: Exception) {
            onFeedback("Could not start speech recognition: ${error.localizedMessage ?: "unknown error"}")
            scheduleRestart()
        }
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}

        override fun onBeginningOfSpeech() {
            // Speech input detected.
        }

        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            if (!isListening) return
            val message = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error."
                SpeechRecognizer.ERROR_CLIENT -> "Speech recognition client error."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is missing."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition network problem. Check your internet connection."
                SpeechRecognizer.ERROR_NO_MATCH -> "I didn't catch that. Please try again."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Retrying."
                SpeechRecognizer.ERROR_SERVER -> "Speech recognition service error."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't hear anything. Try speaking after the listening prompt."
                else -> "Speech recognition failed with error code $error."
            }
            // Avoid speaking routine no-match/time-out messages into the microphone.
            if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                onFeedback(message)
            }
            scheduleRestart()
        }

        override fun onResults(results: Bundle?) {
            if (!isListening) return
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val spokenText = matches?.firstOrNull()
            if (!spokenText.isNullOrBlank()) {
                val parsedCommand = parser.parse(spokenText)
                val result = dispatcher.dispatch(parsedCommand)
                onFeedback(result)
            } else {
                onFeedback("I didn't receive any words. Please try again.")
            }
            scheduleRestart()
        }

        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun scheduleRestart() {
        // Terminal recognition callbacks are followed by a short pause so
        // spoken feedback can finish before the microphone opens again.
        // Do not cancel here: cancelling caused an audible restart beep.
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (isListening) startRecognition()
        }, 3000)
    }

    fun stopListening() {
        isListening = false
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.stopListening()
        speechRecognizer?.cancel()
    }

    fun destroy() {
        stopListening()
        speechRecognizer?.destroy()
        speechRecognizer = null
    }
}
