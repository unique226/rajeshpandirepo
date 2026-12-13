package com.example.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.JarvisApplication
import com.example.data.local.CommandHistoryEntity
import com.example.data.preferences.JarvisSettings
import com.example.domain.architecture.SkillCapabilityInfo
import com.example.domain.architecture.SkillRoadmapRegistry
import com.example.domain.model.AssistantStage
import com.example.domain.model.ContactMatch
import com.example.domain.model.ParsedCommand
import com.example.domain.model.PendingAction
import com.example.domain.parser.CommandParser
import com.example.service.WakeServiceState
import com.example.service.WakeServiceTelemetry
import com.example.service.WakeWordBus
import com.example.service.WakeWordEvent
import com.example.service.WakeWordService
import com.example.system.ActionExecutionResult
import com.example.voice.JarvisTtsManager
import com.example.voice.VoiceRecognitionCallbacks
import com.example.voice.VoiceRecognizerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PermissionSnapshot(
    val recordAudio: Boolean = false,
    val readContacts: Boolean = false,
    val callPhone: Boolean = false,
    val postNotifications: Boolean = true,
    val ignoringBatteryOptimizations: Boolean = false
)

enum class PermissionNeedReason(val permission: String, val title: String, val rationale: String) {
    MICROPHONE(
        permission = Manifest.permission.RECORD_AUDIO,
        title = "Microphone Access Required",
        rationale = "JARVIS uses the microphone only when you tap Speak or explicitly enable the visible Wake-Word Standby notification. Audio is processed by Android speech recognition and never secretly recorded or saved."
    ),
    CONTACTS(
        permission = Manifest.permission.READ_CONTACTS,
        title = "Contacts Access Required",
        rationale = "JARVIS needs Contacts access to look up phone numbers when you say commands like \"Call Dad\" or \"Text Mom\"."
    ),
    CALL_PHONE(
        permission = Manifest.permission.CALL_PHONE,
        title = "Direct Calling Permission",
        rationale = "Optional: Allows JARVIS to initiate calls directly after your confirmation. Without it, JARVIS safely opens the phone dialer instead."
    ),
    NOTIFICATIONS(
        permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.POST_NOTIFICATIONS
        } else {
            ""
        },
        title = "Notification Permission",
        rationale = "Required on Android 13+ so JARVIS can display a visible persistent indicator whenever background wake-word listening is active."
    )
}

