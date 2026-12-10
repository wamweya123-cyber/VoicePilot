package com.voicepilot.app.service

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.io.FileOutputStream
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

    // Android 13+ can accept an app-supplied PCM stream. On Android 11+,
    // mark our microphone capture as non-privacy-sensitive so it can coexist
    // with other audio capture where the device policy permits it.
    private var audioRecord: AudioRecord? = null
    private var audioReadDescriptor: ParcelFileDescriptor? = null
    private var audioWriteDescriptor: ParcelFileDescriptor? = null
    @Volatile private var audioPumpActive = false
    private var audioPumpThread: Thread? = null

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
            // EXTRA_AUDIO_SOURCE is available from API 33. If preparing the
            // stream fails, retain the standard recognizer path rather than
            // disabling voice commands.
            if (Build.VERSION.SDK_INT >= 33) {
                prepareExternalAudioSource()?.let { source ->
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, source)
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, AUDIO_SAMPLE_RATE)
                }
            }
            speechRecognizer?.startListening(intent)
        } catch (error: Exception) {
            releaseExternalAudioSource()
            onFeedback("Could not start speech recognition: ${error.localizedMessage ?: "unknown error"}")
            scheduleRestart()
        }
    }

    private fun prepareExternalAudioSource(): ParcelFileDescriptor? {
        releaseExternalAudioSource()
        try {
            val minBuffer = AudioRecord.getMinBufferSize(
                AUDIO_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) return null

            val recorder = AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(AUDIO_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minBuffer, 4096))
                .setPrivacySensitive(false)
                .build()

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                return null
            }

            val pipe = ParcelFileDescriptor.createPipe()
            audioRecord = recorder
            audioReadDescriptor = pipe[0]
            audioWriteDescriptor = pipe[1]
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                releaseExternalAudioSource()
                return null
            }

            audioPumpActive = true
            val writer = FileOutputStream(pipe[1].fileDescriptor)
            audioPumpThread = Thread({
                val buffer = ByteArray(2048)
                try {
                    while (audioPumpActive) {
                        val count = recorder.read(buffer, 0, buffer.size)
                        if (count > 0) {
                            writer.write(buffer, 0, count)
                        } else if (count < 0) {
                            break
                        }
                    }
                } catch (_: Exception) {
                    // Closing the pipe during a recognition restart is normal.
                } finally {
                    try { writer.close() } catch (_: Exception) {}
                }
            }, "VoicePilot-AudioPipe").apply {
                isDaemon = true
                start()
            }
            return pipe[0]
        } catch (_: Exception) {
            releaseExternalAudioSource()
            return null
        }
    }

    private fun releaseExternalAudioSource() {
        audioPumpActive = false
        try {
            audioRecord?.let { recorder ->
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
                recorder.release()
            }
        } catch (_: Exception) {
        }
        audioRecord = null
        try { audioWriteDescriptor?.close() } catch (_: Exception) {}
        try { audioReadDescriptor?.close() } catch (_: Exception) {}
        audioWriteDescriptor = null
        audioReadDescriptor = null
        audioPumpThread = null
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
            releaseExternalAudioSource()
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
            // Do not speak routine no-match/time-out messages: the active microphone can hear the app's own voice and create a feedback loop.
            if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                onFeedback(message)
            }
            scheduleRestart()
        }

        override fun onResults(results: Bundle?) {
            releaseExternalAudioSource()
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
        releaseExternalAudioSource()
        // onResults/onError are terminal callbacks. Android requires waiting for
        // one of them before starting again; cancelling here is unnecessary and
        // can force some recognition services to reset their audio session.
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (isListening) startRecognition()
        // Let spoken feedback finish before reopening the microphone.
        }, 3000)
    }

    fun stopListening() {
        isListening = false
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.stopListening()
        speechRecognizer?.cancel()
        releaseExternalAudioSource()
    }

    fun destroy() {
        stopListening()
        speechRecognizer?.destroy()
        speechRecognizer = null
    }

    private companion object {
        const val AUDIO_SAMPLE_RATE = 16000
    }
}
