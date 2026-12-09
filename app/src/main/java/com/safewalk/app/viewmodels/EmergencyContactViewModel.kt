package com.safewalk.app.viewmodels

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safewalk.app.models.EmergencyContact
import com.safewalk.app.repositories.EmergencyContactRepository
import com.safewalk.app.utils.DataEvent
import com.safewalk.app.utils.Event
import com.safewalk.app.utils.FirestoreErrorMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed class ContactState {
    object Loading : ContactState()
    object Empty : ContactState()
    data class Loaded(val contact: EmergencyContact) : ContactState()
    object Failed : ContactState()
}

class EmergencyContactViewModel : ViewModel() {

    private val repository = EmergencyContactRepository()
    private var loadJob: Job? = null

    private val _state = MutableLiveData<ContactState>(ContactState.Loading)
    val state: LiveData<ContactState> = _state

    private val _isSaving = MutableLiveData(false)
    val isSaving: LiveData<Boolean> = _isSaving

    private val _events = MutableLiveData<Event<DataEvent>>()
    val events: LiveData<Event<DataEvent>> = _events

    /** Fragments call this in onResume / onViewCreated. Safe to call many times. */
    fun load() {
        if (loadJob?.isActive == true || _isSaving.value == true) return
        if (_state.value !is ContactState.Loaded) _state.value = ContactState.Loading
        loadJob = viewModelScope.launch {
            try {
                val contact = repository.getContact()
                _state.value = if (contact != null) ContactState.Loaded(contact) else ContactState.Empty
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep showing the last known contact if we already had one
                if (_state.value !is ContactState.Loaded) _state.value = ContactState.Failed
            }
        }
    }

    fun save(name: String, phone: String) {
        if (_isSaving.value == true) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                val saved = repository.saveContact(name, phone)
                _state.value = ContactState.Loaded(saved)
                _events.value = Event(DataEvent.Saved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.value = Event(DataEvent.Error(FirestoreErrorMapper.map(e)))
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun delete() {
        if (_isSaving.value == true) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                repository.deleteContact()
                _state.value = ContactState.Empty
                _events.value = Event(DataEvent.Deleted)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.value = Event(DataEvent.Error(FirestoreErrorMapper.map(e)))
            } finally {
                _isSaving.value = false
            }
        }
    }
}