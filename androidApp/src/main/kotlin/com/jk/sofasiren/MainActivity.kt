package com.jk.sofasiren

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.jk.sofasiren.pairing.ui.view.PairingApp
import com.jk.sofasiren.pairing.ui.PairingViewModel
import org.koin.compose.viewmodel.koinViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            // Dependencies come from Koin (see SofaSirenApp); the UI lives in shared.
            PairingApp(
                viewModel = koinViewModel<PairingViewModel>(),
                workerUrl = BuildConfig.WORKER_BASE_URL,
            )
        }
    }
}
