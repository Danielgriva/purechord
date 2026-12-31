package com.purechord.app.service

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
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.purechord.app.MainActivity
import com.purechord.app.PureChordApp
import com.purechord.app.R

class CallForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var floatingOverlay: FloatingCallOverlay? = null
    private var isForegroundStarted: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val engine = (application as PureChordApp).engine
        floatingOverlay = FloatingCallOverlay(applicationContext, engine)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                floatingOverlay?.hide()
                isForegroundStarted = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_SHOW_OVERLAY -> {
                if (!isForegroundStarted) {
                    promoteToForeground("Studio call active", includeCamera = false)
                }
                floatingOverlay?.show()
                return START_NOT_STICKY
            }

            ACTION_HIDE_OVERLAY -> {
                floatingOverlay?.hide()
                return START_NOT_STICKY
            }
        }

        val statusText = intent?.getStringExtra(EXTRA_STATUS) ?: "Studio Raw audio call active"
        val includeCamera = intent?.getBooleanExtra(EXTRA_VIDEO, false) == true
        promoteToForeground(statusText, includeCamera)
        acquireLocks()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        floatingOverlay?.hide()
        floatingOverlay = null
        isForegroundStarted = false
        releaseLocks()
        super.onDestroy()
    }

    private fun promoteToForeground(statusText: String, includeCamera: Boolean) {
        ensureNotificationChannel()
        val notification = buildNotification(statusText)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var baseType = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
                baseType = baseType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            val fullType = if (includeCamera && hasPermission(Manifest.permission.CAMERA)) {
                baseType or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            } else {
                baseType
            }
            try {
                startForeground(NOTIFICATION_ID, notification, fullType)
                isForegroundStarted = true
            } catch (_: Throwable) {
                try {
                    startForeground(NOTIFICATION_ID, notification, baseType)
                    isForegroundStarted = true
                } catch (_: Throwable) {
                }
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
            isForegroundStarted = true
        }
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun acquireLocks() {
        if (wakeLock?.isHeld != true) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "PureChord::StudioCallWakeLock",
            ).apply {
                setReferenceCounted(false)
                acquire(4 * 60 * 60 * 1000L)
            }
        }
        if (wifiLock?.isHeld != true) {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm.createWifiLock(mode, "PureChord::StudioWifiLock").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseLocks() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Throwable) {
        }
        wakeLock = null

        try {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        } catch (_: Throwable) {
        }
        wifiLock = null
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Active Studio Session",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Keeps PureChord studio audio active when using other apps or with screen off."
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_studio_notif)
            .setContentTitle("PureChord Studio Live")
            .setContentText(statusText)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setContentIntent(pendingOpen)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "purechord_active_session"
        private const val NOTIFICATION_ID = 7001
        private const val ACTION_START = "com.purechord.app.action.START_CALL"
        private const val ACTION_STOP = "com.purechord.app.action.STOP_CALL"
        private const val ACTION_SHOW_OVERLAY = "com.purechord.app.action.SHOW_OVERLAY"
        private const val ACTION_HIDE_OVERLAY = "com.purechord.app.action.HIDE_OVERLAY"
        private const val EXTRA_STATUS = "extra_status"
        private const val EXTRA_VIDEO = "extra_video"

        fun start(context: Context, status: String, includeCamera: Boolean) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_STATUS, status)
                putExtra(EXTRA_VIDEO, includeCamera)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun showOverlay(context: Context) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_SHOW_OVERLAY
            }
            try {
                context.startService(intent)
            } catch (_: Throwable) {
                try {
                    ContextCompat.startForegroundService(context, intent)
                } catch (_: Throwable) {
                }
            }
        }

        fun hideOverlay(context: Context) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_HIDE_OVERLAY
            }
            try {
                context.startService(intent)
            } catch (_: Throwable) {
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Throwable) {
            }
        }
    }
}
