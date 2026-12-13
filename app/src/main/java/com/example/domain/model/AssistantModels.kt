package com.example.domain.model

enum class AssistantStage {
    IDLE,
    WAKE_STANDBY,
    LISTENING,
    PROCESSING,
    AWAITING_CALL_CONFIRMATION,
    AWAITING_SMS_BODY,
    AWAITING_SMS_CONFIRMATION,
    SPEAKING
}

data class ContactMatch(
    val id: String,
    val displayName: String,
    val phoneNumber: String,
    val phoneTypeLabel: String,
    val matchScore: Int
)

enum class PlannedSkillCategory(
    val displayName: String,
    val stageDescription: String
) {
    OPEN_APP("App Launcher", "Planned Stage 2: Launch installed apps via PackageManager intents."),
    LOCK_PHONE("Device Lock", "Planned Stage 3: Screen lock via AccessibilityService or DevicePolicyManager."),
    ALARMS_REMINDERS("Alarms & Reminders", "Planned Stage 2: Set alarms and timers via AlarmClock intents."),
    DEVICE_SETTINGS("System Settings", "Planned Stage 2: Open or toggle supported Android settings panels."),
    MUSIC_PLAYBACK("Media & Music", "Planned Stage 3: MediaSession & MediaStore playback control."),
    MEDIA_DOWNLOAD("Authorized Media Finder", "Planned Stage 3: Search and fetch authorized media sources."),
    GENERAL_KNOWLEDGE("AI & Knowledge Core", "Planned Stage 4: Secure backend proxy for LLM reasoning without in-app API keys.")
}

sealed interface ParsedCommand {
    data class WakeOnly(val assistantName: String) : ParsedCommand
    data class CallContact(val contactQuery: String, val rawUtterance: String) : ParsedCommand
    data class DialNumber(val phoneNumber: String, val rawUtterance: String) : ParsedCommand
    data class SendSms(
        val recipientAndOptionalBody: String,
        val explicitRecipient: String?,
        val explicitBody: String?,
        val rawUtterance: String
    ) : ParsedCommand
    data class ConfirmationReply(val confirmed: Boolean, val rawUtterance: String) : ParsedCommand
    data class PlannedSkillRequest(
        val category: PlannedSkillCategory,
        val rawUtterance: String
    ) : ParsedCommand
    data class UnknownCommand(val rawUtterance: String) : ParsedCommand
}

sealed interface PendingAction {
    data class CallConfirmation(
        val contact: ContactMatch,
        val candidates: List<ContactMatch>,
        val rawCommand: String
    ) : PendingAction

    data class SmsDraft(
        val contact: ContactMatch,
        val candidates: List<ContactMatch>,
        val messageBody: String,
        val needsBodyDictation: Boolean,
        val rawCommand: String
    ) : PendingAction
}
