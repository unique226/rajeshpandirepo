package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.model.AssistantStage
import com.example.domain.model.ContactMatch
import com.example.domain.model.PendingAction
import com.example.service.WakeServiceState
import com.example.ui.JarvisUiState
import com.example.ui.components.ArcReactorOrb
import com.example.ui.theme.JarvisCobalt
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisDeepNavy
import com.example.ui.theme.JarvisError
import com.example.ui.theme.JarvisIceBlue
import com.example.ui.theme.JarvisObsidian
import com.example.ui.theme.JarvisOutline
import com.example.ui.theme.JarvisOutlineGlow
import com.example.ui.theme.JarvisSuccess
import com.example.ui.theme.JarvisSurface
import com.example.ui.theme.JarvisSurfaceVariant
import com.example.ui.theme.JarvisWarning

@Composable
fun JarvisConsoleScreen(
    state: JarvisUiState,
    onMicClick: () -> Unit,
    onSubmitTextCommand: (String) -> Unit,
    onSelectCandidate: (ContactMatch) -> Unit,
    onUpdateSmsBody: (String) -> Unit,
    onDictateSmsBody: () -> Unit,
    onConfirmAction: () -> Unit,
    onCancelAction: () -> Unit,
    onToggleWakeStandby: (Boolean) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    var typedCommand by rememberSaveable { mutableStateOf("") }
    val scrollState = rememberScrollState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        JarvisObsidian,
                        JarvisDeepNavy,
                        JarvisObsidian
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .statusBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top HUD Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = state.settings.assistantName.uppercase(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = JarvisIceBlue
                    )
                    Text(
                        text = "WAKE PHRASE: \"HEY ${state.settings.assistantName.uppercase()}\"",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Quick Wake-Word Standby Pill
                val isWakeActive = state.settings.wakeWordServiceEnabled &&
                    state.wakeTelemetry.state != WakeServiceState.STOPPED
                FilterChip(
                    selected = isWakeActive,
                    onClick = { onToggleWakeStandby(!state.settings.wakeWordServiceEnabled) },
                    label = {
                        Text(
                            text = if (isWakeActive) "STANDBY ON" else "STANDBY OFF",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Hearing,
                            contentDescription = "Wake-word standby",
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = JarvisCyan.copy(alpha = 0.18f),
                        selectedLabelColor = JarvisCyan,
                        selectedLeadingIconColor = JarvisCyan
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isWakeActive,
                        borderColor = JarvisOutline,
                        selectedBorderColor = JarvisCyan
                    ),
                    modifier = Modifier.testTag("wake_standby_toggle")
                )
            }

            // Stage Status Indicator Pill
            StageStatusPill(stage = state.stage, wakeDetail = state.wakeTelemetry.statusDetail)

            // Centerpiece Glowing Arc Reactor Orb + Large Mic Button
            ArcReactorOrb(
                stage = state.stage,
                audioLevel = state.audioLevel,
                onMicClick = onMicClick
            )

            Text(
                text = when (state.stage) {
                    AssistantStage.LISTENING -> "Listening... tap core to finish"
                    AssistantStage.PROCESSING -> "Analyzing command..."
                    AssistantStage.SPEAKING -> "Speaking..."
                    AssistantStage.AWAITING_CALL_CONFIRMATION -> "Awaiting call confirmation"
                    AssistantStage.AWAITING_SMS_BODY -> "Dictate or type your SMS message"
                    AssistantStage.AWAITING_SMS_CONFIRMATION -> "Review & confirm SMS dispatch"
                    AssistantStage.WAKE_STANDBY -> "Wake standby active — say \"Hey ${state.settings.assistantName}\" or tap core"
                    AssistantStage.IDLE -> "Tap the core to speak"
                },
                style = MaterialTheme.typography.labelMedium,
                color = JarvisCyan,
                textAlign = TextAlign.Center
            )

            // Error Banner (SpeechRecognizer errors, missing contact, etc.)
            AnimatedVisibility(
                visible = state.errorBanner != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                state.errorBanner?.let { errorText ->
                    Surface(
                        color = JarvisError.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, JarvisError.copy(alpha = 0.6f)),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = "Error",
                                tint = JarvisError
                            )
                            Text(
                                text = errorText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissError,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss error",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Live Transcript & Assistant Response HUD Card
            Surface(
                color = JarvisSurface,
                border = BorderStroke(1.dp, JarvisOutlineGlow.copy(alpha = 0.7f)),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.liveTranscript.isNotBlank()) {
                        Text(
                            text = "YOU SAID",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "\"${state.liveTranscript}\"",
                            style = MaterialTheme.typography.bodyLarge,
                            color = JarvisIceBlue
                        )
                    }

                    Text(
                        text = state.settings.assistantName.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = JarvisCyan
                    )
                    Text(
                        text = state.assistantMessage,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Pending Action Confirmation Card (Call or SMS)
            AnimatedVisibility(visible = state.pendingAction != null) {
                when (val pending = state.pendingAction) {
                    is PendingAction.CallConfirmation -> {
                        CallConfirmationCard(
                            pending = pending,
                            useDirectCall = state.settings.useDirectCall,
                            onSelectCandidate = onSelectCandidate,
                            onConfirm = onConfirmAction,
                            onCancel = onCancelAction
                        )
                    }
                    is PendingAction.SmsDraft -> {
                        SmsDraftCard(
                            pending = pending,
                            onSelectCandidate = onSelectCandidate,
                            onUpdateBody = onUpdateSmsBody,
                            onDictateBody = onDictateSmsBody,
                            onConfirmSend = onConfirmAction,
                            onCancel = onCancelAction
                        )
                    }
                    null -> Unit
                }
            }

            // Quick Sample Voice / Tap Command Chips
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "QUICK COMMANDS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val name = state.settings.assistantName
                val samples = listOf(
                    "Hey $name, call Dad",
                    "Hey $name, text Mom",
                    "Text Alex I'm on my way"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    samples.forEach { sample ->
                        AssistChip(
                            onClick = { onSubmitTextCommand(sample) },
                            label = {
                                Text(
                                    text = sample,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = JarvisSurfaceVariant,
                                labelColor = JarvisIceBlue
                            ),
                            border = AssistChipDefaults.assistChipBorder(
                                enabled = true,
                                borderColor = JarvisOutline
                            )
                        )
                    }
                }
            }

            // Keyboard Command Input (fallback when mic is unavailable or in quiet environments)
            OutlinedTextField(
                value = typedCommand,
                onValueChange = { typedCommand = it },
                placeholder = {
                    Text(
                        text = "Type a command (e.g. Hey ${state.settings.assistantName}, call Dad)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (typedCommand.isNotBlank()) {
                            onSubmitTextCommand(typedCommand)
                            typedCommand = ""
                        }
                    }
                ),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            if (typedCommand.isNotBlank()) {
                                onSubmitTextCommand(typedCommand)
                                typedCommand = ""
                            }
                        },
                        modifier = Modifier.testTag("send_command_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send command",
                            tint = JarvisCyan
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = JarvisCyan,
                    unfocusedBorderColor = JarvisOutline,
                    focusedContainerColor = JarvisSurface,
                    unfocusedContainerColor = JarvisSurface
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("command_text_input")
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun StageStatusPill(stage: AssistantStage, wakeDetail: String) {
    val (label, color) = when (stage) {
        AssistantStage.IDLE -> "IDLE • READY" to JarvisCobalt
        AssistantStage.WAKE_STANDBY -> "WAKE STANDBY ACTIVE" to JarvisSuccess
        AssistantStage.LISTENING -> "LISTENING" to JarvisCyan
        AssistantStage.PROCESSING -> "PROCESSING" to JarvisIceBlue
        AssistantStage.SPEAKING -> "SPEAKING" to JarvisCobalt
        AssistantStage.AWAITING_CALL_CONFIRMATION -> "CONFIRM CALL" to JarvisWarning
        AssistantStage.AWAITING_SMS_BODY -> "DICTATE SMS" to JarvisWarning
        AssistantStage.AWAITING_SMS_CONFIRMATION -> "CONFIRM SMS" to JarvisWarning
    }

    Surface(
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(color = color, shape = RoundedCornerShape(50))
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = color
            )
            if (stage == AssistantStage.WAKE_STANDBY && wakeDetail.isNotBlank()) {
                Text(
                    text = "• Mic Visible",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CallConfirmationCard(
    pending: PendingAction.CallConfirmation,
    useDirectCall: Boolean,
    onSelectCandidate: (ContactMatch) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        color = JarvisSurfaceVariant,
        border = BorderStroke(1.5.dp, JarvisCyan),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("call_confirmation_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = null,
                    tint = JarvisCyan
                )
                Column {
                    Text(
                        text = "CONFIRM PHONE CALL",
                        style = MaterialTheme.typography.labelMedium,
                        color = JarvisCyan
                    )
                    Text(
                        text = pending.contact.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Text(
                text = "${pending.contact.phoneTypeLabel}: ${pending.contact.phoneNumber}",
                style = MaterialTheme.typography.labelMedium,
                color = JarvisIceBlue
            )

            if (pending.candidates.size > 1) {
                Text(
                    text = "Other matching contacts:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pending.candidates.forEach { candidate ->
                        val selected = candidate.id == pending.contact.id &&
                            candidate.phoneNumber == pending.contact.phoneNumber
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCandidate(candidate) },
                            label = {
                                Text("${candidate.displayName} (${candidate.phoneTypeLabel})")
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cancel_action_button")
                ) {
                    Text("Cancel")
                }

                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JarvisCyan,
                        contentColor = JarvisObsidian
                    ),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("confirm_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(if (useDirectCall) "Call Now" else "Open Dialer")
                }
            }
        }
    }
}

@Composable
private fun SmsDraftCard(
    pending: PendingAction.SmsDraft,
    onSelectCandidate: (ContactMatch) -> Unit,
    onUpdateBody: (String) -> Unit,
    onDictateBody: () -> Unit,
    onConfirmSend: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        color = JarvisSurfaceVariant,
        border = BorderStroke(1.5.dp, JarvisCyan),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sms_draft_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sms,
                    contentDescription = null,
                    tint = JarvisCyan
                )
                Column {
                    Text(
                        text = "SMS MESSAGE DRAFT",
                        style = MaterialTheme.typography.labelMedium,
                        color = JarvisCyan
                    )
                    Text(
                        text = "${pending.contact.displayName} • ${pending.contact.phoneNumber}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (pending.candidates.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pending.candidates.forEach { candidate ->
                        val selected = candidate.id == pending.contact.id &&
                            candidate.phoneNumber == pending.contact.phoneNumber
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCandidate(candidate) },
                            label = {
                                Text("${candidate.displayName} (${candidate.phoneTypeLabel})")
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = pending.messageBody,
                onValueChange = onUpdateBody,
                label = { Text("Message body") },
                placeholder = { Text("Speak or type your SMS message...") },
                minLines = 2,
                maxLines = 4,
                trailingIcon = {
                    IconButton(
                        onClick = onDictateBody,
                        modifier = Modifier.testTag("dictate_sms_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Dictate SMS message",
                            tint = JarvisCyan
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = JarvisCyan,
                    unfocusedBorderColor = JarvisOutline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sms_body_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cancel_sms_button")
                ) {
                    Text("Cancel")
                }

                Button(
                    onClick = onConfirmSend,
                    enabled = pending.messageBody.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JarvisCyan,
                        contentColor = JarvisObsidian
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("confirm_sms_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Send SMS")
                }
            }
        }
    }
}
