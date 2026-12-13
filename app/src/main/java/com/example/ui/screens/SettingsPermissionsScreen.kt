package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.JarvisUiState
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisDeepNavy
import com.example.ui.theme.JarvisIceBlue
import com.example.ui.theme.JarvisObsidian
import com.example.ui.theme.JarvisOutline
import com.example.ui.theme.JarvisOutlineGlow
import com.example.ui.theme.JarvisSuccess
import com.example.ui.theme.JarvisSurface
import com.example.ui.theme.JarvisSurfaceVariant
import com.example.ui.theme.JarvisWarning

@Composable
fun SettingsPermissionsScreen(
    state: JarvisUiState,
    onUpdateAssistantName: (String) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleDirectCall: (Boolean) -> Unit,
    onToggleVoiceConfirmation: (Boolean) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onUpdateSpeechRate: (Float) -> Unit,
    onTestVoice: () -> Unit,
    onRequestPermission: (String) -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAppSystemSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nameDraft by rememberSaveable(state.settings.assistantName) {
        mutableStateOf(state.settings.assistantName)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(JarvisObsidian, JarvisDeepNavy, JarvisObsidian)
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "SETTINGS & PERMISSIONS",
                style = MaterialTheme.typography.headlineMedium,
                color = JarvisIceBlue
            )

            // 1. Assistant Identity
            HudSectionCard(title = "ASSISTANT IDENTITY", icon = Icons.Rounded.SettingsApplications) {
                Text(
                    text = "Customize your wake-word name. Commands starting with \"Hey ${state.settings.assistantName}\" will trigger the assistant.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        label = { Text("Assistant Name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = JarvisCyan,
                            unfocusedBorderColor = JarvisOutline
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("assistant_name_input")
                    )
                    Button(
                        onClick = { onUpdateAssistantName(nameDraft) },
                        enabled = nameDraft.isNotBlank() && nameDraft.trim() != state.settings.assistantName,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JarvisCyan,
                            contentColor = JarvisObsidian
                        ),
                        modifier = Modifier.testTag("save_assistant_name_button")
                    ) {
                        Text("Save")
                    }
                }
            }

            // 2. Wake-Word Background Service & Android Restrictions
            HudSectionCard(title = "WAKE-WORD DETECTION", icon = Icons.Rounded.Hearing) {
                SettingSwitchRow(
                    title = "Background \"Hey ${state.settings.assistantName}\" Standby",
                    subtitle = "Runs an opt-in foreground microphone service with a visible notification.",
                    checked = state.settings.wakeWordServiceEnabled,
                    onCheckedChange = onToggleWakeWord,
                    testTag = "settings_wake_switch"
                )

                Surface(
                    color = JarvisSurfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, JarvisOutline)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "LIVE SERVICE STATUS: ${state.wakeTelemetry.state.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = JarvisCyan
                        )
                        Text(
                            text = state.wakeTelemetry.statusDetail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Privacy & Android Battery Constraints: JARVIS never secretly records or saves audio files. Android 12–14+ prohibits silent background microphone capture and limits background restarts under Doze/App Standby; a persistent notification is always visible while listening.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = if (state.permissions.ignoringBatteryOptimizations) JarvisSuccess else JarvisWarning
                        )
                        Column {
                            Text(
                                text = if (state.permissions.ignoringBatteryOptimizations) {
                                    "Battery Optimization: Unrestricted"
                                } else {
                                    "Battery Optimization: Standard"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Unrestricted mode helps prevent Doze from pausing wake standby.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenBatterySettings,
                        modifier = Modifier.testTag("battery_settings_button")
                    ) {
                        Text("Battery")
                    }
                }
            }

            // 3. Voice, Calling & TTS Preferences
            HudSectionCard(title = "VOICE & CALLING", icon = Icons.Rounded.VolumeUp) {
                SettingSwitchRow(
                    title = "Direct Call (ACTION_CALL)",
                    subtitle = "Places calls immediately after confirmation instead of opening the dialer (requires Call Phone permission).",
                    checked = state.settings.useDirectCall,
                    onCheckedChange = onToggleDirectCall,
                    testTag = "direct_call_switch"
                )
                SettingSwitchRow(
                    title = "Voice Confirmation",
                    subtitle = "Automatically listen for \"confirm\" or \"cancel\" after reading call/SMS details aloud.",
                    checked = state.settings.voiceConfirmationEnabled,
                    onCheckedChange = onToggleVoiceConfirmation,
                    testTag = "voice_confirm_switch"
                )
                SettingSwitchRow(
                    title = "Speak Responses Aloud (TTS)",
                    subtitle = "Use Android TextToSpeech for natural spoken feedback.",
                    checked = state.settings.autoSpeakResponses,
                    onCheckedChange = onToggleAutoSpeak,
                    testTag = "auto_speak_switch"
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Speech Rate: ${String.format("%.2fx", state.settings.ttsSpeechRate)}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        OutlinedButton(
                            onClick = onTestVoice,
                            modifier = Modifier.testTag("test_tts_button")
                        ) {
                            Text("Test Voice")
                        }
                    }
                    Slider(
                        value = state.settings.ttsSpeechRate,
                        onValueChange = onUpdateSpeechRate,
                        valueRange = 0.7f..1.4f,
                        colors = SliderDefaults.colors(
                            thumbColor = JarvisCyan,
                            activeTrackColor = JarvisCyan
                        )
                    )
                }
            }

            // 4. Permissions Transparency Center
            HudSectionCard(title = "PERMISSIONS CENTER", icon = Icons.Rounded.Security) {
                PermissionRow(
                    icon = Icons.Rounded.Mic,
                    title = "Microphone (RECORD_AUDIO)",
                    explanation = "Required for active voice commands and opt-in wake-word detection. Never records secretly.",
                    granted = state.permissions.recordAudio,
                    onRequest = { onRequestPermission(Manifest.permission.RECORD_AUDIO) },
                    onOpenSettings = onOpenAppSystemSettings
                )
                PermissionRow(
                    icon = Icons.Rounded.Contacts,
                    title = "Contacts (READ_CONTACTS)",
                    explanation = "Required to resolve spoken names like \"Dad\" or \"Mom\" into phone numbers.",
                    granted = state.permissions.readContacts,
                    onRequest = { onRequestPermission(Manifest.permission.READ_CONTACTS) },
                    onOpenSettings = onOpenAppSystemSettings
                )
                PermissionRow(
                    icon = Icons.Rounded.Phone,
                    title = "Call Phone (Optional)",
                    explanation = "Only needed if you enable Direct Call. Without it, JARVIS safely opens the dialer.",
                    granted = state.permissions.callPhone,
                    onRequest = { onRequestPermission(Manifest.permission.CALL_PHONE) },
                    onOpenSettings = onOpenAppSystemSettings
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PermissionRow(
                        icon = Icons.Rounded.Notifications,
                        title = "Notifications (POST_NOTIFICATIONS)",
                        explanation = "Required on Android 13+ to show the transparent standby indicator when wake-word listening is active.",
                        granted = state.permissions.postNotifications,
                        onRequest = { onRequestPermission(Manifest.permission.POST_NOTIFICATIONS) },
                        onOpenSettings = onOpenAppSystemSettings
                    )
                }
            }

            // 5. Modular Architecture & Setup Guide
            HudSectionCard(title = "MODULAR ARCHITECTURE & SETUP", icon = Icons.Rounded.Layers) {
                Text(
                    text = "JARVIS separates voice recognition, command parsing, contact resolution, and Android intent execution into modular components so future skills plug in cleanly:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                state.roadmap.forEach { skill ->
                    Surface(
                        color = JarvisSurfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(
                            1.dp,
                            if (skill.isActive) JarvisCyan.copy(alpha = 0.5f) else JarvisOutline
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = skill.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = skill.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = if (skill.isActive) JarvisSuccess.copy(alpha = 0.16f) else JarvisCyan.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = skill.statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (skill.isActive) JarvisSuccess else JarvisCyan,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                Surface(
                    color = JarvisSurfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, JarvisOutline)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "SECURE AI BACKEND & APK BUILD GUIDE",
                            style = MaterialTheme.typography.labelSmall,
                            color = JarvisCyan
                        )
                        Text(
                            text = "• Stage 4 AI API Security: Never embed LLM API keys in the APK. Connect SecureAiBackendApi to your own authenticated HTTPS proxy.\n• Build APK: ./gradlew assembleDebug\n• Install via ADB: adb install -r app/build/outputs/apk/debug/app-debug.apk",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun HudSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        color = JarvisSurface,
        border = BorderStroke(1.dp, JarvisOutlineGlow.copy(alpha = 0.6f)),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = JarvisCyan,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = JarvisCyan
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = JarvisObsidian,
                checkedTrackColor = JarvisCyan
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    explanation: String,
    granted: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        color = JarvisSurfaceVariant,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, JarvisOutline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) JarvisSuccess else JarvisCyan,
                    modifier = Modifier.size(20.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = explanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (granted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Granted",
                        tint = JarvisSuccess,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Granted",
                        style = MaterialTheme.typography.labelSmall,
                        color = JarvisSuccess
                    )
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Button(
                        onClick = onRequest,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JarvisCyan,
                            contentColor = JarvisObsidian
                        )
                    ) {
                        Text("Grant")
                    }
                    OutlinedButton(onClick = onOpenSettings) {
                        Text("App Info")
                    }
                }
            }
        }
    }
}
