package com.example.bqethhourglass

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class UiState(
    val address: String = "",
    val status: HourglassStatus = HourglassStatus.NoAddress,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val hasSavedAddress: Boolean = false,
)

class HourglassViewModel(
    private val repository: HourglassRepository,
    private val preferencesManager: PreferencesManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        loadSavedAddress()
    }

    private fun loadSavedAddress() {
        viewModelScope.launch {
            val savedAddress = preferencesManager.savedAddress.first()
            if (!savedAddress.isNullOrBlank()) {
                _uiState.value = _uiState.value.copy(
                    address = savedAddress,
                    hasSavedAddress = true
                )
                // Automatically fetch status for saved address
                fetchStatusForAddress(savedAddress)
            }
        }
    }

    fun setAddress(address: String) {
        _uiState.value = _uiState.value.copy(address = address)
    }

    fun fetch() {
        val addr = _uiState.value.address
        if (addr.isNotBlank()) {
            fetchStatusForAddress(addr)
        }
    }
    
    private fun fetchStatusForAddress(address: String) {
        println("DEBUG: fetchStatusForAddress called with: $address")
        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
        viewModelScope.launch {
            try {
//                println("DEBUG: Calling repository.fetchStatusFor")
                val status = repository.fetchStatusFor(address)
//                println("DEBUG: Repository returned status: $status")
                _uiState.value = _uiState.value.copy(status = status, isLoading = false)
            } catch (t: Throwable) {
                println("DEBUG: Error fetching status: ${t.message}")
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = t.message)
            }
        }
    }
    
    fun saveAddress(address: String) {
        println("DEBUG: saveAddress called with: $address")
        viewModelScope.launch {
            preferencesManager.saveAddress(address)
            _uiState.value = _uiState.value.copy(
                address = address,
                hasSavedAddress = true
            )
//            println("DEBUG: About to fetch status for address: $address")
            fetchStatusForAddress(address)
        }
    }
    
    fun clearAddress() {
        viewModelScope.launch {
            preferencesManager.clearAddress()
            _uiState.value = _uiState.value.copy(
                address = "",
                status = HourglassStatus.NoAddress,
                hasSavedAddress = false,
                errorMessage = null
            )
        }
    }
}

class HourglassViewModelFactory(
    private val repository: HourglassRepository,
    private val preferencesManager: PreferencesManager
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(HourglassViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return HourglassViewModel(repository, preferencesManager) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}




