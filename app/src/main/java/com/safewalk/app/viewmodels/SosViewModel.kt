package com.safewalk.app.viewmodels

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safewalk.app.models.SosLocation
import com.safewalk.app.repositories.EmergencyRepository
import com.safewalk.app.services.TrackingStore
import com.safewalk.app.utils.Event
import com.safewalk.app.utils.SosLocationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

sealed class SosLocationState {
    object Searching : SosLocationState()
    object NoPermission : SosLocationState()
    object Unavailable : SosLocationState()
    data class Found(val location: SosLocation) : SosLocationState()
}

sealed class SosCommand {
    data class SendMessage(val location: SosLocation?) : SosCommand()
    object Dial : SosCommand()
}

enum class SosAction { MESSAGE, CALL }

enum class SosLogState { NONE, SAVING, SAVED, FAILED }

class SosViewModel : ViewModel() {

    private val repository = EmergencyRepository()

    private var fetchJob: Job? = null
    private var logJob: Job? = null
    private var eventId: String? = null

    private val _location = MutableLiveData<SosLocationState>(SosLocationState.Searching)
    val location: LiveData<SosLocationState> = _location

    private val _isPreparing = MutableLiveData(false)
    val isPreparing: LiveData<Boolean> = _isPreparing

    private val _commands = MutableLiveData<Event<SosCommand>>()
    val commands: LiveData<Event<SosCommand>> = _commands

    private val _logState = MutableLiveData(SosLogState.NONE)
    val logState: LiveData<SosLogState> = _logState

    /** Safe to call many times. Looks for the latest location in the background. */
    fun refreshLocation(appContext: Context) {
        if (fetchJob?.isActive == true) return
        if (!SosLocationProvider.hasPermission(appContext)) {
            _location.value = SosLocationState.NoPermission
            return
        }
        if (_location.value !is SosLocationState.Found) _location.value = SosLocationState.Searching
        fetchJob = viewModelScope.launch {
            val found = SosLocationProvider.getLatest(appContext)
            if (found != null) {
                _location.value = SosLocationState.Found(found)
            } else if (_location.value !is SosLocationState.Found) {
                _location.value = SosLocationState.Unavailable
            }
        }
    }

    /** Waits at most 4 seconds for a location, then asks the screen to open the messaging app. */
    fun requestMessage() {
        if (_isPreparing.value == true) return
        _isPreparing.value = true
        viewModelScope.launch {
            try {
                fetchJob?.let { job -> withTimeoutOrNull(MAX_WAIT_MS) { job.join() } }
                val found = (_location.value as? SosLocationState.Found)?.location
                _commands.value = Event(SosCommand.SendMessage(found))
            } finally {
                _isPreparing.value = false
            }
        }
    }

    /** The call is never delayed. */
    fun requestCall() {
        _commands.value = Event(SosCommand.Dial)
    }

    /** The SOS screen was opened from a movement alert: reuse that event instead of creating a second one. */
    fun attachEvent(id: String) {
        if (eventId == null) eventId = id
    }

    /**
     * Called by the screen only after the messaging or phone app was really opened.
     * Saving is best effort: it never blocks or cancels the call or the message.
     */
    fun logAction(action: SosAction) {
        val found = (_location.value as? SosLocationState.Found)?.location
        val journeyId = TrackingStore.snapshot.value?.journeyId
        val previous = logJob
        _logState.value = SosLogState.SAVING
        logJob = viewModelScope.launch {
            previous?.join()
            try {
                val existing = eventId
                if (existing == null) {
                    eventId = repository.createEvent(
                        journeyId = journeyId,
                        location = found,
                        messageOpened = action == SosAction.MESSAGE,
                        callOpened = action == SosAction.CALL
                    )
                } else if (action == SosAction.MESSAGE) {
                    repository.markMessageOpened(existing)
                } else {
                    repository.markCallOpened(existing)
                }
                _logState.value = SosLogState.SAVED
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _logState.value = SosLogState.FAILED
            }
        }
    }

    private companion object {
        const val MAX_WAIT_MS = 4_000L
    }
}