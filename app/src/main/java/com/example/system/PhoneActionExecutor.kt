package com.example.system

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat

sealed interface ActionExecutionResult {
    data class Success(val message: String) : ActionExecutionResult
    data class MissingPermission(val permission: String, val message: String) : ActionExecutionResult
    data class Failure(val message: String) : ActionExecutionResult
}

class PhoneActionExecutor(private val context: Context) {

    fun hasCallPhonePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun placeCall(phoneNumber: String, preferDirectCall: Boolean): ActionExecutionResult {
        val sanitizedUri = Uri.parse("tel:${Uri.encode(phoneNumber.trim())}")

        if (preferDirectCall) {
            if (!hasCallPhonePermission()) {
                return ActionExecutionResult.MissingPermission(
                    permission = Manifest.permission.CALL_PHONE,
                    message = "Direct calling requires the Call Phone permission. Opening the dialer or grant permission in Settings."
                )
            }
            return try {
                val callIntent = Intent(Intent.ACTION_CALL, sanitizedUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(callIntent)
                ActionExecutionResult.Success("Calling $phoneNumber")
            } catch (e: SecurityException) {
                ActionExecutionResult.MissingPermission(
                    permission = Manifest.permission.CALL_PHONE,
                    message = "Call Phone permission was denied by the system."
                )
            } catch (e: ActivityNotFoundException) {
                ActionExecutionResult.Failure("No phone calling app is available on this device.")
            }
        }

        return try {
            val dialIntent = Intent(Intent.ACTION_DIAL, sanitizedUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dialIntent)
            ActionExecutionResult.Success("Opened dialer for $phoneNumber")
        } catch (e: ActivityNotFoundException) {
            ActionExecutionResult.Failure("No phone dialer app is available on this device.")
        }
    }

    fun launchSmsComposer(phoneNumber: String, messageBody: String): ActionExecutionResult {
        return try {
            val smsUri = Uri.parse("smsto:${Uri.encode(phoneNumber.trim())}")
            val intent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
                putExtra("sms_body", messageBody)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionExecutionResult.Success("Opened SMS app for $phoneNumber")
        } catch (e: ActivityNotFoundException) {
            ActionExecutionResult.Failure("No SMS messaging app is installed on this device.")
        }
    }
}
