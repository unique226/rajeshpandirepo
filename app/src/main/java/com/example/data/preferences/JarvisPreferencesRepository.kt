package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_settings")

data class JarvisSettings(
    val assistantName: String = "Jarvis",
    val useDirectCall: Boolean = false,
    val voiceConfirmationEnabled: Boolean = true,
    val autoSpeakResponses: Boolean = true,
    val wakeWordServiceEnabled: Boolean = false,
    val ttsSpeechRate: Float = 1.0f
)

class JarvisPreferencesRepository(private val context: Context) {

    private object Keys {
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val USE_DIRECT_CALL = booleanPreferencesKey("use_direct_call")
        val VOICE_CONFIRMATION = booleanPreferencesKey("voice_confirmation")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val TTS_SPEECH_RATE = floatPreferencesKey("tts_speech_rate")
    }

    val settings: Flow<JarvisSettings> = context.jarvisDataStore.data.map { prefs ->
        JarvisSettings(
            assistantName = prefs[Keys.ASSISTANT_NAME]?.takeIf { it.isNotBlank() } ?: "Jarvis",
            useDirectCall = prefs[Keys.USE_DIRECT_CALL] ?: false,
            voiceConfirmationEnabled = prefs[Keys.VOICE_CONFIRMATION] ?: true,
            autoSpeakResponses = prefs[Keys.AUTO_SPEAK] ?: true,
            wakeWordServiceEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            ttsSpeechRate = prefs[Keys.TTS_SPEECH_RATE] ?: 1.0f
        )
    }

    suspend fun setAssistantName(name: String) {
        val sanitized = name.trim().replace(Regex("\\s+"), " ")
        if (sanitized.isNotBlank()) {
            context.jarvisDataStore.edit { it[Keys.ASSISTANT_NAME] = sanitized }
        }
    }

    suspend fun setUseDirectCall(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.USE_DIRECT_CALL] = enabled }
    }

    suspend fun setVoiceConfirmationEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.VOICE_CONFIRMATION] = enabled }
    }

    suspend fun setAutoSpeakResponses(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setWakeWordServiceEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setTtsSpeechRate(rate: Float) {
        context.jarvisDataStore.edit { it[Keys.TTS_SPEECH_RATE] = rate.coerceIn(0.6f, 1.5f) }
    }
}
