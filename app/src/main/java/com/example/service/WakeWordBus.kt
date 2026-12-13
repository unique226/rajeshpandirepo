package com.example.service

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class WakeServiceState {
    STOPPED,
    STANDBY_LISTENING,
    YIELDED_TO_FOREGROUND_MIC,
    COOLDOWN_OR_CALL_WAIT,
    ERROR_UNAVAILABLE
}

data class WakeServiceTelemetry(
    val state: WakeServiceState = WakeServiceState.STOPPED,
    val statusDetail: String = "Background wake-word standby is off.",
    val lastHeardSnippet: String = ""
)

sealed interface WakeWordEvent {
    data class Triggered(val fullTranscript: String) : WakeWordEvent
}

object WakeWordBus {
    private val _telemetry = MutableStateFlow(WakeServiceTelemetry())
    val telemetry: StateFlow<WakeServiceTelemetry> = _telemetry.asStateFlow()

    private val _events = MutableSharedFlow<WakeWordEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<WakeWordEvent> = _events.asSharedFlow()

    fun updateTelemetry(telemetry: WakeServiceTelemetry) {
        _telemetry.value = telemetry
    }

    fun emitTriggered(transcript: String) {
        _events.tryEmit(WakeWordEvent.Triggered(transcript))
    }
}
