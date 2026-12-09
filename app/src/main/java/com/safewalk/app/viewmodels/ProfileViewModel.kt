package com.safewalk.app.viewmodels

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safewalk.app.models.UserProfile
import com.safewalk.app.repositories.UserRepository
import com.safewalk.app.utils.DataEvent
import com.safewalk.app.utils.Event
import com.safewalk.app.utils.FirestoreErrorMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ProfileViewModel : ViewModel() {

    private val repository = UserRepository()
    private var loadJob: Job? = null

    private val _profile = MutableLiveData<UserProfile>()
    val profile: LiveData<UserProfile> = _profile

    private val _isLoading = MutableLiveData(true)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _isSaving = MutableLiveData(false)
    val isSaving: LiveData<Boolean> = _isSaving

    private val _events = MutableLiveData<Event<DataEvent>>()
    val events: LiveData<Event<DataEvent>> = _events

    init {
        load()
    }

    fun load() {
        if (loadJob?.isActive == true) return
        _isLoading.value = true
        loadJob = viewModelScope.launch {
            try {
                _profile.value = repository.getProfile()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.value = Event(DataEvent.Error(FirestoreErrorMapper.map(e)))
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun save(fullName: String, phone: String) {
        if (_isSaving.value == true || _isLoading.value == true) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                _profile.value = repository.updateProfile(fullName, phone)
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
}