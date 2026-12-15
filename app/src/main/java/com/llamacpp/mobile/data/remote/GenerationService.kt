package com.llamacpp.mobile.data.remote

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.llamacpp.mobile.LlamaApp
import com.llamacpp.mobile.MainActivity
import com.llamacpp.mobile.R

/**
 * Lightweight foreground service active ONLY while a response is streaming so
 * Android does not freeze the process or drop the TCP socket when the user
 * switches apps or locks the screen mid-generation.
 */
class GenerationService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_GENERATION -> {
                active = false
                (application as? LlamaApp)?.container?.requestStopGeneration()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
                return START_NOT_STICKY
            }

            else -> {
                val status = intent?.getStringExtra(EXTRA_STATUS) ?: "Generating response…"
                ensureChannel()
                val notification = buildNotification(status)
                val promoted = runCatching {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                    )
                }.isSuccess
                if (!promoted || !active) {
                    if (promoted) stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                foregroundRunning = true
                return START_NOT_STICKY
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        active = false
        foregroundRunning = false
        (application as? LlamaApp)?.container?.requestStopGeneration()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        foregroundRunning = false
        super.onDestroy()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Active generation",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps long model responses streaming in the background."
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(status: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, GenerationService::class.java).apply { action = ACTION_STOP_GENERATION },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(status)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "localchat_generation"
        private const val NOTIFICATION_ID = 4201
        private const val ACTION_START = "com.llamacpp.mobile.action.GEN_START"
        private const val ACTION_STOP_GENERATION = "com.llamacpp.mobile.action.GEN_ABORT"
        private const val EXTRA_STATUS = "status"

        @Volatile
        private var active: Boolean = false

        @Volatile
        private var foregroundRunning: Boolean = false

        fun start(context: Context, status: String = "Generating response…") {
            active = true
            runCatching {
                val intent = Intent(context, GenerationService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_STATUS, status)
                }
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            active = false
            // Only stopService immediately if startForeground() already ran; otherwise
            // onStartCommand() will promote and stop itself cleanly to avoid Android 12+
            // ForegroundServiceDidNotStartInTimeException.
            if (foregroundRunning) {
                runCatching {
                    context.stopService(Intent(context, GenerationService::class.java))
                }
            }
        }
    }
}
