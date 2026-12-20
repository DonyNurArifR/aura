package com.aura.app.live

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder

/** Keeps the process alive while a model download runs. LiveStore starts it when a download begins and stops it when none is active. */
class DownloadService : Service() {
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Model downloads", NotificationManager.IMPORTANCE_LOW),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("AURA is downloading a model")
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (intent?.action == ACTION_STOP) stopSelf()
        return START_NOT_STICKY
    }

    /** Android 15+ caps dataSync services; stop rather than be killed for it. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL = "model_downloads"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "com.aura.app.STOP_DOWNLOAD"

        fun start(context: Context) {
            context.startForegroundService(Intent(context, DownloadService::class.java))
        }

        /**
         * Sent as a command, not stopService: stopping a service before it has called startForeground crashes the app,
         * and a download can fail that fast. Commands arrive in order.
         */
        fun stop(context: Context) {
            runCatching { context.startService(Intent(context, DownloadService::class.java).setAction(ACTION_STOP)) }
        }
    }
}
