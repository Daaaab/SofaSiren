package com.jk.sofasiren.alert

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Vibrator
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.jk.sofasiren.pairing.domain.SignalType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import timber.log.Timber

/**
 * Runs the **Alert** on this Device: looping alarm audio, a blinking torch and continuous vibration, until the user taps Stop.
 * Follows the glossary: a Find Alert ignores repeated Find Signals, and an SOS Signal replaces a running Find Alert.
 */
class AlertForegroundService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var torchCameraId: String? = null
    private var torchOn = false
    private var alertType: SignalType? = null
    private var savedAlarmVolume: Int? = null
    private var audioFocus: AudioFocusRequest? = null

    private val torchBlink = object : Runnable {
        override fun run() {
            toggleTorch()
            handler.postDelayed(this, TORCH_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        Timber.d("Alert: service created")
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alerts from your paired device"
                // The alarm sound and vibration come from the Alert itself, so the channel stays silent.
                setSound(null, null)
                enableVibration(false)
            },
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Timber.i("Alert: stop requested from notification")
            stopSelf()
            return START_NOT_STICKY
        }

        val requested = intent?.getStringExtra(EXTRA_TYPE)?.let { name -> SignalType.entries.firstOrNull { it.name == name } }
            ?: SignalType.FIND
        val sender = intent?.getStringExtra(EXTRA_SENDER).orEmpty()

        val running = alertType
        Timber.i("Alert: start requested, type=%s, sender=%s, running=%s", requested, sender, running)
        // An SOS replaces a running Find Alert; any other repeated Signal changes nothing.
        val effective = if (running == SignalType.SOS) SignalType.SOS else requested
        showForeground(effective, sender)
        if (running == null) {
            alertType = effective
            _isRunning.value = true
            Timber.i("Alert: started (%s)", effective)
            startSound()
            startVibration()
            handler.post(torchBlink)
        } else if (running == SignalType.FIND && requested == SignalType.SOS) {
            alertType = SignalType.SOS
            Timber.i("Alert: SOS replaces the running Find alert")
        } else {
            Timber.d("Alert: %s ignored, alert already running as %s", requested, running)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        Timber.i("Alert: stopped, releasing sound, vibration and torch")
        handler.removeCallbacksAndMessages(null)
        try {
            player?.stop()
        } catch (error: IllegalStateException) {
            // The player was never started or already stopped. Releasing it below is still needed.
            Timber.w(error, "Alert: player was not playing when stopped")
        }
        player?.release()
        player = null
        restoreAlarmVolume()
        abandonAudioFocus()
        _isRunning.value = false
        vibrator?.cancel()
        Timber.d("Alert: vibration cancelled")
        vibrator = null
        if (torchOn) setTorch(false)
        alertType = null
        super.onDestroy()
    }

    private fun showForeground(type: SignalType, sender: String) {
        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, AlertForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        // Opens AlertActivity over the lock screen. Android 14+ only does this if the user has allowed full-screen alerts.
        val fullScreenIntent = PendingIntent.getActivity(
            this,
            0,
            AlertActivity.launchIntent(this, type == SignalType.SOS, sender)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            !getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        ) {
            Timber.w("Alert: full-screen alerts are not allowed, showing the notification only")
        }
        val title = if (type == SignalType.SOS) "Emergency SOS" else "Find my phone"
        val text = if (sender.isBlank()) "Tap Stop when you have found it." else "From $sender. Tap Stop to end the alert."
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenIntent, true)
            .addAction(0, "Stop", stopIntent)
            .build()
        Timber.d("Alert: foreground notification: %s / %s", title, text)
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
    }

    /** Raises the alarm stream to its maximum so the Alert is audible whatever the user's volume was. */
    private fun maxAlarmVolume() {
        val audio = getSystemService(AudioManager::class.java) ?: return
        val previous = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        savedAlarmVolume = previous
        audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        Timber.i("Alert: alarm volume %d -> max %d", previous, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM))
    }

    /** Puts the alarm volume back the way the user had it once the Alert ends. */
    private fun restoreAlarmVolume() {
        val previous = savedAlarmVolume ?: return
        savedAlarmVolume = null
        getSystemService(AudioManager::class.java)?.setStreamVolume(AudioManager.STREAM_ALARM, previous, 0)
        Timber.d("Alert: alarm volume restored to %d", previous)
    }

    /** Takes audio focus for the alarm so other audio, and the screen state, don't stop it. */
    private fun requestAudioFocus(attributes: AudioAttributes) {
        val audio = getSystemService(AudioManager::class.java) ?: return
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { change -> Timber.i("Alert: audio focus changed to %d", change) }
            .build()
        val result = audio.requestAudioFocus(request)
        audioFocus = request
        Timber.i("Alert: audio focus request result=%d", result)
    }

    private fun abandonAudioFocus() {
        val request = audioFocus ?: return
        audioFocus = null
        getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(request)
    }

    private fun startSound() {
        maxAlarmVolume()
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        requestAudioFocus(attributes)
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            Timber.i("Alert: alarm sound uri=%s", uri)
            player = MediaPlayer().apply {
                setAudioAttributes(attributes)
                // Keeps the CPU awake while the screen is off, so the alarm keeps playing when the phone is locked.
                setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                setOnErrorListener { _, what, extra ->
                    Timber.e("Alert: player error what=%d extra=%d", what, extra)
                    true
                }
                setDataSource(this@AlertForegroundService, uri)
                isLooping = true
                prepare()
                start()
                Timber.i("Alert: alarm sound playing")
            }
        } catch (error: Exception) {
            Timber.e(error, "Alert: alarm sound could not start")
        }
    }

    private fun startVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        // Vibrate 600 ms, pause 400 ms, repeating until the alert stops.
        vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400), 0))
        Timber.d("Alert: vibration started, vibrator=%s", vibrator != null)
    }

    private fun toggleTorch() {
        setTorch(!torchOn)
    }

    private fun setTorch(on: Boolean) {
        val manager = getSystemService(CameraManager::class.java) ?: return
        try {
            val cameraId = torchCameraId ?: manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }?.also { torchCameraId = it } ?: return
            manager.setTorchMode(cameraId, on)
            torchOn = on
            Timber.v("Alert: torch %s", if (on) "on" else "off")
        } catch (error: CameraAccessException) {
            Timber.w(error, "Alert: torch unavailable, camera %s", torchCameraId)
            torchCameraId = null
        }
    }

    companion object {
        private val _isRunning = MutableStateFlow(false)

        /** True while an Alert is running. [AlertActivity] closes when this turns false. */
        val isRunning: StateFlow<Boolean> = _isRunning

        private const val ACTION_START = "com.jk.sofasiren.alert.START"
        private const val ACTION_STOP = "com.jk.sofasiren.alert.STOP"
        private const val EXTRA_TYPE = "type"
        private const val EXTRA_SENDER = "sender"
        private const val CHANNEL_ID = "alerts"
        private const val NOTIFICATION_ID = 1
        private const val TORCH_INTERVAL_MS = 500L

        /** Stops the running Alert, as the notification's Stop action does. */
        fun stop(context: Context) {
            context.startService(Intent(context, AlertForegroundService::class.java).setAction(ACTION_STOP))
        }

        /** Starts an Alert for a received Signal. Allowed from the background for high-priority FCM messages. */
        fun start(context: Context, type: SignalType, senderName: String) {
            val intent = Intent(context, AlertForegroundService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_TYPE, type.name)
                .putExtra(EXTRA_SENDER, senderName)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
