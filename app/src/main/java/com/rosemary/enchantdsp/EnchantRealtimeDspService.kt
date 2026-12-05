package com.rosemary.enchantdsp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat

/**
 * Persistent Real-Time Audio DSP Foreground Service.
 * Monitors AudioManager.AudioPlaybackCallback so whenever you switch between
 * YouTube, Spotify, TikTok, or Bluetooth, DynamicsProcessing stays locked on!
 */
class EnchantRealtimeDspService : Service() {

    companion object {
        const val ACTION_START = "com.rosemary.enchantdsp.START"
        const val ACTION_REFRESH = "com.rosemary.enchantdsp.REFRESH"
        const val ACTION_STOP = "com.rosemary.enchantdsp.STOP"
        private const val CHANNEL_ID = "rosemary_realtime_dsp_ch"
        private const val NOTIF_ID = 1010
    }

    private lateinit var audioManager: AudioManager
    private lateinit var engine: DspAudioEngine
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastNotifUpdate = 0L

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            val count = configs?.size ?: 0
            DspState.activeSessionCount = count
            // Re-verify Global Mix attachment whenever an app starts/resumes audio
            if (count > 0 && DspState.masterEnabled) {
                if (!engine.isHealthy()) {
                    engine.start(0)
                } else {
                    engine.refreshStaticSettings()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        engine = DspAudioEngine { frame ->
            DspState.liveModeLabel = frame.modeLabel
            DspState.liveBassEnergy = frame.bassEnergy
            DspState.liveMidEnergy = frame.midEnergy
            DspState.liveTrebleEnergy = frame.trebleEnergy
            DspState.liveOffsetsDb = frame.bandOffsetsDb

            val now = System.currentTimeMillis()
            if (now - lastNotifUpdate > 1500L) {
                lastNotifUpdate = now
                updateNotification(frame.modeLabel)
            }
        }
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                DspState.serviceRunning = false
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH -> {
                engine.refreshStaticSettings()
                updateNotification(DspState.liveModeLabel)
                return START_STICKY
            }
        }

        val notif = buildNotification("Đang chạy Real-Time DSP & Auto-EQ...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, notif)
        }

        DspState.serviceRunning = true
        engine.start(0)
        audioManager.registerAudioPlaybackCallback(playbackCallback, mainHandler)
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { audioManager.unregisterAudioPlaybackCallback(playbackCallback) }
        engine.stop()
        DspState.serviceRunning = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Rosemary Real-Time Audio DSP",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Giữ bộ xử lý EQ & Auto-EQ thời gian thực luôn hoạt động"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun buildNotification(subtitle: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("Rosemary Enchant Real-Time DSP")
            .setContentText(subtitle)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .build()
    }

    private fun updateNotification(subtitle: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification(subtitle))
    }
}
