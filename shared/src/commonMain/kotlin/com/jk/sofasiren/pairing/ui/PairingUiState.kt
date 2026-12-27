package com.jk.sofasiren.pairing.ui

import com.jk.sofasiren.pairing.domain.DeviceCredentials
import com.jk.sofasiren.pairing.domain.Peer
import com.jk.sofasiren.pairing.ui.model.PairMode
import com.jk.sofasiren.pairing.ui.model.WizardStep

data class PairingUiState(
    val isLoaded: Boolean = false,
    val nameInput: String = "My Device",
    val credentials: DeviceCredentials? = null,
    val pairMode: PairMode? = null,
    val pairingCode: String? = null,
    val codeExpiresInSeconds: Int? = null,
    val codeExpired: Boolean = false,
    val claimInput: String = "",
    val pairedWith: Peer? = null,
    val isBusy: Boolean = false,
    val message: String? = null,
) {
    /** The wizard shows only the first step that is not done yet. */
    val step: WizardStep
        get() = when {
            credentials == null -> WizardStep.Register
            pairedWith == null -> WizardStep.Pair
            else -> WizardStep.Signal
        }
}
