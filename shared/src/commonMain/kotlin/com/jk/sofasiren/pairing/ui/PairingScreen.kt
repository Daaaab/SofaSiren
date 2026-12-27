package com.jk.sofasiren.pairing.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jk.sofasiren.pairing.domain.DeviceCredentials

/**
 * Entry point for the pairing feature. The host (for example androidApp) creates the ViewModel
 * and supplies the Worker URL of its build variant, which is shown for debugging.
 */
@Composable
fun PairingApp(viewModel: PairingViewModel, workerUrl: String) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    MaterialTheme {
        PairingScreen(state = state, workerUrl = workerUrl, onAction = viewModel::onAction)
    }
}

/** Stateless screen: no ViewModel, so it can be previewed. */
@Composable
fun PairingScreen(
    state: PairingUiState,
    workerUrl: String,
    onAction: (PairingAction) -> Unit,
) {
    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear pairing?") },
            text = {
                Text(
                    "This ends the pairing with the other phone and removes this phone's registration " +
                        "from the server. You will need to register and pair again.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onAction(PairingAction.ClearPairing)
                }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Pairing POC", style = MaterialTheme.typography.headlineSmall)
        Text("Worker: $workerUrl", style = MaterialTheme.typography.bodySmall)

        Text("1. Register this phone", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = state.nameInput,
            onValueChange = { onAction(PairingAction.NameChanged(it)) },
            label = { Text("Phone name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { onAction(PairingAction.Register) },
            enabled = !state.isBusy && state.credentials == null,
        ) { Text("Register") }
        state.credentials?.let { Text("Registered: ${it.deviceId}") }

        Text("2. Create a code (on the first phone)", style = MaterialTheme.typography.titleMedium)
        Button(
            onClick = { onAction(PairingAction.CreateCode) },
            enabled = !state.isBusy,
        ) { Text("Create pairing code") }
        state.pairingCode?.let { code ->
            Text("Code: $code", style = MaterialTheme.typography.headlineMedium)
            state.codeExpiresInSeconds?.let { Text("Valid for $it seconds") }
        }

        Text("3. Enter a code (on the second phone)", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = state.claimInput,
            onValueChange = { onAction(PairingAction.ClaimInputChanged(it)) },
            label = { Text("Pairing code") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { onAction(PairingAction.Claim) },
            enabled = !state.isBusy,
        ) { Text("Pair") }
        state.pairedWith?.let { peer ->
            Text("Paired with ${peer.name} (${peer.platform})")
        }

        if (state.credentials != null) {
            Button(
                onClick = { confirmClear = true },
                enabled = !state.isBusy,
            ) { Text("Clear pairing") }
        }

        if (state.isBusy) Text("Working...")
        state.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Preview
@Composable
fun PairingScreenPreview() {
    MaterialTheme {
        PairingScreen(
            state = PairingUiState(
                credentials = DeviceCredentials("dev_preview", "secret"),
                pairingCode = "D7J8GAJ8",
                codeExpiresInSeconds = 300,
                message = "Code created",
            ),
            workerUrl = "http://10.0.2.2:8787",
            onAction = {},
        )
    }
}
