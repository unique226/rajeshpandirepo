package com.example.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class JarvisTtsManager(context: Context) : TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private val completionCallbacks = ConcurrentHashMap<String, () -> Unit>()

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val langResult = tts?.setLanguage(Locale.getDefault())
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.US)
            }
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                    utteranceId?.let { id ->
                        completionCallbacks.remove(id)?.let { callback ->
                            mainHandler.post(callback)
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                    utteranceId?.let { id ->
                        completionCallbacks.remove(id)?.let { callback ->
                            mainHandler.post(callback)
                        }
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    _isSpeaking.value = false
                    utteranceId?.let { id ->
                        completionCallbacks.remove(id)?.let { callback ->
                            mainHandler.post(callback)
                        }
                    }
                }
            })
            _isReady.value = true
        } else {
            _isReady.value = false
        }
    }

    fun speak(
        text: String,
        speechRate: Float = 1.0f,
        onComplete: (() -> Unit)? = null
    ) {
        if (!_isReady.value || tts == null || text.isBlank()) {
            onComplete?.invoke()
            return
        }

        val utteranceId = UUID.randomUUID().toString()
        if (onComplete != null) {
            completionCallbacks[utteranceId] = onComplete
        }

        tts?.setSpeechRate(speechRate.coerceIn(0.6f, 1.5f))
        tts?.setPitch(0.96f)
        val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result != TextToSpeech.SUCCESS) {
            _isSpeaking.value = false
            completionCallbacks.remove(utteranceId)
            onComplete?.invoke()
        }
    }

    fun stop() {
        completionCallbacks.clear()
        tts?.stop()
        _isSpeaking.value = false
    }

    fun shutdown() {
        completionCallbacks.clear()
        tts?.stop()
        tts?.shutdown()
        tts = null
        _isSpeaking.value = false
        _isReady.value = false
    }
}
