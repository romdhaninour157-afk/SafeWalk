package com.safewalk.app.viewmodels

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safewalk.app.models.Journey
import com.safewalk.app.repositories.JourneyRepository
import com.safewalk.app.services.TrackingStore
import com.safewalk.app.utils.Event
import com.safewalk.app.utils.FirestoreErrorMapper
import com.safewalk.app.utils.WalkEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed class ActiveJourneyState {
    object Loading : ActiveJourneyState()
    object None : ActiveJourneyState()
    data class Active(val journey: Journey) : ActiveJourneyState()
    object Failed : ActiveJourneyState()
}

/** Used by Home (to show/resume the active journey) and by Active Walk (to display and end it). */
class ActiveJourneyViewModel : ViewModel() {

    private val repository = JourneyRepository()
    private var loadJob: Job? = null

    private val _state = MutableLiveData<ActiveJourneyState>(ActiveJourneyState.Loading)
    val state: LiveData<ActiveJourneyState> = _state

    private val _isEnding = MutableLiveData(false)
    val isEnding: LiveData<Boolean> = _isEnding

    private val _events = MutableLiveData<Event<WalkEvent>>()
    val events: LiveData<Event<WalkEvent>> = _events

    /** Safe to call many times (onResume). */
    fun load() {
        if (loadJob?.isActive == true || _isEnding.value == true) return
        if (_state.value !is ActiveJourneyState.Active) _state.value = ActiveJourneyState.Loading
        loadJob = viewModelScope.launch {
            try {
                val journey = repository.getActiveJourney()
                _state.value = if (journey != null) {
                    ActiveJourneyState.Active(journey)
                } else {
                    ActiveJourneyState.None
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep showing the last known active journey if we already had one
                if (_state.value !is ActiveJourneyState.Active) _state.value = ActiveJourneyState.Failed
            }
        }
    }

    fun end() {
        val active = (_state.value as? ActiveJourneyState.Active)?.journey ?: return
        if (_isEnding.value == true) return
        _isEnding.value = true
        viewModelScope.launch {
            try {
                // Live distance from the tracking service, or the last saved value if the service is not running
                val distance = TrackingStore.distanceFor(active.id) ?: active.distanceMeters
                repository.endJourney(active.id, active.startTimeMillis, distance)
                _events.value = Event(WalkEvent.Ended)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.value = Event(WalkEvent.Error(FirestoreErrorMapper.map(e)))
            } finally {
                _isEnding.value = false
            }
        }
    }
}