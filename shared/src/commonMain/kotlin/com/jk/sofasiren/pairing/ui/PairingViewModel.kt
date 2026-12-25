package com.jk.sofasiren.pairing.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jk.sofasiren.pairing.domain.DeviceCredentials
import com.jk.sofasiren.pairing.domain.PairingRepository
import com.jk.sofasiren.pairing.domain.Peer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PairingUiState(
    val nameInput: String = "My Phone",
    val credentials: DeviceCredentials? = null,
    val pairingCode: String? = null,
    val codeExpiresInSeconds: Int? = null,
    val claimInput: String = "",
    val pairedWith: Peer? = null,
    val isBusy: Boolean = false,
    val message: String? = null,
)

sealed interface PairingAction {
    data class NameChanged(val value: String) : PairingAction
    data object Register : PairingAction
    data object CreateCode : PairingAction
    data class ClaimInputChanged(val value: String) : PairingAction
    data object Claim : PairingAction
    data object ClearPairing : PairingAction
}

class PairingViewModel(private val repository: PairingRepository) : ViewModel() {

    private val _state = MutableStateFlow(PairingUiState())
    val state: StateFlow<PairingUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val credentials = repository.savedCredentials()
            val peer = repository.savedPeer()
            _state.update { it.copy(credentials = credentials, pairedWith = peer) }
        }
    }

    fun onAction(action: PairingAction) {
        when (action) {
            is PairingAction.NameChanged ->
                _state.update { it.copy(nameInput = action.value) }

            is PairingAction.ClaimInputChanged ->
                _state.update { it.copy(claimInput = action.value) }

            PairingAction.Register -> request {
                val credentials = repository.registerDevice(_state.value.nameInput)
                _state.update { it.copy(credentials = credentials) }
                "Registered as ${credentials.deviceId}"
            }

            PairingAction.CreateCode -> withCredentials { credentials ->
                val response = repository.createPairingCode(credentials)
                _state.update {
                    it.copy(
                        pairingCode = response.code,
                        codeExpiresInSeconds = response.expiresInSeconds,
                        pairedWith = null,
                    )
                }
                "Code created"
            }

            PairingAction.Claim -> withCredentials { credentials ->
                val response = repository.claimPairingCode(credentials, _state.value.claimInput.trim())
                _state.update { it.copy(pairedWith = response.peer) }
                if (response.paired) "Paired" else "Not paired"
            }

            PairingAction.ClearPairing -> withCredentials { credentials ->
                repository.clearPairing(credentials)
                _state.value = PairingUiState()
                "Pairing cleared. This phone is no longer registered."
            }
        }
    }

    private fun withCredentials(block: suspend (DeviceCredentials) -> String) {
        val credentials = _state.value.credentials
        if (credentials == null) {
            _state.update { it.copy(message = "Register this phone first") }
            return
        }
        request { block(credentials) }
    }

    /** Runs a backend call, tracking busy state and turning failures into a visible message. */
    private fun request(block: suspend () -> String) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true) }
            val message = try {
                block()
            } catch (error: Exception) {
                "Error: ${error.message ?: error::class.simpleName}"
            }
            _state.update { it.copy(isBusy = false, message = message) }
        }
    }
}