data class JarvisUiState(
    val stage: AssistantStage = AssistantStage.IDLE,
    val audioLevel: Float = 0f,
    val liveTranscript: String = "",
    val assistantMessage: String = "Systems online. Tap the arc core or say \"Hey Jarvis\" to begin.",
    val errorBanner: String? = null,
    val pendingAction: PendingAction? = null,
    val pendingPermissionPrompt: PermissionNeedReason? = null,
    val permissions: PermissionSnapshot = PermissionSnapshot(),
    val speechRecognitionAvailable: Boolean = true,
    val wakeTelemetry: WakeServiceTelemetry = WakeServiceTelemetry(),
    val settings: JarvisSettings = JarvisSettings(),
    val roadmap: List<SkillCapabilityInfo> = SkillRoadmapRegistry.capabilities
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as JarvisApplication
    private val historyRepository = app.historyRepository
    private val preferencesRepository = app.preferencesRepository
    private val contactsRepository = app.contactsRepository
    private val actionExecutor = app.phoneActionExecutor

    private val voiceManager = VoiceRecognizerManager(application)
    private val ttsManager = JarvisTtsManager(application)

    private val _uiState = MutableStateFlow(
        JarvisUiState(
            speechRecognitionAvailable = voiceManager.isSpeechRecognitionAvailable()
        )
    )
    val uiState: StateFlow<JarvisUiState> = _uiState.asStateFlow()

    val commandHistory: StateFlow<List<CommandHistoryEntity>> =
        historyRepository.commandHistory.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private var deferredCommandAfterContactsPermission: String? = null
    private var deferredStartMicAfterAudioPermission = false
    private var deferredStartWakeAfterPermissions = false

    init {
        refreshPermissions()

        viewModelScope.launch {
            preferencesRepository.settings.collectLatest { settings ->
                _uiState.update { state ->
                    val updatedMsg = if (state.stage == AssistantStage.IDLE &&
                        state.liveTranscript.isBlank() &&
                        state.pendingAction == null
                    ) {
                        "Systems online. Tap the core or say \"Hey ${settings.assistantName}\" to begin."
                    } else {
                        state.assistantMessage
                    }
                    state.copy(settings = settings, assistantMessage = updatedMsg)
                }
            }
        }

        viewModelScope.launch {
            WakeWordBus.telemetry.collectLatest { telemetry ->
                _uiState.update { state ->
                    val nextStage = if (state.stage == AssistantStage.IDLE &&
                        telemetry.state == WakeServiceState.STANDBY_LISTENING
                    ) {
                        AssistantStage.WAKE_STANDBY
                    } else if (state.stage == AssistantStage.WAKE_STANDBY &&
                        telemetry.state == WakeServiceState.STOPPED
                    ) {
                        AssistantStage.IDLE
                    } else {
                        state.stage
                    }
                    state.copy(wakeTelemetry = telemetry, stage = nextStage)
                }
            }
        }

        viewModelScope.launch {
            WakeWordBus.events.collectLatest { event ->
                when (event) {
                    is WakeWordEvent.Triggered -> onWakeWordTriggered(event.fullTranscript)
                }
            }
        }

        viewModelScope.launch {
            ttsManager.isSpeaking.collectLatest { speaking ->
                _uiState.update { state ->
                    val nextStage = when {
                        speaking && state.stage != AssistantStage.AWAITING_CALL_CONFIRMATION &&
                            state.stage != AssistantStage.AWAITING_SMS_CONFIRMATION &&
                            state.stage != AssistantStage.AWAITING_SMS_BODY -> AssistantStage.SPEAKING
                        !speaking && state.stage == AssistantStage.SPEAKING -> resetStageAfterAction()
                        else -> state.stage
                    }
                    state.copy(stage = nextStage)
                }
            }
        }
    }

    fun refreshPermissions() {
        val ctx = getApplication<Application>()
        val recordAudio = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val readContacts = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        val callPhone = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        val postNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val powerManager = ctx.getSystemService(PowerManager::class.java)
        val ignoringBattery = powerManager?.isIgnoringBatteryOptimizations(ctx.packageName) ?: false

        _uiState.update {
            it.copy(
                permissions = PermissionSnapshot(
                    recordAudio = recordAudio,
                    readContacts = readContacts,
                    callPhone = callPhone,
                    postNotifications = postNotifications,
                    ignoringBatteryOptimizations = ignoringBattery
                )
            )
        }
    }

    fun onPermissionResult(permission: String, granted: Boolean) {
        refreshPermissions()
        _uiState.update { it.copy(pendingPermissionPrompt = null) }

        if (!granted) {
            val friendly = when (permission) {
                Manifest.permission.RECORD_AUDIO -> "Microphone access was denied. You can still type commands below or grant it in Settings."
                Manifest.permission.READ_CONTACTS -> "Contacts permission is needed to find people by name. You can still say or type a phone number."
                Manifest.permission.CALL_PHONE -> "Call Phone permission wasn't granted. JARVIS will open the phone dialer instead."
                else -> "Notification permission is required before starting background wake-word standby."
            }
            _uiState.update { it.copy(errorBanner = friendly) }
            deferredCommandAfterContactsPermission = null
            deferredStartMicAfterAudioPermission = false
            deferredStartWakeAfterPermissions = false
            return
        }

        when (permission) {
            Manifest.permission.RECORD_AUDIO -> {
                if (deferredStartWakeAfterPermissions) {
                    deferredStartWakeAfterPermissions = false
                    enableWakeWordStandby(true)
                } else if (deferredStartMicAfterAudioPermission) {
                    deferredStartMicAfterAudioPermission = false
                    startVoiceListening()
                }
            }
            Manifest.permission.POST_NOTIFICATIONS -> {
                if (deferredStartWakeAfterPermissions) {
                    deferredStartWakeAfterPermissions = false
                    enableWakeWordStandby(true)
                }
            }
            Manifest.permission.READ_CONTACTS -> {
                val pending = deferredCommandAfterContactsPermission
                deferredCommandAfterContactsPermission = null
                if (!pending.isNullOrBlank()) {
                    processCommandText(pending)
                }
            }
            Manifest.permission.CALL_PHONE -> {
                val pending = _uiState.value.pendingAction
                if (pending is PendingAction.CallConfirmation) {
                    confirmPendingAction()
                }
            }
        }
    }

    fun dismissPermissionPrompt() {
        deferredCommandAfterContactsPermission = null
        deferredStartMicAfterAudioPermission = false
        deferredStartWakeAfterPermissions = false
        _uiState.update { it.copy(pendingPermissionPrompt = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorBanner = null) }
    }

    fun onMicOrbTapped() {
        val current = _uiState.value
        if (current.stage == AssistantStage.LISTENING) {
            stopVoiceListening()
            return
        }
        ttsManager.stop()
        startVoiceListening()
    }

    fun startVoiceListening(promptHint: String? = null) {
        refreshPermissions()
        if (!_uiState.value.permissions.recordAudio) {
            deferredStartMicAfterAudioPermission = true
            _uiState.update {
                it.copy(
                    pendingPermissionPrompt = PermissionNeedReason.MICROPHONE,
                    errorBanner = null
                )
            }
            return
        }

        // Pause background wake service while foreground recognizer holds the mic
        WakeWordService.yieldMicrophone(getApplication())

        _uiState.update {
            it.copy(
                stage = AssistantStage.LISTENING,
                audioLevel = 0.1f,
                liveTranscript = "",
                errorBanner = null
            )
        }

        voiceManager.startListening(
            callbacks = object : VoiceRecognitionCallbacks {
                override fun onReady() {
                    _uiState.update { it.copy(stage = AssistantStage.LISTENING) }
                }

                override fun onRmsChanged(normalizedLevel: Float) {
                    _uiState.update { it.copy(audioLevel = normalizedLevel) }
                }

                override fun onPartialText(partial: String) {
                    _uiState.update { it.copy(liveTranscript = partial) }
                }

                override fun onFinalText(result: String) {
                    _uiState.update {
                        it.copy(
                            liveTranscript = result,
                            audioLevel = 0f,
                            stage = AssistantStage.PROCESSING
                        )
                    }
                    handleSpokenUtterance(result)
                }

                override fun onSpeechError(errorCode: Int, userMessage: String) {
                    _uiState.update { state ->
                        val fallbackStage = when {
                            state.pendingAction is PendingAction.CallConfirmation -> AssistantStage.AWAITING_CALL_CONFIRMATION
                            state.pendingAction is PendingAction.SmsDraft && state.pendingAction.needsBodyDictation -> AssistantStage.AWAITING_SMS_BODY
                            state.pendingAction is PendingAction.SmsDraft -> AssistantStage.AWAITING_SMS_CONFIRMATION
                            else -> resetStageAfterAction()
                        }
                        state.copy(
                            stage = fallbackStage,
                            audioLevel = 0f,
                            errorBanner = userMessage
                        )
                    }
                    if (_uiState.value.settings.wakeWordServiceEnabled) {
                        WakeWordService.resumeMicrophone(getApplication())
                    }
                }
            },
            promptHint = promptHint
        )
    }

    fun stopVoiceListening() {
        voiceManager.stopListening()
        _uiState.update { state ->
            state.copy(
                stage = resetStageAfterAction(),
                audioLevel = 0f
            )
        }
        if (_uiState.value.settings.wakeWordServiceEnabled) {
            WakeWordService.resumeMicrophone(getApplication())
        }
    }

    fun onWakeWordTriggered(fullTranscript: String) {
        val assistantName = _uiState.value.settings.assistantName
        val parsed = CommandParser.parse(fullTranscript, assistantName)
        if (parsed is ParsedCommand.WakeOnly) {
            _uiState.update {
                it.copy(
                    liveTranscript = fullTranscript,
                    assistantMessage = "Yes? I'm listening."
                )
            }
            speakAndThen("Yes? I'm listening.") {
                startVoiceListening("Speak your command")
            }
        } else {
            _uiState.update { it.copy(liveTranscript = fullTranscript) }
            processCommandText(fullTranscript)
        }
    }

    private fun handleSpokenUtterance(utterance: String) {
        val state = _uiState.value
        val pending = state.pendingAction

        // 1. If awaiting SMS body dictation
        if (pending is PendingAction.SmsDraft && state.stage == AssistantStage.AWAITING_SMS_BODY) {
            val cleanedBody = utterance.trim()
            val updated = pending.copy(messageBody = cleanedBody, needsBodyDictation = false)
            _uiState.update {
                it.copy(
                    pendingAction = updated,
                    stage = AssistantStage.AWAITING_SMS_CONFIRMATION,
                    assistantMessage = "Draft for ${pending.contact.displayName}: \"$cleanedBody\". Confirm to send?"
                )
            }
            askConfirmationViaVoice("Ready to text ${pending.contact.displayName}: $cleanedBody. Say send to confirm, or cancel.")
            return
        }

        // 2. If awaiting Call or SMS confirmation
        if (pending != null &&
            (state.stage == AssistantStage.AWAITING_CALL_CONFIRMATION ||
                state.stage == AssistantStage.AWAITING_SMS_CONFIRMATION)
        ) {
            val reply = CommandParser.parseConfirmation(utterance, state.settings.assistantName)
            if (reply != null) {
                if (reply.confirmed) {
                    confirmPendingAction()
                } else {
                    cancelPendingAction(byVoice = true)
                }
                return
            }
        }

        // 3. Otherwise parse as a fresh command
        processCommandText(utterance)
    }

    fun processCommandText(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return

        _uiState.update {
            it.copy(
                liveTranscript = trimmed,
                errorBanner = null,
                stage = AssistantStage.PROCESSING
            )
        }

        val assistantName = _uiState.value.settings.assistantName
        val parsed = CommandParser.parse(trimmed, assistantName)

        viewModelScope.launch {
            when (parsed) {
                is ParsedCommand.WakeOnly -> {
                    val msg = "Yes? Tell me who to call or text."
                    _uiState.update { it.copy(assistantMessage = msg) }
                    historyRepository.logCommand(
                        rawCommand = trimmed,
                        actionType = "WAKE",
                        assistantResponse = msg,
                        status = "EXECUTED"
                    )
                    speakAndThen(msg) {
                        if (_uiState.value.permissions.recordAudio) {
                            startVoiceListening("Listening for command")
                        }
                    }
                }

                is ParsedCommand.DialNumber -> {
                    val synthetic = ContactMatch(
                        id = "direct_number",
                        displayName = parsed.phoneNumber,
                        phoneNumber = parsed.phoneNumber,
                        phoneTypeLabel = "Phone Number",
                        matchScore = 100
                    )
                    presentCallConfirmation(synthetic, listOf(synthetic), trimmed)
                }

                is ParsedCommand.CallContact -> {
                    if (!contactsRepository.hasContactsPermission()) {
                        deferredCommandAfterContactsPermission = trimmed
                        _uiState.update {
                            it.copy(
                                stage = resetStageAfterAction(),
                                pendingPermissionPrompt = PermissionNeedReason.CONTACTS,
                                assistantMessage = "Contacts permission is needed to find ${parsed.contactQuery}."
                            )
                        }
                        return@launch
                    }

                    val matches = contactsRepository.findMatchingContacts(parsed.contactQuery)
                    if (matches.isEmpty()) {
                        val msg = "I couldn't find \"${parsed.contactQuery}\" in your contacts."
                        _uiState.update {
                            it.copy(
                                stage = resetStageAfterAction(),
                                assistantMessage = msg,
                                errorBanner = msg
                            )
                        }
                        historyRepository.logCommand(
                            rawCommand = trimmed,
                            actionType = "CALL",
                            targetName = parsed.contactQuery,
                            assistantResponse = msg,
                            status = "FAILED"
                        )
                        speakOnly(msg)
                        resumeWakeIfNeeded()
                    } else {
                        presentCallConfirmation(matches.first(), matches, trimmed)
                    }
                }

                is ParsedCommand.SendSms -> {
                    if (!contactsRepository.hasContactsPermission()) {
                        deferredCommandAfterContactsPermission = trimmed
                        _uiState.update {
                            it.copy(
                                stage = resetStageAfterAction(),
                                pendingPermissionPrompt = PermissionNeedReason.CONTACTS,
                                assistantMessage = "Contacts permission is needed to find the recipient."
                            )
                        }
                        return@launch
                    }

                    val (matches, body) = if (parsed.explicitRecipient != null) {
                        contactsRepository.findMatchingContacts(parsed.explicitRecipient) to parsed.explicitBody
                    } else {
                        contactsRepository.resolveSmsTargetAndBody(parsed.recipientAndOptionalBody)
                    }

                    if (matches.isEmpty()) {
                        val targetLabel = parsed.explicitRecipient ?: parsed.recipientAndOptionalBody
                        val msg = "I couldn't find a contact matching \"$targetLabel\"."
                        _uiState.update {
                            it.copy(
                                stage = resetStageAfterAction(),
                                assistantMessage = msg,
                                errorBanner = msg
                            )
                        }
                        historyRepository.logCommand(
                            rawCommand = trimmed,
                            actionType = "SMS",
                            targetName = targetLabel,
                            assistantResponse = msg,
                            status = "FAILED"
                        )
                        speakOnly(msg)
                        resumeWakeIfNeeded()
                    } else {
                        val chosen = matches.first()
                        val hasBody = !body.isNullOrBlank()
                        val draft = PendingAction.SmsDraft(
                            contact = chosen,
                            candidates = matches,
                            messageBody = body.orEmpty(),
                            needsBodyDictation = !hasBody,
                            rawCommand = trimmed
                        )
                        if (hasBody) {
                            val prompt = "Draft message to ${chosen.displayName}: \"${body}\". Should I send it?"
                            _uiState.update {
                                it.copy(
                                    pendingAction = draft,
                                    stage = AssistantStage.AWAITING_SMS_CONFIRMATION,
                                    assistantMessage = prompt
                                )
                            }
                            askConfirmationViaVoice("Ready to text ${chosen.displayName}: $body. Say send to confirm, or cancel.")
                        } else {
                            val prompt = "Found ${chosen.displayName} (${chosen.phoneNumber}). What message would you like to send?"
                            _uiState.update {
                                it.copy(
                                    pendingAction = draft,
                                    stage = AssistantStage.AWAITING_SMS_BODY,
                                    assistantMessage = prompt
                                )
                            }
                            speakAndThen("Found ${chosen.displayName}. What should the message say?") {
                                if (_uiState.value.permissions.recordAudio) {
                                    startVoiceListening("Dictate SMS message")
                                }
                            }
                        }
                    }
                }

                is ParsedCommand.ConfirmationReply -> {
                    val msg = "There is no pending call or message to confirm right now."
                    _uiState.update {
                        it.copy(stage = resetStageAfterAction(), assistantMessage = msg)
                    }
                    speakOnly(msg)
                    resumeWakeIfNeeded()
                }

                is ParsedCommand.PlannedSkillRequest -> {
                    val msg = "${parsed.category.displayName} is scheduled for an upcoming JARVIS stage (${parsed.category.stageDescription}). Calling, SMS, and Wake-Word are active now."
                    _uiState.update {
                        it.copy(
                            stage = resetStageAfterAction(),
                            assistantMessage = msg
                        )
                    }
                    historyRepository.logCommand(
                        rawCommand = trimmed,
                        actionType = parsed.category.name,
                        assistantResponse = msg,
                        status = "PLANNED_SKILL"
                    )
                    speakOnly("${parsed.category.displayName} is not active yet in this first stage. Right now I can call or text your contacts.")
                    resumeWakeIfNeeded()
                }

                is ParsedCommand.UnknownCommand -> {
                    val msg = "I didn't recognize an active command in \"$trimmed\". Try \"Call Dad\" or \"Text Mom\"."
                    _uiState.update {
                        it.copy(
                            stage = resetStageAfterAction(),
                            assistantMessage = msg
                        )
                    }
                    historyRepository.logCommand(
                        rawCommand = trimmed,
                        actionType = "UNKNOWN",
                        assistantResponse = msg,
                        status = "FAILED"
                    )
                    speakOnly("I can help you call or text contacts right now. Try saying Call Dad, or Text Mom.")
                    resumeWakeIfNeeded()
                }
            }
        }
    }

    private fun presentCallConfirmation(
        chosen: ContactMatch,
        candidates: List<ContactMatch>,
        rawCommand: String
    ) {
        val prompt = "Found ${chosen.displayName} (${chosen.phoneTypeLabel}: ${chosen.phoneNumber}). Confirm to place the call?"
        _uiState.update {
            it.copy(
                pendingAction = PendingAction.CallConfirmation(
                    contact = chosen,
                    candidates = candidates,
                    rawCommand = rawCommand
                ),
                stage = AssistantStage.AWAITING_CALL_CONFIRMATION,
                assistantMessage = prompt
            )
        }
        askConfirmationViaVoice("Found ${chosen.displayName}. Should I place the call? Say confirm or cancel.")
    }

    private fun askConfirmationViaVoice(spokenPrompt: String) {
        val settings = _uiState.value.settings
        if (settings.autoSpeakResponses) {
            ttsManager.speak(spokenPrompt, settings.ttsSpeechRate) {
                if (settings.voiceConfirmationEnabled && _uiState.value.permissions.recordAudio) {
                    startVoiceListening("Say confirm or cancel")
                }
            }
        } else if (settings.voiceConfirmationEnabled && _uiState.value.permissions.recordAudio) {
            startVoiceListening("Say confirm or cancel")
        }
    }

    fun selectCandidateContact(contact: ContactMatch) {
        _uiState.update { state ->
            when (val pending = state.pendingAction) {
                is PendingAction.CallConfirmation -> state.copy(
                    pendingAction = pending.copy(contact = contact),
                    assistantMessage = "Selected ${contact.displayName} (${contact.phoneNumber}). Ready to call."
                )
                is PendingAction.SmsDraft -> state.copy(
                    pendingAction = pending.copy(contact = contact),
                    assistantMessage = "Selected ${contact.displayName} (${contact.phoneNumber}) for SMS."
                )
                null -> state
            }
        }
    }

    fun updateSmsDraftBody(newBody: String) {
        _uiState.update { state ->
            val pending = state.pendingAction as? PendingAction.SmsDraft ?: return@update state
            state.copy(
                pendingAction = pending.copy(
                    messageBody = newBody,
                    needsBodyDictation = false
                ),
                stage = AssistantStage.AWAITING_SMS_CONFIRMATION
            )
        }
    }

    fun confirmPendingAction() {
        val pending = _uiState.value.pendingAction ?: return
        val settings = _uiState.value.settings

        viewModelScope.launch {
            when (pending) {
                is PendingAction.CallConfirmation -> {
                    when (val result = actionExecutor.placeCall(pending.contact.phoneNumber, settings.useDirectCall)) {
                        is ActionExecutionResult.Success -> {
                            val msg = "Calling ${pending.contact.displayName} at ${pending.contact.phoneNumber}."
                            _uiState.update {
                                it.copy(
                                    pendingAction = null,
                                    stage = resetStageAfterAction(),
                                    assistantMessage = msg,
                                    errorBanner = null
                                )
                            }
                            historyRepository.logCommand(
                                rawCommand = pending.rawCommand,
                                actionType = "CALL",
                                targetName = pending.contact.displayName,
                                targetPhone = pending.contact.phoneNumber,
                                assistantResponse = msg,
                                status = "EXECUTED"
                            )
                            speakOnly("Calling ${pending.contact.displayName}.")
                            resumeWakeIfNeeded()
                        }
                        is ActionExecutionResult.MissingPermission -> {
                            _uiState.update {
                                it.copy(
                                    pendingPermissionPrompt = PermissionNeedReason.CALL_PHONE,
                                    errorBanner = result.message
                                )
                            }
                        }
                        is ActionExecutionResult.Failure -> {
                            _uiState.update {
                                it.copy(
                                    pendingAction = null,
                                    stage = resetStageAfterAction(),
                                    errorBanner = result.message,
                                    assistantMessage = result.message
                                )
                            }
                            historyRepository.logCommand(
                                rawCommand = pending.rawCommand,
                                actionType = "CALL",
                                targetName = pending.contact.displayName,
                                targetPhone = pending.contact.phoneNumber,
                                assistantResponse = result.message,
                                status = "FAILED"
                            )
                            resumeWakeIfNeeded()
                        }
                    }
                }

                is PendingAction.SmsDraft -> {
                    if (pending.messageBody.isBlank()) {
                        _uiState.update {
                            it.copy(
                                stage = AssistantStage.AWAITING_SMS_BODY,
                                errorBanner = "Please enter or dictate a message before sending."
                            )
                        }
                        return@launch
                    }

                    when (val result = actionExecutor.launchSmsComposer(
                        phoneNumber = pending.contact.phoneNumber,
                        messageBody = pending.messageBody
                    )) {
                        is ActionExecutionResult.Success -> {
                            val msg = "Opened SMS draft for ${pending.contact.displayName}."
                            _uiState.update {
                                it.copy(
                                    pendingAction = null,
                                    stage = resetStageAfterAction(),
                                    assistantMessage = msg,
                                    errorBanner = null
                                )
                            }
                            historyRepository.logCommand(
                                rawCommand = pending.rawCommand,
                                actionType = "SMS",
                                targetName = pending.contact.displayName,
                                targetPhone = pending.contact.phoneNumber,
                                messageBody = pending.messageBody,
                                assistantResponse = msg,
                                status = "EXECUTED"
                            )
                            speakOnly("Opening your SMS message to ${pending.contact.displayName}.")
                            resumeWakeIfNeeded()
                        }
                        is ActionExecutionResult.Failure,
                        is ActionExecutionResult.MissingPermission -> {
                            val err = when (result) {
                                is ActionExecutionResult.Failure -> result.message
                                is ActionExecutionResult.MissingPermission -> result.message
                                else -> "Failed to open SMS app."
                            }
                            _uiState.update {
                                it.copy(
                                    pendingAction = null,
                                    stage = resetStageAfterAction(),
                                    errorBanner = err,
                                    assistantMessage = err
                                )
                            }
                            historyRepository.logCommand(
                                rawCommand = pending.rawCommand,
                                actionType = "SMS",
                                targetName = pending.contact.displayName,
                                targetPhone = pending.contact.phoneNumber,
                                messageBody = pending.messageBody,
                                assistantResponse = err,
                                status = "FAILED"
                            )
                            resumeWakeIfNeeded()
                        }
                    }
                }
            }
        }
    }

    fun placeCallViaDialerFallback() {
        val pending = _uiState.value.pendingAction as? PendingAction.CallConfirmation ?: return
        viewModelScope.launch {
            when (val result = actionExecutor.placeCall(pending.contact.phoneNumber, preferDirectCall = false)) {
                is ActionExecutionResult.Success -> {
                    val msg = "Opened phone dialer for ${pending.contact.displayName}."
                    _uiState.update {
                        it.copy(
                            pendingAction = null,
                            pendingPermissionPrompt = null,
                            stage = resetStageAfterAction(),
                            assistantMessage = msg,
                            errorBanner = null
                        )
                    }
                    historyRepository.logCommand(
                        rawCommand = pending.rawCommand,
                        actionType = "CALL",
                        targetName = pending.contact.displayName,
                        targetPhone = pending.contact.phoneNumber,
                        assistantResponse = msg,
                        status = "EXECUTED"
                    )
                    resumeWakeIfNeeded()
                }
                else -> Unit
            }
        }
    }

    fun cancelPendingAction(byVoice: Boolean = false) {
        val pending = _uiState.value.pendingAction
        ttsManager.stop()
        voiceManager.cancelAndRelease()
        val msg = "Action cancelled."
        _uiState.update {
            it.copy(
                pendingAction = null,
                stage = resetStageAfterAction(),
                assistantMessage = msg,
                errorBanner = null
            )
        }
        if (pending != null) {
            viewModelScope.launch {
                val (type, name, phone, raw) = when (pending) {
                    is PendingAction.CallConfirmation -> listOf(
                        "CALL",
                        pending.contact.displayName,
                        pending.contact.phoneNumber,
                        pending.rawCommand
                    )
                    is PendingAction.SmsDraft -> listOf(
                        "SMS",
                        pending.contact.displayName,
                        pending.contact.phoneNumber,
                        pending.rawCommand
                    )
                }
                historyRepository.logCommand(
                    rawCommand = raw,
                    actionType = type,
                    targetName = name,
                    targetPhone = phone,
                    assistantResponse = if (byVoice) "Cancelled by voice." else "Cancelled by user.",
                    status = "CANCELLED"
                )
            }
        }
        speakOnly("Cancelled.")
        resumeWakeIfNeeded()
    }

    fun enableWakeWordStandby(enable: Boolean) {
        refreshPermissions()
        if (!enable) {
            viewModelScope.launch {
                preferencesRepository.setWakeWordServiceEnabled(false)
            }
            WakeWordService.stop(getApplication())
            _uiState.update { it.copy(stage = AssistantStage.IDLE) }
            return
        }

        val perms = _uiState.value.permissions
        if (!perms.recordAudio) {
            deferredStartWakeAfterPermissions = true
            _uiState.update { it.copy(pendingPermissionPrompt = PermissionNeedReason.MICROPHONE) }
            return
        }
        if (!perms.postNotifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            deferredStartWakeAfterPermissions = true
            _uiState.update { it.copy(pendingPermissionPrompt = PermissionNeedReason.NOTIFICATIONS) }
            return
        }

        viewModelScope.launch {
            preferencesRepository.setWakeWordServiceEnabled(true)
        }
        WakeWordService.start(getApplication())
    }

    fun updateAssistantName(name: String) {
        viewModelScope.launch {
            preferencesRepository.setAssistantName(name)
        }
    }

    fun setUseDirectCall(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setUseDirectCall(enabled)
        }
    }

    fun setVoiceConfirmation(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setVoiceConfirmationEnabled(enabled)
        }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoSpeakResponses(enabled)
        }
    }

    fun setTtsSpeechRate(rate: Float) {
        viewModelScope.launch {
            preferencesRepository.setTtsSpeechRate(rate)
        }
    }

    fun testAssistantVoice() {
        val name = _uiState.value.settings.assistantName
        ttsManager.speak(
            "Hello. I am $name, your personal voice assistant. All systems are operational.",
            _uiState.value.settings.ttsSpeechRate
        )
    }

    fun deleteHistoryEntry(id: Long) {
        viewModelScope.launch { historyRepository.deleteEntry(id) }
    }

    fun clearCommandHistory() {
        viewModelScope.launch { historyRepository.clearHistory() }
    }

    private fun speakOnly(text: String) {
        val settings = _uiState.value.settings
        if (settings.autoSpeakResponses) {
            ttsManager.speak(text, settings.ttsSpeechRate)
        }
    }

    private fun speakAndThen(text: String, onDone: () -> Unit) {
        val settings = _uiState.value.settings
        if (settings.autoSpeakResponses) {
            ttsManager.speak(text, settings.ttsSpeechRate, onDone)
        } else {
            onDone()
        }
    }

    private fun resumeWakeIfNeeded() {
        if (_uiState.value.settings.wakeWordServiceEnabled) {
            WakeWordService.resumeMicrophone(getApplication())
        }
    }

    private fun resetStageAfterAction(): AssistantStage {
        return if (_uiState.value.wakeTelemetry.state == WakeServiceState.STANDBY_LISTENING) {
            AssistantStage.WAKE_STANDBY
        } else {
            AssistantStage.IDLE
        }
    }

    override fun onCleared() {
        voiceManager.cancelAndRelease()
        ttsManager.shutdown()
        super.onCleared()
    }
}
