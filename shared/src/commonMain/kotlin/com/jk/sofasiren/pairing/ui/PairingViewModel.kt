package com.jk.sofasiren.pairing.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jk.sofasiren.pairing.domain.DeviceCredentials
import com.jk.sofasiren.pairing.domain.DeviceForgottenException
import com.jk.sofasiren.pairing.domain.InvalidPairingCodeException
import com.jk.sofasiren.pairing.domain.PairingRepository
import com.jk.sofasiren.pairing.domain.PushTokenSource
import com.jk.sofasiren.pairing.domain.ServerUnreachableException
import com.jk.sofasiren.pairing.domain.SignalNotSentException
import com.jk.sofasiren.pairing.domain.SignalType
import com.jk.sofasiren.pairing.ui.model.PairMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

class PairingViewModel(
    private val repository: PairingRepository,
    private val pushTokens: PushTokenSource,
) : ViewModel() {

    private val _state = MutableStateFlow(PairingUiState())
    val state: StateFlow<PairingUiState> = _state.asStateFlow()

    private var expiryJob: Job? = null

    private val initialLoad: Job = viewModelScope.launch {
        val credentials = repository.savedCredentials()
        val peer = repository.savedPeer()
        _state.update { it.copy(isLoaded = true, credentials = credentials, pairedWith = peer) }
    }

    fun onAction(action: PairingAction) {
        when (action) {
            is PairingAction.NameChanged ->
                _state.update { it.copy(nameInput = action.value) }

            is PairingAction.ClaimInputChanged ->
                _state.update { it.copy(claimInput = action.value) }

            PairingAction.Register -> request {
                val credentials = repository.registerDevice(_state.value.nameInput.trim())
                _state.update { it.copy(credentials = credentials) }
                syncPushToken(credentials)
                null
            }

            is PairingAction.SelectPairMode -> {
                _state.update { it.copy(pairMode = action.mode, message = null) }
                val current = _state.value
                if (action.mode == PairMode.ShowCode && (current.pairingCode == null || current.codeExpired)) {
                    onAction(PairingAction.CreateCode)
                }
            }

            PairingAction.CreateCode -> withCredentials { credentials ->
                val code = repository.createPairingCode(credentials)
                _state.update {
                    it.copy(pairingCode = code.code, codeExpiresInSeconds = code.expiresInSeconds, codeExpired = false)
                }
                startExpiryTimer(code.expiresInSeconds)
                null
            }

            PairingAction.Claim -> withCredentials { credentials ->
                val peer = repository.claimPairingCode(credentials, _state.value.claimInput.trim())
                expiryJob?.cancel()
                _state.update { it.copy(pairedWith = peer) }
                syncPushToken(credentials)
                null
            }

            PairingAction.ConfirmPaired -> withCredentials { credentials ->
                val peer = repository.refreshPeer(credentials)
                if (peer == null) {
                    MESSAGE_PAIRING_INCOMPLETE
                } else {
                    expiryJob?.cancel()
                    _state.update { it.copy(pairedWith = peer) }
                    syncPushToken(credentials)
                    null
                }
            }

            is PairingAction.SendSignal -> withCredentials { credentials ->
                repository.sendSignal(credentials, action.type)
                val label = if (action.type == SignalType.SOS) "SOS" else "Find signal"
                "$label sent to ${_state.value.pairedWith?.name ?: "your other device"}"
            }

            PairingAction.Refresh -> refreshQuietly()

            PairingAction.Unpair -> withCredentials { credentials ->
                repository.unpair(credentials)
                _state.update {
                    it.copy(
                        pairedWith = null,
                        pairMode = null,
                        pairingCode = null,
                        codeExpiresInSeconds = null,
                        codeExpired = false,
                        claimInput = "",
                    )
                }
                MESSAGE_UNPAIRED
            }

            PairingAction.ResetDevice -> withCredentials { credentials ->
                repository.resetDevice(credentials)
                expiryJob?.cancel()
                _state.value = PairingUiState(isLoaded = true)
                MESSAGE_RESET
            }
        }
    }

    /**
     * Updates the Peer from the service when the app opens or resumes. Unlike [request] it reports nothing
     * when the service cannot be reached: the screen just keeps what it has.
     */
    private fun refreshQuietly() {
        viewModelScope.launch {
            initialLoad.join()
            val credentials = _state.value.credentials ?: return@launch
            val peerAtStart = _state.value.pairedWith
            try {
                val peer = repository.refreshPeer(credentials)
                // A claim, confirmation or unpairing that finished while we waited is newer than this answer.
                _state.update { if (it.pairedWith == peerAtStart) it.copy(pairedWith = peer) else it }
                syncPushToken(credentials)
            } catch (error: CancellationException) {
                throw error
            } catch (error: DeviceForgottenException) {
                forgetEverything()
            } catch (error: Exception) {
                // Offline or a service error: keep the current screen.
            }
        }
    }

    /**
     * Gives the service our push token, so the Peer can send us Signals. Quiet on purpose: if it fails, the next
     * app resume tries again. A Device the service has forgotten is still reported to the caller.
     */
    private suspend fun syncPushToken(credentials: DeviceCredentials) {
        val token = pushTokens.currentToken() ?: return
        try {
            repository.registerPushToken(credentials, token)
        } catch (error: DeviceForgottenException) {
            throw error
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // Retried on the next resume.
        }
    }

    private fun startExpiryTimer(seconds: Int) {
        expiryJob?.cancel()
        expiryJob = viewModelScope.launch {
            delay(seconds.seconds)
            _state.update { it.copy(codeExpired = true) }
        }
    }

    /** The service no longer knows this Device: back to the first step. */
    private fun forgetEverything() {
        expiryJob?.cancel()
        _state.value = PairingUiState(isLoaded = true, message = MESSAGE_FORGOTTEN)
    }

    private fun withCredentials(block: suspend (DeviceCredentials) -> String?) {
        val credentials = _state.value.credentials
        if (credentials == null) {
            _state.update { it.copy(message = "Register this device first") }
            return
        }
        request { block(credentials) }
    }

    /**
     * Runs a backend call, tracking busy state and turning failures into a visible message.
     * [block] returns the message to show afterwards, or null for none.
     */
    private fun request(block: suspend () -> String?) {
        if (_state.value.isBusy) return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, message = null) }
            try {
                val message = block()
                _state.update { it.copy(isBusy = false, message = message) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: DeviceForgottenException) {
                forgetEverything()
            } catch (error: ServerUnreachableException) {
                fail(MESSAGE_UNREACHABLE)
            } catch (error: InvalidPairingCodeException) {
                fail(MESSAGE_INVALID_CODE)
            } catch (error: SignalNotSentException) {
                fail(error.message ?: MESSAGE_SIGNAL_NOT_SENT)
            } catch (error: Exception) {
                fail("Error: ${error.message ?: error::class.simpleName}")
            }
        }
    }

    private fun fail(message: String) {
        _state.update { it.copy(isBusy = false, message = message) }
    }

    private companion object {
        const val MESSAGE_PAIRING_INCOMPLETE = "Pairing incomplete"
        const val MESSAGE_UNREACHABLE = "Couldn't reach the server"
        const val MESSAGE_INVALID_CODE = "Code not valid or expired. Check it and try again"
        const val MESSAGE_FORGOTTEN = "This device is no longer registered. Register it again."
        const val MESSAGE_UNPAIRED = "Unpaired"
        const val MESSAGE_SIGNAL_NOT_SENT = "Signal not sent. Try again."
        const val MESSAGE_RESET = "Device reset. Register this device to start again."
    }
}
