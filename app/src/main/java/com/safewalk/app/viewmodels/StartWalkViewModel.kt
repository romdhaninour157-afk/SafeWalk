package com.safewalk.app.viewmodels

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safewalk.app.repositories.JourneyRepository
import com.safewalk.app.utils.Event
import com.safewalk.app.utils.FirestoreErrorMapper
import com.safewalk.app.utils.WalkEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class StartWalkViewModel : ViewModel() {

    private val repository = JourneyRepository()

    private val _isStarting = MutableLiveData(false)
    val isStarting: LiveData<Boolean> = _isStarting

    private val _events = MutableLiveData<Event<WalkEvent>>()
    val events: LiveData<Event<WalkEvent>> = _events

    /** Creates the journey, unless one is already active (then that one is simply resumed). */
    fun start(destination: String, durationMin: Int) {
        if (_isStarting.value == true) return
        _isStarting.value = true
        viewModelScope.launch {
            try {
                if (repository.getActiveJourney() == null) {
                    repository.startJourney(destination, durationMin)
                }
                _events.value = Event(WalkEvent.Started)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.value = Event(WalkEvent.Error(FirestoreErrorMapper.map(e)))
            } finally {
                _isStarting.value = false
            }
        }
    }
}