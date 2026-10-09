package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class GpsTcpServerService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var notificationUpdaterJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        GpsServerController.initialize(applicationContext)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START

        if (action == ACTION_STOP) {
            stopForegroundService()
            return START_NOT_STICKY
        }

        val port = intent?.getIntExtra(EXTRA_PORT, 8088) ?: 8088

        val initialNotification = buildNotification("Initializing GPS & TCP server on port $port...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            }
            startForeground(NOTIFICATION_ID, initialNotification, type)
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }

        // Start GPS listening
        GpsServerController.gpsManager.startListening()

        // Start TCP Server
        GpsServerController.tcpServer.startServer(port)

        // Start periodic notification update
        startNotificationUpdater()

        return START_STICKY
    }

    private fun startNotificationUpdater() {
        notificationUpdaterJob?.cancel()
        notificationUpdaterJob = serviceScope.launch {
            while (isActive) {
                delay(3000L)
                val serverInfo = GpsServerController.tcpServer.serverInfo.value
                val loc = GpsServerController.gpsManager.locationState.value
                val gnss = GpsServerController.gpsManager.gnssSummary.value

                val statusText = if (serverInfo.isRunning) {
                    val fixText = if (loc.isFixed) "Fixed (${gnss.satellitesUsedInFix}/${gnss.satellitesInView} Sats)" else "Searching"
                    "Port ${serverInfo.port} | Clients: ${serverInfo.activeClientsCount} | GPS: $fixText"
                } else {
                    "TCP Server Stopped"
                }

                val notification = buildNotification(statusText)
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.notify(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("GPS TCP Telemetry Server")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun stopForegroundService() {
        notificationUpdaterJob?.cancel()
        GpsServerController.tcpServer.stopServer()
        GpsServerController.gpsManager.stopListening()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "GPS TCP Server Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows active status of the GPS TCP Telemetry streaming service"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "gps_tcp_server_service_channel"
        const val NOTIFICATION_ID = 2001
        const val ACTION_START = "com.example.service.ACTION_START"
        const val ACTION_STOP = "com.example.service.ACTION_STOP"
        const val EXTRA_PORT = "com.example.service.EXTRA_PORT"
    }
}
