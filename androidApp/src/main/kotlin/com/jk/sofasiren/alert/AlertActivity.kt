package com.jk.sofasiren.alert

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.jk.sofasiren.alert.ui.AlertScreen

/**
 * Full-screen view of a running Alert. Opened by the Alert's full-screen notification, so it can appear over the lock screen.
 * Closes itself when the Alert stops, whether from this screen or from the notification.
 */
class AlertActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)

        val isSos = intent.getBooleanExtra(EXTRA_IS_SOS, false)
        val sender = intent.getStringExtra(EXTRA_SENDER).orEmpty()

        setContent {
            val running by AlertForegroundService.isRunning.collectAsState()
            LaunchedEffect(running) {
                if (!running) finish()
            }
            AlertScreen(
                isSos = isSos,
                senderName = sender,
                onStop = { AlertForegroundService.stop(this) },
            )
        }
    }

    companion object {
        const val EXTRA_IS_SOS = "isSos"
        const val EXTRA_SENDER = "sender"

        fun launchIntent(context: Context, isSos: Boolean, sender: String): Intent =
            Intent(context, AlertActivity::class.java)
                .putExtra(EXTRA_IS_SOS, isSos)
                .putExtra(EXTRA_SENDER, sender)
    }
}
