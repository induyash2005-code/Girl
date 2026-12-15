package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.AudioEngineHolder
import com.example.dsp.VoicePreset
import com.example.ipc.VoiceConfigRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Persistent Foreground Service that keeps Aether Vox alive in the background while
 * the user uses hooked apps (e.g., WePlay, Discord, games) or Live Earphone Test.
 */
class AetherVoxKeepAliveService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null
    private lateinit var repository: VoiceConfigRepository

    override fun onCreate() {
        super.onCreate()
        repository = VoiceConfigRepository.getInstance(applicationContext)
        createNotificationChannel()
        startForegroundCompat()
        _isRunning.value = true
        startObserverLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_HOOK -> {
                val current = repository.state.value.params.enabled
                repository.setMasterEnabled(!current)
                updateNotification()
            }
            ACTION_TOGGLE_BYPASS -> {
                val currentBypass = repository.state.value.params.bypass
                if (currentBypass) {
                    repository.applyPreset(VoicePreset.NATURAL_GIRL)
                } else {
                    repository.applyPreset(VoicePreset.BYPASS)
                }
                updateNotification()
            }
            ACTION_STOP_SERVICE -> {
                AudioEngineHolder.earphoneEngine.stop()
                _isRunning.value = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH_TYPE -> {
                startForegroundCompat()
                updateNotification()
            }
            else -> {
                startForegroundCompat()
                updateNotification()
            }
        }
        return START_STICKY
    }

    private fun startObserverLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            launch {
                repository.state.collect { engineState ->
                    AudioEngineHolder.earphoneEngine.updateParameters(engineState.params)
                    updateNotification()
                }
            }
            launch {
                AudioEngineHolder.earphoneEngine.isTesting.collect {
                    startForegroundCompat()
                    updateNotification()
                }
            }
            // Keep IPC state & telemetry fresh while running in background
            while (isActive) {
                repository.refreshTelemetryFromPrefs()
                delay(2000L)
            }
        }
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val hasMicPerm = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val micActive = AudioEngineHolder.earphoneEngine.isTesting.value

            val fgsType = if (micActive && hasMicPerm) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
            startForeground(NOTIFICATION_ID, notification, fgsType)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val state = repository.state.value
        val params = state.params
        val testing = AudioEngineHolder.earphoneEngine.isTesting.value
        val hookLive = state.telemetry.isLive()

        val title = when {
            !params.enabled -> "Aether Vox · Hook Paused"
            hookLive -> "Aether Vox · Live on ${state.telemetry.lastHookedPackage}"
            testing -> "Aether Vox · Earphone Monitor Active"
            params.bypass -> "Aether Vox · Bypass Mode"
            else -> "Aether Vox · Voice Hook Active in Background"
        }

        val profileName = state.clonedProfiles.firstOrNull { it.id == state.activeCloneId }?.name
            ?: state.selectedPreset?.title
            ?: "Custom"

        val contentText = String.format(
            Locale.US,
            "%s (%.2fx) · Targets: %d app(s)",
            profileName,
            params.pitchRatio,
            state.targetPackages.size
        )

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleHookIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AetherVoxKeepAliveService::class.java).apply { action = ACTION_TOGGLE_HOOK },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleBypassIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, AetherVoxKeepAliveService::class.java).apply { action = ACTION_TOGGLE_BYPASS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, AetherVoxKeepAliveService::class.java).apply { action = ACTION_STOP_SERVICE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(
                0,
                if (params.enabled) "Pause Hook" else "Enable Hook",
                toggleHookIntent
            )
            .addAction(
                0,
                if (params.bypass) "Female FX" else "Bypass",
                toggleBypassIntent
            )
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Aether Vox Background Hook",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps Aether Vox voice modulation hook & IPC bridge active in background."
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        _isRunning.value = false
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "aether_vox_keepalive"
        private const val NOTIFICATION_ID = 1904

        const val ACTION_START = "com.example.service.START"
        const val ACTION_REFRESH_TYPE = "com.example.service.REFRESH_TYPE"
        const val ACTION_TOGGLE_HOOK = "com.example.service.TOGGLE_HOOK"
        const val ACTION_TOGGLE_BYPASS = "com.example.service.TOGGLE_BYPASS"
        const val ACTION_STOP_SERVICE = "com.example.service.STOP"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, AetherVoxKeepAliveService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun refreshType(context: Context) {
            if (!_isRunning.value) return
            val intent = Intent(context, AetherVoxKeepAliveService::class.java).apply {
                action = ACTION_REFRESH_TYPE
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            if (!_isRunning.value) return
            val intent = Intent(context, AetherVoxKeepAliveService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            context.startService(intent)
        }
    }
}
