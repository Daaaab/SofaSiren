package com.jk.sofasiren.pairing.ui.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jk.sofasiren.pairing.domain.DeviceCredentials
import com.jk.sofasiren.pairing.domain.Peer
import com.jk.sofasiren.pairing.domain.SignalType
import com.jk.sofasiren.pairing.ui.PairingAction
import com.jk.sofasiren.pairing.ui.PairingUiState
import com.jk.sofasiren.pairing.ui.PairingViewModel
import com.jk.sofasiren.pairing.ui.model.PairMode
import com.jk.sofasiren.pairing.ui.model.WizardStep

/**
 * Entry point for the pairing feature. The host (for example androidApp) creates the ViewModel
 * and supplies the Worker URL of its build variant, which is shown for debugging.
 */
@Composable
fun PairingApp(viewModel: PairingViewModel, workerUrl: String) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Runs when the app opens and every time it comes back to the foreground.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onAction(PairingAction.Refresh) }
    MaterialTheme {
        PairingScreen(state = state, workerUrl = workerUrl, onAction = viewModel::onAction)
    }
}

private enum class PendingConfirmation { Unpair, Reset }

/** Stateless screen: no ViewModel, so it can be previewed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairingScreen(
    state: PairingUiState,
    workerUrl: String,
    onAction: (PairingAction) -> Unit,
) {
    var pending by remember { mutableStateOf<PendingConfirmation?>(null) }
    pending?.let { confirmation ->
        ConfirmationDialog(
            confirmation = confirmation,
            onConfirm = {
                pending = null
                onAction(
                    when (confirmation) {
                        PendingConfirmation.Unpair -> PairingAction.Unpair
                        PendingConfirmation.Reset -> PairingAction.ResetDevice
                    },
                )
            },
            onDismiss = { pending = null },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sofa Siren") },
                actions = {
                    if (state.credentials != null) {
                        TopBarMenu(
                            isPaired = state.pairedWith != null,
                            enabled = !state.isBusy,
                            onUnpair = { pending = PendingConfirmation.Unpair },
                            onReset = { pending = PendingConfirmation.Reset },
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.isLoaded) {
                when (state.step) {
                    WizardStep.Register -> RegisterStep(state, onAction)
                    WizardStep.Pair -> PairStep(state, onAction)
                    WizardStep.Signal -> SignalStep(state, onAction)
                }
            }
            if (state.isBusy) Text("Working...")
            state.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Text("Worker: $workerUrl", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun TopBarMenu(isPaired: Boolean, enabled: Boolean, onUnpair: () -> Unit, onReset: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, enabled = enabled) { Text("⋮") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (isPaired) {
                DropdownMenuItem(
                    text = { Text("Unpair") },
                    onClick = {
                        expanded = false
                        onUnpair()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text("Reset device") },
                onClick = {
                    expanded = false
                    onReset()
                },
            )
        }
    }
}

@Composable
private fun ConfirmationDialog(confirmation: PendingConfirmation, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val (title, text, confirmLabel) = when (confirmation) {
        PendingConfirmation.Unpair -> Triple(
            "Unpair?",
            "This ends the pairing on both devices. You can pair again afterwards.",
            "Unpair",
        )

        PendingConfirmation.Reset -> Triple(
            "Reset device?",
            "This removes this device from the server and ends any pairing. " +
                "You will need to register and pair again.",
            "Reset",
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun RegisterStep(state: PairingUiState, onAction: (PairingAction) -> Unit) {
    Text("Register Device", style = MaterialTheme.typography.headlineSmall)
    OutlinedTextField(
        value = state.nameInput,
        onValueChange = { onAction(PairingAction.NameChanged(it)) },
        label = { Text("Device name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = { onAction(PairingAction.Register) },
        enabled = !state.isBusy && state.nameInput.isNotBlank(),
    ) { Text("Register") }
}

@Composable
private fun PairStep(state: PairingUiState, onAction: (PairingAction) -> Unit) {
    Text("Pair with another device", style = MaterialTheme.typography.headlineSmall)
    when (state.pairMode) {
        null -> {
            Text("How do you want to pair?")
            Button(
                onClick = { onAction(PairingAction.SelectPairMode(PairMode.ShowCode)) },
                enabled = !state.isBusy,
            ) { Text("Show a code") }
            Button(
                onClick = { onAction(PairingAction.SelectPairMode(PairMode.EnterCode)) },
                enabled = !state.isBusy,
            ) { Text("Enter a code") }
        }

        PairMode.ShowCode -> ShowCode(state, onAction)
        PairMode.EnterCode -> EnterCode(state, onAction)
    }
    if (state.pairMode != null) {
        TextButton(onClick = { onAction(PairingAction.SelectPairMode(null)) }, enabled = !state.isBusy) {
            Text("Change")
        }
    }
}

@Composable
private fun ShowCode(state: PairingUiState, onAction: (PairingAction) -> Unit) {
    val code = state.pairingCode
    if (code == null) {
        Button(onClick = { onAction(PairingAction.CreateCode) }, enabled = !state.isBusy) { Text("Create code") }
        return
    }
    Text("Enter this code on the other device", style = MaterialTheme.typography.bodyMedium)
    Text(code, style = MaterialTheme.typography.headlineMedium)
    if (state.codeExpired) {
        Text("This code has expired.")
        Button(onClick = { onAction(PairingAction.CreateCode) }, enabled = !state.isBusy) { Text("Create new code") }
    } else {
        state.codeExpiresInSeconds?.let { Text("Valid for $it seconds") }
    }
    Button(onClick = { onAction(PairingAction.ConfirmPaired) }, enabled = !state.isBusy) { Text("Confirm paired") }
}

@Composable
private fun EnterCode(state: PairingUiState, onAction: (PairingAction) -> Unit) {
    OutlinedTextField(
        value = state.claimInput,
        onValueChange = { onAction(PairingAction.ClaimInputChanged(it)) },
        label = { Text("Pairing code") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = { onAction(PairingAction.Claim) },
        enabled = !state.isBusy && state.claimInput.isNotBlank(),
    ) { Text("Pair") }
}

@Composable
private fun SignalStep(state: PairingUiState, onAction: (PairingAction) -> Unit) {
    Text("Signal", style = MaterialTheme.typography.headlineSmall)
    state.pairedWith?.let { Text("Paired with ${it.name} (${it.platform})") }
    Button(
        onClick = { onAction(PairingAction.SendSignal(SignalType.FIND)) },
        enabled = !state.isBusy,
    ) { Text("Find phone") }
}

private val previewCredentials = DeviceCredentials("dev_preview", "secret")

@Preview
@Composable
fun RegisterStepPreview() {
    MaterialTheme { PairingScreen(PairingUiState(isLoaded = true), "http://127.0.0.1:8787", {}) }
}

@Preview
@Composable
fun PairStepPreview() {
    MaterialTheme {
        PairingScreen(
            state = PairingUiState(
                isLoaded = true,
                credentials = previewCredentials,
                pairMode = PairMode.ShowCode,
                pairingCode = "D7J8GAJ8",
                codeExpiresInSeconds = 300,
            ),
            workerUrl = "http://127.0.0.1:8787",
            onAction = {},
        )
    }
}

@Preview
@Composable
fun SignalStepPreview() {
    MaterialTheme {
        PairingScreen(
            state = PairingUiState(
                isLoaded = true,
                credentials = previewCredentials,
                pairedWith = Peer("dev_peer", "Anna's Phone", "android"),
            ),
            workerUrl = "http://127.0.0.1:8787",
            onAction = {},
        )
    }
}
