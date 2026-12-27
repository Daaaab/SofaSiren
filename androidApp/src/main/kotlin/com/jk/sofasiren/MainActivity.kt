package com.jk.sofasiren

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.jk.sofasiren.pairing.ui.view.PairingApp
import com.jk.sofasiren.pairing.ui.PairingViewModel
import org.koin.compose.viewmodel.koinViewModel
import timber.log.Timber

class MainActivity : ComponentActivity() {

    // Alerts are shown as notifications, which Android 13+ only shows once the user allows them.
    private val requestNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Timber.i("Notifications permission granted: %s", granted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            Timber.d("Requesting notification permission")
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            // Dependencies come from Koin (see SofaSirenApp); the UI lives in shared.
            PairingApp(
                viewModel = koinViewModel<PairingViewModel>(),
                workerUrl = BuildConfig.WORKER_BASE_URL,
            )
        }
    }
}
