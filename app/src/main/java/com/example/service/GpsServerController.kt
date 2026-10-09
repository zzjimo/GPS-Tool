package com.example.service

import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.location.GpsManager
import com.example.server.GpsTcpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Central controller coordinating GPS Manager, TCP Server, and Foreground Service.
 */
object GpsServerController {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var initialized = false
    private lateinit var appContext: Context

    lateinit var gpsManager: GpsManager
        private set

    lateinit var tcpServer: GpsTcpServer
        private set

    fun initialize(context: Context) {
        if (initialized) return
        appContext = context.applicationContext

        gpsManager = GpsManager(appContext)
        tcpServer = GpsTcpServer(
            locationProvider = { gpsManager.locationState.value },
            gnssProvider = { gpsManager.gnssSummary.value },
            onClearFixRequested = { gpsManager.clearAgpsColdStart() }
        )

        initialized = true
    }

    fun startService(port: Int = 8088) {
        val intent = Intent(appContext, GpsTcpServerService::class.java).apply {
            action = GpsTcpServerService.ACTION_START
            putExtra(GpsTcpServerService.EXTRA_PORT, port)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.startForegroundService(intent)
        } else {
            appContext.startService(intent)
        }
    }

    fun stopService() {
        val intent = Intent(appContext, GpsTcpServerService::class.java).apply {
            action = GpsTcpServerService.ACTION_STOP
        }
        appContext.startService(intent)
    }
}
