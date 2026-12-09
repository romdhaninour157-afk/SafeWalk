package com.safewalk.app.services

import android.content.Context
import android.os.CountDownTimer
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.safewalk.app.models.SosLocation
import com.safewalk.app.notifications.NotificationHelper
import com.safewalk.app.repositories.EmergencyRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

enum class AlertSaveStatus { NOT_APPLICABLE, SAVING, SAVED, FAILED }

enum class DetectionStatus { OFF, ACTIVE, NO_SENSOR }

sealed class MovementAlertState {
    object Idle : MovementAlertState()
    data class Countdown(val secondsLeft: Int, val isTest: Boolean) : MovementAlertState()
    data class Expired(
        val isTest: Boolean,
        val eventId: String?,
        val save: AlertSaveStatus
    ) : MovementAlertState()
}

/**
 * Holds the movement alert (10 s countdown, then "not cancelled").
 * Lives in memory only. All calls must happen on the main thread.
 * When the countdown ends without an answer: an emergency record is saved (trigger MOVEMENT),
 * the phone vibrates and a notification stays. SafeWalk never sends a message by itself.
 */
object MovementAlertCenter {

    const val COUNTDOWN_SECONDS = 10

    private val _state = MutableLiveData<MovementAlertState>(MovementAlertState.Idle)
    val state: LiveData<MovementAlertState> = _state

    private val _detectionStatus = MutableLiveData(DetectionStatus.OFF)
    val detectionStatus: LiveData<DetectionStatus> = _detectionStatus

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timer: CountDownTimer? = null

    fun setDetectionStatus(status: DetectionStatus) {
        if (_detectionStatus.value != status) _detectionStatus.value = status
    }

    /** A real detection (called by TrackingService). Ignored while another alert is running. */
    fun start(context: Context) = begin(context.applicationContext, isTest = false)

    /** Test from Settings: same screen, but nothing is saved. */
    fun startTest(context: Context) = begin(context.applicationContext, isTest = true)

    private fun begin(app: Context, isTest: Boolean) {
        if (_state.value !is MovementAlertState.Idle) return
        _state.value = MovementAlertState.Countdown(COUNTDOWN_SECONDS, isTest)
        vibrate(app, repeat = true)
        NotificationHelper.showAlertCountdown(app, COUNTDOWN_SECONDS, isTest, firstTime = true)

        timer = object : CountDownTimer(COUNTDOWN_SECONDS * 1000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val seconds = ((millisUntilFinished + 999L) / 1000L).toInt().coerceIn(1, COUNTDOWN_SECONDS)
                _state.value = MovementAlertState.Countdown(seconds, isTest)
                NotificationHelper.showAlertCountdown(app, seconds, isTest, firstTime = false)
            }

            override fun onFinish() {
                expire(app, isTest)
            }
        }.start()
    }

    private fun expire(app: Context, isTest: Boolean) {
        timer = null
        // Capture what we need now: the tracking service may stop later
        val snap = TrackingStore.snapshot.value
        val journeyId = snap?.journeyId
        val location = snap?.let { s ->
            val lat = s.lastLat
            val lng = s.lastLng
            if (lat != null && lng != null) {
                SosLocation(lat, lng, s.accuracyMeters, System.currentTimeMillis())
            } else {
                null
            }
        }

        _state.value = MovementAlertState.Expired(
            isTest = isTest,
            eventId = null,
            save = if (isTest) AlertSaveStatus.NOT_APPLICABLE else AlertSaveStatus.SAVING
        )
        vibrate(app, repeat = false)
        NotificationHelper.showAlertExpired(app, isTest)
        if (isTest) return

        // Best effort: never blocks the alert
        scope.launch {
            try {
                val id = EmergencyRepository().createEvent(
                    journeyId = journeyId,
                    location = location,
                    messageOpened = false,
                    callOpened = false,
                    trigger = "MOVEMENT"
                )
                updateExpired { it.copy(eventId = id, save = AlertSaveStatus.SAVED) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateExpired { it.copy(save = AlertSaveStatus.FAILED) }
            }
        }
    }

    private fun updateExpired(transform: (MovementAlertState.Expired) -> MovementAlertState.Expired) {
        val current = _state.value
        if (current is MovementAlertState.Expired) _state.value = transform(current)
    }

    /** "I'm OK" or dismiss. Stops the countdown, the vibration and the notification. */
    fun dismiss(context: Context) {
        val app = context.applicationContext
        timer?.cancel()
        timer = null
        stopVibration(app)
        NotificationHelper.cancelAlert(app)
        _state.value = MovementAlertState.Idle
    }

    @Suppress("DEPRECATION")
    private fun vibrate(context: Context, repeat: Boolean) {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (!vibrator.hasVibrator()) return
        val pattern = if (repeat) longArrayOf(0, 600, 400) else longArrayOf(0, 1500)
        vibrator.vibrate(VibrationEffect.createWaveform(pattern, if (repeat) 0 else -1))
    }

    @Suppress("DEPRECATION")
    private fun stopVibration(context: Context) {
        (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)?.cancel()
    }
}