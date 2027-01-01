package com.example.sleep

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
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.TempoApplication

class SleepTrackingService : Service() {

    private val controller: SleepTrackerController
        get() = (application as TempoApplication).container.sleepTrackerController

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                controller.stopTracking()
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val hasMicPermission = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasMicPermission) {
                    controller.reportError(getString(R.string.sleep_permission_mic_missing))
                    stopSelf()
                    return START_NOT_STICKY
                }

                ensureNotificationChannel()
                val notification = buildNotification()

                try {
                    val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    } else {
                        0
                    }
                    ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
                } catch (e: SecurityException) {
                    controller.reportError("Foreground microphone service blocked by system: ${e.message ?: "permission required"}")
                    stopSelf()
                    return START_NOT_STICKY
                } catch (e: IllegalStateException) {
                    controller.reportError("Could not start foreground service: ${e.message ?: "background restriction"}")
                    stopSelf()
                    return START_NOT_STICKY
                }

                controller.startTracking(
                    includeMicrophone = true,
                    isForegroundService = true,
                )
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (controller.state.value.isTracking && controller.state.value.isForegroundServiceActive) {
            controller.stopTracking()
        }
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.sleep_service_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.sleep_service_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, SleepTrackingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.sleep_notif_title))
            .setContentText(getString(R.string.sleep_notif_text))
            .setContentIntent(openPending)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.sleep_notif_stop), stopPending)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "tempo_sleep_tracking_channel"
        const val NOTIFICATION_ID = 4102
        const val ACTION_START = "com.example.sleep.ACTION_START"
        const val ACTION_STOP = "com.example.sleep.ACTION_STOP"

        fun start(context: Context) {
            val intent = Intent(context, SleepTrackingService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, SleepTrackingService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
