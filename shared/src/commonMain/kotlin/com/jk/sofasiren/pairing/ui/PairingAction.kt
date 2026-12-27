package com.jk.sofasiren.pairing.ui

import com.jk.sofasiren.pairing.domain.SignalType
import com.jk.sofasiren.pairing.ui.model.PairMode

sealed interface PairingAction {
    data class NameChanged(val value: String) : PairingAction
    data object Register : PairingAction

    /** Picks how to pair. Null goes back to the choice. */
    data class SelectPairMode(val mode: PairMode?) : PairingAction
    data object CreateCode : PairingAction
    data class ClaimInputChanged(val value: String) : PairingAction
    data object Claim : PairingAction

    /** The Creator asks the service whether the other device has entered the code. */
    data object ConfirmPaired : PairingAction

    /** Silent refresh when the app opens or resumes. */
    data object Refresh : PairingAction
    data object Unpair : PairingAction
    data object ResetDevice : PairingAction

    /** Sends a Signal to the Peer. */
    data class SendSignal(val type: SignalType) : PairingAction
}
