package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

interface VoiceRecognitionCallbacks {
    fun onReady()
    fun onRmsChanged(normalizedLevel: Float)
    fun onPartialText(partial: String)
    fun onFinalText(result: String)
    fun onSpeechError(errorCode: Int, userMessage: String)
}

class VoiceRecognizerManager(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false

    fun isSpeechRecognitionAvailable(): Boolean {
        return SpeechRecognizer.isRecognitionAvailable(context)
    }

    fun startListening(callbacks: VoiceRecognitionCallbacks, promptHint: String? = null) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                callbacks.onSpeechError(
                    SpeechRecognizer.ERROR_CLIENT,
                    "Speech recognition service is not available on this device. You can use the text command bar below."
                )
                return@post
            }

            destroyInternal()

            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    callbacks.onReady()
                }

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) {
                    // Typical SpeechRecognizer RMS ranges roughly from -2 dB to 10+ dB
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    callbacks.onRmsChanged(normalized)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    isListening = false
                }

                override fun onError(error: Int) {
                    isListening = false
                    callbacks.onSpeechError(error, mapSpeechError(error))
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull()?.trim().orEmpty()
                    if (best.isBlank()) {
                        callbacks.onSpeechError(
                            SpeechRecognizer.ERROR_NO_MATCH,
                            "I didn't catch that. Please tap the mic and try again."
                        )
                    } else {
                        callbacks.onFinalText(best)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        callbacks.onPartialText(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                if (!promptHint.isNullOrBlank()) {
                    putExtra(RecognizerIntent.EXTRA_PROMPT, promptHint)
                }
            }

            try {
                recognizer.startListening(intent)
            } catch (e: Exception) {
                isListening = false
                callbacks.onSpeechError(
                    SpeechRecognizer.ERROR_CLIENT,
                    "Unable to start speech recognizer: ${e.localizedMessage ?: "unknown error"}"
                )
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            if (isListening) {
                try {
                    speechRecognizer?.stopListening()
                } catch (_: Exception) {
                }
                isListening = false
            }
        }
    }

    fun cancelAndRelease() {
        mainHandler.post {
            destroyInternal()
        }
    }

    private fun destroyInternal() {
        isListening = false
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    companion object {
        fun mapSpeechError(errorCode: Int): String = when (errorCode) {
            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Make sure no other app is holding the microphone."
            SpeechRecognizer.ERROR_CLIENT -> "Speech recognizer client error."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for voice commands."
            SpeechRecognizer.ERROR_NETWORK -> "Network error while recognizing speech. Check your internet connection."
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition network timed out."
            SpeechRecognizer.ERROR_NO_MATCH -> "I couldn't understand that. Please speak clearly and try again."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognition service is busy. Retrying..."
            SpeechRecognizer.ERROR_SERVER -> "Speech recognition server returned an error."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech input detected. Tap the microphone when ready."
            else -> "Speech recognition interrupted (code $errorCode)."
        }
    }
}
