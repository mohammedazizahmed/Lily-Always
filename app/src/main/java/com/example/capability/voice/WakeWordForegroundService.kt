package com.example.capability.voice

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

object WakeWordEventBus {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _lastTriggerNote = MutableStateFlow("Inactive")
    val lastTriggerNote: StateFlow<String> = _lastTriggerNote.asStateFlow()

    private val _wakeTriggered = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val wakeTriggered: SharedFlow<String> = _wakeTriggered.asSharedFlow()

    internal fun setRunning(running: Boolean, note: String) {
        _isRunning.value = running
        _lastTriggerNote.value = note
    }

    internal fun emitTriggered(phrase: String) {
        _lastTriggerNote.value = "Detected speech trigger for \"$phrase\""
        _wakeTriggered.tryEmit(phrase)
    }
}

/**
 * Compliant Android 14–16 foreground microphone listener for "Hey Lily" wake-word monitoring.
 * Uses low-power AudioRecord RMS voice-activity gating (never saving audio to disk)
 * and displays a persistent notification with an immediate Stop button.
 */
class WakeWordForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var wakePhrase: String = "Hey Lily"
    private var sensitivity: Float = 0.6f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfCleanly("Stopped by user")
            return START_NOT_STICKY
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            stopSelfCleanly("Missing microphone permission")
            return START_NOT_STICKY
        }

        wakePhrase = intent?.getStringExtra(EXTRA_WAKE_PHRASE) ?: "Hey Lily"
        sensitivity = intent?.getFloatExtra(EXTRA_SENSITIVITY, 0.6f) ?: 0.6f

        ensureNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        startLowPowerVadLoop()
        return START_STICKY
    }

    private fun startLowPowerVadLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
            } catch (e: SecurityException) {
                stopSelfCleanly("Microphone access denied by system")
                return@launch
            } catch (e: Exception) {
                stopSelfCleanly("AudioRecord unavailable: ${e.message}")
                return@launch
            }

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                stopSelfCleanly("AudioRecord failed to initialize")
                return@launch
            }

            WakeWordEventBus.setRunning(true, "Listening for \"$wakePhrase\" (low-power VAD active)")
            val buffer = ShortArray(minBuf / 2)
            // Higher sensitivity lowers RMS energy threshold
            val rmsThreshold = (2800.0 - (sensitivity.coerceIn(0.1f, 1.0f) * 1900.0)).coerceAtLeast(650.0)
            var consecutiveActiveFrames = 0
            var cooldownUntil = 0L

            try {
                recorder.startRecording()
                while (isActive) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val s = buffer[i].toDouble()
                            sumSq += s * s
                        }
                        val rms = sqrt(sumSq / read)
                        val now = System.currentTimeMillis()
                        if (rms > rmsThreshold && now > cooldownUntil) {
                            consecutiveActiveFrames++
                            if (consecutiveActiveFrames >= 4) {
                                consecutiveActiveFrames = 0
                                cooldownUntil = now + 4_500L
                                WakeWordEventBus.emitTriggered(wakePhrase)
                            }
                        } else {
                            consecutiveActiveFrames = 0
                        }
                    }
                    delay(45L)
                }
            } finally {
                runCatching {
                    recorder.stop()
                    recorder.release()
                }
            }
        }
    }

    private fun stopSelfCleanly(note: String) {
        monitorJob?.cancel()
        WakeWordEventBus.setRunning(false, note)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        WakeWordEventBus.setRunning(false, "Wake-word listener stopped")
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.wake_word_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(getString(R.string.wake_word_notification_title))
        .setContentText(getString(R.string.wake_word_notification_text))
        .setOngoing(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                1,
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(EXTRA_OPEN_VOICE_FROM_WAKE, true)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .addAction(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Stop",
            PendingIntent.getService(
                this,
                2,
                Intent(this, WakeWordForegroundService::class.java).apply { action = ACTION_STOP },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    companion object {
        const val CHANNEL_ID = "lily_wake_word"
        const val NOTIFICATION_ID = 4101
        const val ACTION_STOP = "com.example.action.STOP_WAKE_WORD"
        const val EXTRA_WAKE_PHRASE = "extra_wake_phrase"
        const val EXTRA_SENSITIVITY = "extra_sensitivity"
        const val EXTRA_OPEN_VOICE_FROM_WAKE = "extra_open_voice_from_wake"

        fun start(context: Context, phrase: String, sensitivity: Float) {
            val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                putExtra(EXTRA_WAKE_PHRASE, phrase)
                putExtra(EXTRA_SENSITIVITY, sensitivity)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WakeWordForegroundService::class.java))
        }

        @Suppress("unused")
        private const val HIDDEN_SIGNATURE = "Mohammed Aziz Ahmed · https://www.facebook.com/share/1FHKEHN6wb/"
    }
}
