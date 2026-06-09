package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class HandsFreeViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getDatabase(application, viewModelScope)
    private val repository = HandsFreeRepository(db.handsFreeDao())
    private val prefs = HandsFreePreferences(application)

    // Config states
    private val _gestureSensitivity = MutableStateFlow(prefs.gestureSensitivity)
    val gestureSensitivity = _gestureSensitivity.asStateFlow()

    private val _voiceSensitivity = MutableStateFlow(prefs.voiceSensitivity)
    val voiceSensitivity = _voiceSensitivity.asStateFlow()

    private val _isHandsFreeActive = MutableStateFlow(prefs.isHandsFreeActive)
    val isHandsFreeActive = _isHandsFreeActive.asStateFlow()

    val voiceTriggers = repository.allVoiceTriggers.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val activityLogs = repository.recentLogs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Voice feeds
    private val _voiceState = MutableStateFlow<VoiceEngineState>(VoiceEngineState.Idle)
    val voiceState = _voiceState.asStateFlow()

    private val _lastTranscription = MutableStateFlow("")
    val lastTranscription = _lastTranscription.asStateFlow()

    private val _micDbLevel = MutableStateFlow(0f)
    val micDbLevel = _micDbLevel.asStateFlow()

    // Gesture feeds
    private val _motionAmplitude = MutableStateFlow(0f)
    val motionAmplitude = _motionAmplitude.asStateFlow()

    // Simulated Torch State
    private val _isFlashlightOn = MutableStateFlow(false)
    val isFlashlightOn = _isFlashlightOn.asStateFlow()

    // Multi-page slider simulation
    private val _activeSimulatedPage = MutableStateFlow(0)
    val activeSimulatedPage = _activeSimulatedPage.asStateFlow()

    // Nav-event flow
    private val _uiEvents = MutableSharedFlow<HandsFreeAction>(extraBufferCapacity = 64)
    val uiEvents = _uiEvents.asSharedFlow()

    fun updateGestureSensitivity(value: Float) {
        _gestureSensitivity.value = value
        prefs.gestureSensitivity = value
        viewModelScope.launch {
            repository.insertLog(HandsFreeLog(type = "SYSTEM", message = "Gesture sensitivity updated to ${value.toInt()}%"))
        }
    }

    fun updateVoiceSensitivity(value: Float) {
        _voiceSensitivity.value = value
        prefs.voiceSensitivity = value
    }

    fun toggleHandsFreeMode() {
        val nextVal = !_isHandsFreeActive.value
        _isHandsFreeActive.value = nextVal
        prefs.isHandsFreeActive = nextVal
        viewModelScope.launch {
            repository.insertLog(
                HandsFreeLog(
                    type = "SYSTEM",
                    message = "Hands-free controls toggled " + if (nextVal) "ENABLED" else "DISABLED"
                )
            )
        }
    }

    fun updateMotion(amp: Float) {
        _motionAmplitude.value = amp
    }

    fun setMicDb(dbVal: Float) {
        // Map RMS dB (typically -2f to 10f) to a normalized fraction
        val norm = ((dbVal + 2f) / 12f).coerceIn(0f, 1f)
        _micDbLevel.value = norm
    }

    fun setSpeechState(state: VoiceEngineState) {
        _voiceState.value = state
    }

    fun processSpeechText(rawText: String) {
        val cleanText = rawText.trim().lowercase()
        if (cleanText.isEmpty()) return
        _lastTranscription.value = rawText

        viewModelScope.launch {
            val triggers = voiceTriggers.value
            // Look for any mapped phrase overlap
            val matchedTrigger = triggers.find { trigger ->
                val phrase = trigger.phrase.lowercase()
                cleanText.contains(phrase) || phrase.contains(cleanText)
            }

            if (matchedTrigger != null) {
                repository.insertLog(
                    HandsFreeLog(
                        type = "VOICE",
                        message = "Heard \"$rawText\" ➔ Tripped \"${matchedTrigger.phrase}\" (Action: ${matchedTrigger.mappedAction})"
                    )
                )
                executeHandsFreeAction(matchedTrigger.mappedAction)
            } else {
                repository.insertLog(HandsFreeLog(type = "VOICE", message = "Heard \"$rawText\" ➔ No matching command found."))
            }
        }
    }

    fun registerSwipeLeft() {
        if (!_isHandsFreeActive.value) return
        viewModelScope.launch {
            repository.insertLog(HandsFreeLog(type = "GESTURE", message = "Swipe Left gesture registered"))
            executeHandsFreeAction("SCROLL_DOWN")
        }
    }

    fun registerSwipeRight() {
        if (!_isHandsFreeActive.value) return
        viewModelScope.launch {
            repository.insertLog(HandsFreeLog(type = "GESTURE", message = "Swipe Right gesture registered"))
            executeHandsFreeAction("SCROLL_UP")
        }
    }

    fun executeHandsFreeAction(actionCode: String) {
        viewModelScope.launch {
            val action = when (actionCode.uppercase()) {
                "SCROLL_DOWN" -> {
                    _activeSimulatedPage.value = (_activeSimulatedPage.value + 1).coerceAtMost(3)
                    HandsFreeAction.ScrollDown
                }
                "SCROLL_UP" -> {
                    _activeSimulatedPage.value = (_activeSimulatedPage.value - 1).coerceAtLeast(0)
                    HandsFreeAction.ScrollUp
                }
                "NAV_NEXT" -> {
                    _activeSimulatedPage.value = (_activeSimulatedPage.value + 1).coerceAtMost(3)
                    HandsFreeAction.PagerNext
                }
                "BACK" -> HandsFreeAction.Back
                "TOGGLE_FLASHLIGHT" -> {
                    _isFlashlightOn.value = !_isFlashlightOn.value
                    val state = if (_isFlashlightOn.value) "ON" else "OFF"
                    HandsFreeAction.MessageToast("Simulated Flashlight set $state")
                }
                "OPEN_DETAILS" -> HandsFreeAction.OpenDetails
                "GO_HOME" -> {
                    _activeSimulatedPage.value = 0
                    HandsFreeAction.GoHome
                }
                else -> HandsFreeAction.MessageToast("Trigger action: $actionCode")
            }
            _uiEvents.emit(action)
        }
    }

    fun addCustomVoiceTrigger(phrase: String, action: String) {
        if (phrase.isBlank()) return
        viewModelScope.launch {
            repository.insertVoiceTrigger(VoiceTrigger(phrase = phrase.trim(), mappedAction = action, isCustom = true))
            repository.insertLog(HandsFreeLog(type = "SYSTEM", message = "Custom Voice Trigger mapped: \"$phrase\" ➔ $action"))
        }
    }

    fun removeVoiceTrigger(id: Long) {
        viewModelScope.launch {
            repository.deleteVoiceTrigger(id)
            repository.insertLog(HandsFreeLog(type = "SYSTEM", message = "Removed voice trigger constraint."))
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearLogs()
            repository.insertLog(HandsFreeLog(type = "SYSTEM", message = "Timeline history deleted."))
        }
    }
}

sealed class VoiceEngineState {
    object Idle : VoiceEngineState()
    object Listening : VoiceEngineState()
    data class Error(val msg: String) : VoiceEngineState()
}

sealed class HandsFreeAction {
    object ScrollDown : HandsFreeAction()
    object ScrollUp : HandsFreeAction()
    object PagerNext : HandsFreeAction()
    object Back : HandsFreeAction()
    object OpenDetails : HandsFreeAction()
    object GoHome : HandsFreeAction()
    data class MessageToast(val text: String) : HandsFreeAction()
}
