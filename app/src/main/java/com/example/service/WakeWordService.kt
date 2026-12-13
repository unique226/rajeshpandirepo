package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.JarvisApplication
import com.example.MainActivity
import com.example.R
import com.example.domain.parser.CommandParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale

class WakeWordService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var speechRecognizer: SpeechRecognizer? = null
    private var currentAssistantName: String = "Jarvis"
    private var isPausedForForegroundSession = false
    private var isServiceRunning = false
    private var isRestartScheduled = false

    private val restartRunnable = Runnable {
        isRestartScheduled = false
        if (isServiceRunning && !isPausedForForegroundSession) {
            beginWakeCycle()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        val app = application as JarvisApplication
        serviceScope.launch {
            app.preferencesRepository.settings.collectLatest { settings ->
                val changed = currentAssistantName != settings.assistantName
                currentAssistantName = settings.assistantName
                if (isServiceRunning && changed) {
                    updateNotification(
                        getString(
                            R.string.wake_notification_text,
                            "Hey $currentAssistantName"
                        )
                    )
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_WAKE_SERVICE -> {
                val app = application as JarvisApplication
                serviceScope.launch {
                    app.preferencesRepository.setWakeWordServiceEnabled(false)
                }
                stopSelfGracefully()
                return START_NOT_STICKY
            }

            ACTION_YIELD_MIC -> {
                isPausedForForegroundSession = true
                cancelPendingRestart()
                destroyRecognizer()
                WakeWordBus.updateTelemetry(
                    WakeServiceTelemetry(
                        state = WakeServiceState.YIELDED_TO_FOREGROUND_MIC,
                        statusDetail = "Paused standby while active voice session uses microphone."
                    )
                )
                return START_STICKY
            }

            ACTION_RESUME_MIC -> {
                if (isServiceRunning) {
                    isPausedForForegroundSession = false
                    scheduleRestart(delayMs = 500L)
                }
                return START_STICKY
            }

            else -> {
                if (!hasMicPermission()) {
                    WakeWordBus.updateTelemetry(
                        WakeServiceTelemetry(
                            state = WakeServiceState.ERROR_UNAVAILABLE,
                            statusDetail = "Microphone permission is required for wake-word standby."
                        )
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }

                if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                    WakeWordBus.updateTelemetry(
                        WakeServiceTelemetry(
                            state = WakeServiceState.ERROR_UNAVAILABLE,
                            statusDetail = "Android SpeechRecognizer service is unavailable on this device."
                        )
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }

                startForegroundWithType(
                    buildNotification(
                        getString(
                            R.string.wake_notification_text,
                            "Hey $currentAssistantName"
                        )
                    )
                )
                isServiceRunning = true
                isPausedForForegroundSession = false
                beginWakeCycle()
                return START_STICKY
            }
        }
    }

    private fun startForegroundWithType(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun beginWakeCycle() {
        if (!isServiceRunning || isPausedForForegroundSession) return
        if (!hasMicPermission()) {
            stopSelfGracefully()
            return
        }

        // Respect ongoing phone calls or VoIP sessions
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val audioMode = audioManager?.mode ?: AudioManager.MODE_NORMAL
        if (audioMode == AudioManager.MODE_IN_CALL || audioMode == AudioManager.MODE_IN_COMMUNICATION) {
            WakeWordBus.updateTelemetry(
                WakeServiceTelemetry(
                    state = WakeServiceState.COOLDOWN_OR_CALL_WAIT,
                    statusDetail = "Standby paused during active phone call."
                )
            )
            scheduleRestart(delayMs = 4000L)
            return
        }

        destroyRecognizer()

        val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                WakeWordBus.updateTelemetry(
                    WakeServiceTelemetry(
                        state = WakeServiceState.STANDBY_LISTENING,
                        statusDetail = "Listening for \"Hey $currentAssistantName\" (no audio saved)"
                    )
                )
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                if (!isServiceRunning || isPausedForForegroundSession) return
                when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        WakeWordBus.updateTelemetry(
                            WakeServiceTelemetry(
                                state = WakeServiceState.ERROR_UNAVAILABLE,
                                statusDetail = "Microphone permission revoked; wake standby stopped."
                            )
                        )
                        stopSelfGracefully()
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                    SpeechRecognizer.ERROR_AUDIO -> {
                        WakeWordBus.updateTelemetry(
                            WakeServiceTelemetry(
                                state = WakeServiceState.COOLDOWN_OR_CALL_WAIT,
                                statusDetail = "Microphone busy; cooling down before retry."
                            )
                        )
                        scheduleRestart(delayMs = 2500L)
                    }
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                        WakeWordBus.updateTelemetry(
                            WakeServiceTelemetry(
                                state = WakeServiceState.COOLDOWN_OR_CALL_WAIT,
                                statusDetail = "Speech engine network wait; retrying shortly."
                            )
                        )
                        scheduleRestart(delayMs = 3500L)
                    }
                    else -> {
                        // Normal silence/no-match cycles: restart with respectful battery-friendly pause
                        scheduleRestart(delayMs = 800L)
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                if (!isServiceRunning || isPausedForForegroundSession) return
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()

                if (text.isNotBlank() && CommandParser.containsWakePhrase(text, currentAssistantName)) {
                    handleWakePhraseDetected(text)
                } else {
                    if (text.isNotBlank()) {
                        WakeWordBus.updateTelemetry(
                            WakeServiceTelemetry(
                                state = WakeServiceState.STANDBY_LISTENING,
                                statusDetail = "Listening for \"Hey $currentAssistantName\"",
                                lastHeardSnippet = text
                            )
                        )
                    }
                    scheduleRestart(delayMs = 650L)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            WakeWordBus.updateTelemetry(
                WakeServiceTelemetry(
                    state = WakeServiceState.COOLDOWN_OR_CALL_WAIT,
                    statusDetail = "Speech engine restart deferred: ${e.localizedMessage ?: "busy"}"
                )
            )
            scheduleRestart(delayMs = 2500L)
        }
    }

    private fun handleWakePhraseDetected(transcript: String) {
        WakeWordBus.updateTelemetry(
            WakeServiceTelemetry(
                state = WakeServiceState.YIELDED_TO_FOREGROUND_MIC,
                statusDetail = "Wake phrase detected: \"$transcript\"",
                lastHeardSnippet = transcript
            )
        )
        WakeWordBus.emitTriggered(transcript)

        // Update notification with interactive tap target in case OS blocks background activity launch
        updateNotification("Heard \"$transcript\" — Tap to open JARVIS")

        val openIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_WAKE_TRIGGERED_UI
            putExtra(EXTRA_WAKE_TRANSCRIPT, transcript)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        try {
            startActivity(openIntent)
        } catch (_: Exception) {
            // Android 10+ background activity start restriction: notification tap will deliver intent
        }

        // Pause briefly so foreground UI can handle confirmation/follow-up speech
        isPausedForForegroundSession = true
        destroyRecognizer()
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!isServiceRunning || isPausedForForegroundSession || isRestartScheduled) return
        isRestartScheduled = true
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private fun cancelPendingRestart() {
        isRestartScheduled = false
        mainHandler.removeCallbacks(restartRunnable)
    }

    private fun destroyRecognizer() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    private fun stopSelfGracefully() {
        isServiceRunning = false
        cancelPendingRestart()
        destroyRecognizer()
        WakeWordBus.updateTelemetry(
            WakeServiceTelemetry(
                state = WakeServiceState.STOPPED,
                statusDetail = "Background wake-word standby is off."
            )
        )
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isServiceRunning = false
        cancelPendingRestart()
        destroyRecognizer()
        WakeWordBus.updateTelemetry(
            WakeServiceTelemetry(
                state = WakeServiceState.STOPPED,
                statusDetail = "Background wake-word standby is off."
            )
        )
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.wake_service_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.wake_service_channel_desc)
                setShowBadge(false)
            }
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(this, WakeWordService::class.java).apply {
            action = ACTION_STOP_WAKE_SERVICE
        }
        val pausePendingIntent = PendingIntent.getService(
            this,
            101,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.wake_notification_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPendingIntent)
            .addAction(
                android.R.drawable.ic_media_pause,
                getString(R.string.wake_notification_pause),
                pausePendingIntent
            )
            .build()
    }

    private fun updateNotification(contentText: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(NOTIFICATION_ID, buildNotification(contentText))
    }

    companion object {
        const val CHANNEL_ID = "jarvis_wake_word_channel"
        const val NOTIFICATION_ID = 4096

        const val ACTION_START_WAKE_SERVICE = "com.example.action.START_WAKE_SERVICE"
        const val ACTION_STOP_WAKE_SERVICE = "com.example.action.STOP_WAKE_SERVICE"
        const val ACTION_YIELD_MIC = "com.example.action.YIELD_MIC"
        const val ACTION_RESUME_MIC = "com.example.action.RESUME_MIC"
        const val ACTION_WAKE_TRIGGERED_UI = "com.example.action.WAKE_TRIGGERED_UI"
        const val EXTRA_WAKE_TRANSCRIPT = "extra_wake_transcript"

        fun start(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).apply {
                action = ACTION_START_WAKE_SERVICE
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).apply {
                action = ACTION_STOP_WAKE_SERVICE
            }
            context.startService(intent)
        }

        fun yieldMicrophone(context: Context) {
            if (WakeWordBus.telemetry.value.state == WakeServiceState.STOPPED) return
            val intent = Intent(context, WakeWordService::class.java).apply {
                action = ACTION_YIELD_MIC
            }
            context.startService(intent)
        }

        fun resumeMicrophone(context: Context) {
            if (WakeWordBus.telemetry.value.state == WakeServiceState.STOPPED) return
            val intent = Intent(context, WakeWordService::class.java).apply {
                action = ACTION_RESUME_MIC
            }
            context.startService(intent)
        }
    }
}
