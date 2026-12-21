package com.jk.sofasiren

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jk.sofasiren.pairing.PairingApp
import com.jk.sofasiren.pairing.PairingViewModel
import com.jk.sofasiren.pairing.createAndroidWorkerApi

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            // The host supplies platform pieces (HTTP engine, Worker URL); the UI lives in shared.
            val viewModel = viewModel {
                PairingViewModel(createAndroidWorkerApi(BuildConfig.WORKER_BASE_URL))
            }
            PairingApp(viewModel = viewModel, workerUrl = BuildConfig.WORKER_BASE_URL)
        }
    }
}
