package com.jk.sofasiren

import android.Manifest
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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

    override fun onResume() {
        super.onResume()
        offerFullScreenAlertsIfNeeded()
    }

    /**
     * Android 14+ does not give full-screen alerts to apps by default. Without them an Alert shows only as a notification.
     * Asks once, and only after notifications are allowed, so the two prompts don't overlap.
     */
    private fun offerFullScreenAlertsIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val notifications = getSystemService(NotificationManager::class.java)
        if (notifications.canUseFullScreenIntent()) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return

        val prefs = getSharedPreferences("prompts", MODE_PRIVATE)
        if (prefs.getBoolean(KEY_FULL_SCREEN_PROMPTED, false)) return
        prefs.edit().putBoolean(KEY_FULL_SCREEN_PROMPTED, true).apply()

        AlertDialog.Builder(this)
            .setTitle("Allow full-screen alerts")
            .setMessage("So an alert can show over the lock screen, allow Sofa Siren to use full-screen notifications.")
            .setPositiveButton("Open settings") { _, _ ->
                startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")),
                )
            }
            .setNegativeButton("Not now", null)
            .show()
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

    companion object {
        private const val KEY_FULL_SCREEN_PROMPTED = "fullScreenPrompted"
    }
}
