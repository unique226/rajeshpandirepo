package com.example.domain.architecture

import com.example.domain.model.ParsedCommand
import com.example.domain.model.PlannedSkillCategory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * Modular skill contract for JARVIS.
 * Stage 1 implements Calling & SMS Intents.
 * Future skills (App Launcher, Alarms, Settings, Media, AI Backend) implement [AssistantSkill]
 * and register into the skill router without modifying core voice or UI layers.
 */
interface AssistantSkill {
    val skillId: String
    val displayName: String
    val isImplemented: Boolean
    fun canHandle(command: ParsedCommand): Boolean
}

data class SkillCapabilityInfo(
    val id: String,
    val title: String,
    val description: String,
    val statusLabel: String,
    val isActive: Boolean
)

object SkillRoadmapRegistry {
    val capabilities: List<SkillCapabilityInfo> = listOf(
        SkillCapabilityInfo(
            id = "voice_calling",
            title = "Voice-Controlled Calling",
            description = "Matches contacts via ContactsProvider, speaks confirmation, and places calls via Android Telecom intents.",
            statusLabel = "ACTIVE",
            isActive = true
        ),
        SkillCapabilityInfo(
            id = "voice_sms",
            title = "Voice SMS Messaging",
            description = "Drafts SMS to matched contacts, supports voice/manual body editing, and launches ACTION_SENDTO after confirmation.",
            statusLabel = "ACTIVE",
            isActive = true
        ),
        SkillCapabilityInfo(
            id = "wake_word",
            title = "Hey Jarvis Wake Standby",
            description = "Opt-in foreground microphone service with persistent notification and battery/mic awareness.",
            statusLabel = "ACTIVE",
            isActive = true
        ),
        SkillCapabilityInfo(
            id = "app_launcher",
            title = PlannedSkillCategory.OPEN_APP.displayName,
            description = PlannedSkillCategory.OPEN_APP.stageDescription,
            statusLabel = "STAGE 2",
            isActive = false
        ),
        SkillCapabilityInfo(
            id = "alarms",
            title = PlannedSkillCategory.ALARMS_REMINDERS.displayName,
            description = PlannedSkillCategory.ALARMS_REMINDERS.stageDescription,
            statusLabel = "STAGE 2",
            isActive = false
        ),
        SkillCapabilityInfo(
            id = "settings_control",
            title = PlannedSkillCategory.DEVICE_SETTINGS.displayName,
            description = PlannedSkillCategory.DEVICE_SETTINGS.stageDescription,
            statusLabel = "STAGE 2",
            isActive = false
        ),
        SkillCapabilityInfo(
            id = "lock_and_media",
            title = "Device Lock & Music Control",
            description = "Screen lock via Accessibility/DeviceAdmin and MediaSession playback controls.",
            statusLabel = "STAGE 3",
            isActive = false
        ),
        SkillCapabilityInfo(
            id = "secure_ai_backend",
            title = PlannedSkillCategory.GENERAL_KNOWLEDGE.displayName,
            description = PlannedSkillCategory.GENERAL_KNOWLEDGE.stageDescription,
            statusLabel = "STAGE 4",
            isActive = false
        )
    )
}

/**
 * Contract for Stage 4 Secure AI Backend integration.
 * API keys are NEVER stored inside the Android APK; the app authenticates to your own
 * HTTPS backend proxy, which securely holds LLM provider credentials server-side.
 */
data class AiQueryRequest(
    val prompt: String,
    val assistantName: String,
    val deviceLocale: String
)

data class AiQueryResponse(
    val replyText: String,
    val suggestedIntent: String? = null
)

interface SecureAiBackendApi {
    @POST("v1/assistant/query")
    suspend fun queryAssistant(
        @Header("Authorization") userSessionBearerToken: String,
        @Body request: AiQueryRequest
    ): AiQueryResponse
}
