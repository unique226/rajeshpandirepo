package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.ui.PermissionNeedReason
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisObsidian
import com.example.ui.theme.JarvisOutlineGlow
import com.example.ui.theme.JarvisSurface

@Composable
fun PermissionRationaleDialog(
    reason: PermissionNeedReason,
    onGrantClick: () -> Unit,
    onSecondaryActionClick: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onDismiss: () -> Unit
) {
    val icon = when (reason) {
        PermissionNeedReason.MICROPHONE -> Icons.Rounded.Mic
        PermissionNeedReason.CONTACTS -> Icons.Rounded.Contacts
        PermissionNeedReason.CALL_PHONE -> Icons.Rounded.Phone
        PermissionNeedReason.NOTIFICATIONS -> Icons.Rounded.NotificationsActive
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = JarvisSurface,
            border = BorderStroke(1.dp, JarvisOutlineGlow),
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = JarvisCyan
                    )
                    Text(
                        text = reason.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = reason.rationale,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("permission_dismiss_button")
                    ) {
                        Text("Not Now")
                    }

                    if (onSecondaryActionClick != null && secondaryActionLabel != null) {
                        OutlinedButton(
                            onClick = onSecondaryActionClick,
                            modifier = Modifier.testTag("permission_secondary_button")
                        ) {
                            Text(secondaryActionLabel)
                        }
                    }

                    Button(
                        onClick = onGrantClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JarvisCyan,
                            contentColor = JarvisObsidian
                        ),
                        modifier = Modifier.testTag("permission_allow_button")
                    ) {
                        Text("Continue")
                    }
                }
            }
        }
    }
}
