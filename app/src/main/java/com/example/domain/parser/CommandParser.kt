package com.example.domain.parser

import com.example.domain.model.ParsedCommand
import com.example.domain.model.PlannedSkillCategory

object CommandParser {

    private val confirmKeywords = setOf(
        "yes", "yeah", "yep", "yup", "confirm", "confirmed", "call", "send",
        "send it", "place the call", "place call", "do it", "go ahead",
        "proceed", "affirmative", "sure", "okay", "ok"
    )

    private val cancelKeywords = setOf(
        "no", "nope", "nah", "cancel", "stop", "abort", "never mind",
        "nevermind", "don't", "do not", "negative", "wait"
    )

    fun containsWakePhrase(utterance: String, assistantName: String): Boolean {
        val normalized = normalize(utterance)
        val name = normalize(assistantName).ifBlank { "jarvis" }
        val wakeVariants = listOf(
            "hey $name",
            "ok $name",
            "okay $name",
            "hi $name",
            "hello $name"
        )
        return wakeVariants.any { normalized.contains(it) } ||
            normalized == name ||
            normalized.startsWith("$name ")
    }

    fun stripWakePhrase(utterance: String, assistantName: String): Pair<Boolean, String> {
        val trimmed = utterance.trim()
        val namePattern = Regex.escape(assistantName.trim().ifBlank { "Jarvis" })
        val prefixRegex = Regex(
            pattern = "^(?:(?:hey|ok|okay|hi|hello)[,\\s]+)?$namePattern[,:\\s]*(.*)$",
            options = setOf(RegexOption.IGNORE_CASE)
        )
        val match = prefixRegex.find(trimmed)
        return if (match != null) {
            true to match.groupValues[1].trim()
        } else {
            false to trimmed
        }
    }

    fun parseConfirmation(utterance: String, assistantName: String): ParsedCommand.ConfirmationReply? {
        val (_, commandBody) = stripWakePhrase(utterance, assistantName)
        val normalized = normalize(commandBody)
        if (normalized in confirmKeywords || normalized.startsWith("yes ") || normalized.startsWith("confirm ")) {
            return ParsedCommand.ConfirmationReply(confirmed = true, rawUtterance = utterance)
        }
        if (normalized in cancelKeywords || normalized.startsWith("no ") || normalized.startsWith("cancel ")) {
            return ParsedCommand.ConfirmationReply(confirmed = false, rawUtterance = utterance)
        }
        return null
    }

    fun parse(utterance: String, assistantName: String): ParsedCommand {
        val trimmed = utterance.trim()
        if (trimmed.isEmpty()) {
            return ParsedCommand.UnknownCommand(utterance)
        }

        val (hadWakePhrase, stripped) = stripWakePhrase(trimmed, assistantName)
        if (hadWakePhrase && stripped.isBlank()) {
            return ParsedCommand.WakeOnly(assistantName)
        }

        val effectiveText = stripped.ifBlank { trimmed }
        val lower = normalize(effectiveText)

        // 1. Voice-controlled calling
        val callPrefixes = listOf(
            Regex("^(?:please\\s+)?(?:make\\s+a\\s+call\\s+to|place\\s+a\\s+call\\s+to|call|phone|ring|dial)\\s+(.+)$", RegexOption.IGNORE_CASE)
        )
        for (regex in callPrefixes) {
            val match = regex.find(effectiveText)
            if (match != null) {
                val target = cleanTrailingPunctuation(match.groupValues[1])
                if (target.isNotBlank()) {
                    val digitsOnly = target.replace(Regex("[\\s\\-().]"), "")
                    if (digitsOnly.matches(Regex("^\\+?\\d{3,}$"))) {
                        return ParsedCommand.DialNumber(phoneNumber = target, rawUtterance = trimmed)
                    }
                    return ParsedCommand.CallContact(contactQuery = target, rawUtterance = trimmed)
                }
            }
        }

        // 2. Voice-controlled SMS messaging: "text Dad", "text Dad saying I'm on my way", "send a text to Mom"
        val smsRegex = Regex(
            "^(?:please\\s+)?(?:send\\s+(?:an\\s+)?(?:sms|text|message)(?:\\s+message)?\\s+to|text|sms|message)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )
        val smsMatch = smsRegex.find(effectiveText)
        if (smsMatch != null) {
            val payload = cleanTrailingPunctuation(smsMatch.groupValues[1])
            if (payload.isNotBlank()) {
                val connectorRegex = Regex(
                    "^(.+?)\\s+(?:saying|that|with\\s+message|message\\s*:?)\\s+(.+)$",
                    RegexOption.IGNORE_CASE
                )
                val connectorMatch = connectorRegex.find(payload)
                return if (connectorMatch != null) {
                    ParsedCommand.SendSms(
                        recipientAndOptionalBody = payload,
                        explicitRecipient = cleanTrailingPunctuation(connectorMatch.groupValues[1]),
                        explicitBody = connectorMatch.groupValues[2].trim(),
                        rawUtterance = trimmed
                    )
                } else {
                    ParsedCommand.SendSms(
                        recipientAndOptionalBody = payload,
                        explicitRecipient = null,
                        explicitBody = null,
                        rawUtterance = trimmed
                    )
                }
            }
        }

        // 3. Planned future skills (recognized transparently without fake execution)
        when {
            lower.startsWith("open ") || lower.startsWith("launch ") || lower.startsWith("start ") ->
                return ParsedCommand.PlannedSkillRequest(PlannedSkillCategory.OPEN_APP, trimmed)
            lower.contains("lock the phone") || lower.contains("lock phone") || lower.contains("lock screen") ->
                return ParsedCommand.PlannedSkillRequest(PlannedSkillCategory.LOCK_PHONE, trimmed)
            lower.contains("alarm") || lower.contains("timer") || lower.startsWith("remind me") ->
                return ParsedCommand.PlannedSkillRequest(PlannedSkillCategory.ALARMS_REMINDERS, trimmed)
            lower.contains("wifi") || lower.contains("wi-fi") || lower.contains("bluetooth") ||
                lower.contains("brightness") || lower.contains("volume") || lower.contains("settings") ->
                return ParsedCommand.PlannedSkillRequest(PlannedSkillCategory.DEVICE_SETTINGS, trimmed)
            lower.startsWith("play ") || lower.contains("music") || lower.contains("song") ->
                return ParsedCommand.PlannedSkillRequest(PlannedSkillCategory.MUSIC_PLAYBACK, trimmed)
            lower.contains("download ") ->
                return ParsedCommand.PlannedSkillRequest(PlannedSkillCategory.MEDIA_DOWNLOAD, trimmed)
            lower.startsWith("what ") || lower.startsWith("who ") || lower.startsWith("why ") ||
                lower.startsWith("how ") || lower.startsWith("when ") || lower.startsWith("explain ") ->
                return ParsedCommand.PlannedSkillRequest(PlannedSkillCategory.GENERAL_KNOWLEDGE, trimmed)
        }

        return ParsedCommand.UnknownCommand(trimmed)
    }

    private fun normalize(text: String): String {
        return text.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun cleanTrailingPunctuation(text: String): String {
        return text.trim().trimEnd('.', ',', '!', '?')
    }
}
