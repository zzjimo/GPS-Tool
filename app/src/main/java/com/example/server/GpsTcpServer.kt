package com.example.server

import com.example.model.GnssSummary
import com.example.model.GpsLocationState
import com.example.model.LogLevel
import com.example.model.TcpClientInfo
import com.example.model.TcpLogMessage
import com.example.model.TcpServerInfo
import com.example.util.JsonFormatter
import com.example.util.NetworkUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class GpsTcpServer(
    private val locationProvider: () -> GpsLocationState,
    private val gnssProvider: () -> GnssSummary,
    private val onClearFixRequested: (() -> Unit)? = null
) {
    private val serverScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private val clientCounter = AtomicInteger(0)
    private val totalConnections = AtomicLong(0)
    private val bytesSentCounter = AtomicLong(0)
    private val bytesReceivedCounter = AtomicLong(0)

    private val activeClientsMap = ConcurrentHashMap<String, ConnectedClient>()

    private val _serverInfo = MutableStateFlow(TcpServerInfo())
    val serverInfo: StateFlow<TcpServerInfo> = _serverInfo.asStateFlow()

    private val _clientsList = MutableStateFlow<List<TcpClientInfo>>(emptyList())
    val clientsList: StateFlow<List<TcpClientInfo>> = _clientsList.asStateFlow()

    private val _logs = MutableStateFlow<List<TcpLogMessage>>(emptyList())
    val logs: StateFlow<List<TcpLogMessage>> = _logs.asStateFlow()

    fun startServer(port: Int) {
        if (_serverInfo.value.isRunning) {
            log(LogLevel.WARNING, "SERVER", "Server already running on port ${_serverInfo.value.port}")
            return
        }

        serverScope.launch {
            try {
                val socket = ServerSocket(port)
                serverSocket = socket
                val ipList = NetworkUtils.getLocalIpAddresses()

                _serverInfo.value = _serverInfo.value.copy(
                    isRunning = true,
                    port = port,
                    hostAddresses = ipList,
                    activeClientsCount = 0
                )

                log(LogLevel.SUCCESS, "SERVER", "TCP Server listening on port $port (Query-Only Mode, IPs: ${ipList.joinToString(", ")})")

                // Accept incoming connections
                acceptConnections(socket)

            } catch (e: Exception) {
                log(LogLevel.ERROR, "SERVER", "Failed to start server on port $port: ${e.message}")
                stopServer()
            }
        }
    }

    private fun acceptConnections(socket: ServerSocket) {
        acceptJob = serverScope.launch {
            while (isActive && !socket.isClosed) {
                try {
                    val clientSocket = socket.accept()
                    val clientId = "Client-${clientCounter.incrementAndGet()}"
                    val remoteAddr = "${clientSocket.inetAddress.hostAddress}:${clientSocket.port}"
                    val now = System.currentTimeMillis()

                    log(LogLevel.INFO, "CONNECT", "$clientId connected from $remoteAddr")
                    totalConnections.incrementAndGet()

                    val client = ConnectedClient(
                        id = clientId,
                        socket = clientSocket,
                        remoteAddress = remoteAddr,
                        connectedAtMillis = now,
                        isStreaming = false
                    )

                    activeClientsMap[clientId] = client
                    updateClientsList()

                    // Launch per-client reader coroutine
                    serverScope.launch {
                        handleClient(client)
                    }

                } catch (e: SocketException) {
                    // Server socket closed, normal shutdown
                    break
                } catch (e: Exception) {
                    if (isActive) {
                        log(LogLevel.ERROR, "SERVER", "Error accepting client: ${e.message}")
                    }
                }
            }
        }
    }

    private suspend fun handleClient(client: ConnectedClient) = withContext(Dispatchers.IO) {
        try {
            val reader = BufferedReader(InputStreamReader(client.socket.getInputStream()))
            val writer = PrintWriter(client.socket.getOutputStream(), true)
            client.writer = writer

            // Send Welcome Header
            val welcome = buildString {
                appendLine("=== GPS TCP TELEMETRY SERVER (QUERY-ONLY MODE) ===")
                appendLine("Connected client ID: ${client.id}")
                appendLine("Auto-streaming is disabled. Server responds only to client queries.")
                appendLine("Send HELP to list all categorized query commands.")
                appendLine("==================================================")
            }
            sendToClient(client, welcome)

            // Read commands line by line
            var line: String? = null
            while (client.socket.isConnected && !client.socket.isClosed) {
                line = reader.readLine() ?: break
                val trimmed = line.trim()
                if (trimmed.isEmpty()) continue

                bytesReceivedCounter.addAndGet(trimmed.length.toLong())
                client.lastCommand = trimmed
                updateClientsList()

                log(LogLevel.DATA, "RECV [${client.id}]", trimmed)
                processCommand(client, trimmed)
            }
        } catch (e: Exception) {
            log(LogLevel.INFO, "DISCONNECT", "${client.id} connection closed: ${e.message ?: "closed"}")
        } finally {
            disconnectClientInternal(client.id)
        }
    }

    private fun processCommand(client: ConnectedClient, command: String) {
        val upper = command.uppercase()
        when {
            // Fix Status
            upper in listOf("GET_FIX_STATUS", "FIX_STATUS", "STATUS", "IS_FIXED") -> {
                val json = JsonFormatter.buildFixStatusJson(locationProvider(), pretty = false)
                sendToClient(client, json)
            }

            // Fix Time & TTFF
            upper in listOf("GET_FIX_TIME", "FIX_TIME", "TIME", "TTFF") -> {
                val json = JsonFormatter.buildFixTimeJson(locationProvider(), pretty = false)
                sendToClient(client, json)
            }

            // Accuracy & Altitude
            upper in listOf("GET_ACCURACY", "ACCURACY", "ACC") -> {
                val json = JsonFormatter.buildAccuracyJson(locationProvider(), pretty = false)
                sendToClient(client, json)
            }

            // Full GPS Location
            upper in listOf("GET_GPS", "GPS", "LOC", "LOCATION") -> {
                val json = JsonFormatter.buildGpsLocationJson(locationProvider(), pretty = false)
                sendToClient(client, json)
            }

            // GPS Constellation C/N0
            upper in listOf("GET_CN0_GPS", "CN0_GPS", "GPS_CN0", "GPS_SATS") -> {
                val json = JsonFormatter.buildConstellationCn0Json(gnssProvider(), "GPS", pretty = false)
                sendToClient(client, json)
            }

            // BeiDou Constellation C/N0
            upper in listOf("GET_CN0_BEIDOU", "CN0_BEIDOU", "CN0_BDS", "BEIDOU_CN0", "BDS_CN0", "BEIDOU") -> {
                val json = JsonFormatter.buildConstellationCn0Json(gnssProvider(), "BeiDou", pretty = false)
                sendToClient(client, json)
            }

            // GLONASS Constellation C/N0
            upper in listOf("GET_CN0_GLONASS", "CN0_GLONASS", "GLONASS_CN0", "GLONASS", "GLO_CN0") -> {
                val json = JsonFormatter.buildConstellationCn0Json(gnssProvider(), "GLONASS", pretty = false)
                sendToClient(client, json)
            }

            // Galileo Constellation C/N0
            upper in listOf("GET_CN0_GALILEO", "CN0_GALILEO", "GALILEO_CN0", "GALILEO", "GAL_CN0") -> {
                val json = JsonFormatter.buildConstellationCn0Json(gnssProvider(), "Galileo", pretty = false)
                sendToClient(client, json)
            }

            // All Satellites C/N0
            upper in listOf("GET_SATS", "SATS", "CN0_ALL", "ALL_CN0", "SATELLITES") -> {
                val json = JsonFormatter.buildSatellitesJson(gnssProvider(), pretty = false)
                sendToClient(client, json)
            }

            // Full Telemetry
            upper in listOf("GET_ALL", "ALL") -> {
                val json = JsonFormatter.buildFullTelemetryJson(locationProvider(), gnssProvider(), pretty = false)
                sendToClient(client, json)
            }

            // Clear Fix & Recalculate TTFF
            upper in listOf("CLEAR_FIX", "RESET_FIX", "CLEAR") -> {
                onClearFixRequested?.invoke()
                val json = JsonFormatter.buildClearFixJson("GPS fix cleared. Searching for satellites and recalculating TTFF upon new lock.")
                sendToClient(client, json)
                log(LogLevel.WARNING, "FIX", "${client.id} sent CLEAR_FIX. Fix cleared and TTFF search reset.")
            }

            upper == "PING" -> {
                sendToClient(client, "PONG")
            }

            upper in listOf("HELP", "?") -> {
                sendToClient(client, JsonFormatter.buildHelpText())
            }

            upper in listOf("EXIT", "QUIT") -> {
                sendToClient(client, "BYE")
                disconnectClientInternal(client.id)
            }

            else -> {
                sendToClient(client, "ERROR: Unknown command '$command'. Send HELP for categorized query list.")
            }
        }
    }

    private fun sendToClient(client: ConnectedClient, text: String) {
        try {
            val writer = client.writer
            if (writer != null && client.socket.isConnected && !client.socket.isClosed) {
                writer.println(text)
                bytesSentCounter.addAndGet((text.length + 1).toLong())
                updateServerInfo()
            }
        } catch (e: Exception) {
            log(LogLevel.WARNING, "SEND", "Failed to send to ${client.id}: ${e.message}")
        }
    }

    fun stopServer() {
        try {
            acceptJob?.cancel()
            acceptJob = null

            for (client in activeClientsMap.values) {
                try {
                    client.writer?.println("SERVER_SHUTDOWN")
                    client.socket.close()
                } catch (_: Exception) {}
            }
            activeClientsMap.clear()
            updateClientsList()

            serverSocket?.close()
            serverSocket = null

            _serverInfo.value = _serverInfo.value.copy(
                isRunning = false,
                activeClientsCount = 0
            )

            log(LogLevel.INFO, "SERVER", "TCP Server stopped")
        } catch (e: Exception) {
            log(LogLevel.ERROR, "SERVER", "Error stopping server: ${e.message}")
        }
    }

    fun disconnectClient(clientId: String) {
        disconnectClientInternal(clientId)
    }

    private fun disconnectClientInternal(clientId: String) {
        val client = activeClientsMap.remove(clientId)
        if (client != null) {
            try {
                client.socket.close()
            } catch (_: Exception) {}
            log(LogLevel.INFO, "DISCONNECT", "$clientId disconnected")
            updateClientsList()
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    private fun updateClientsList() {
        val list = activeClientsMap.values.map {
            TcpClientInfo(
                id = it.id,
                remoteAddress = it.remoteAddress,
                connectedAtMillis = it.connectedAtMillis,
                isStreaming = false,
                lastCommand = it.lastCommand
            )
        }.sortedByDescending { it.connectedAtMillis }

        _clientsList.value = list
        updateServerInfo()
    }

    private fun updateServerInfo() {
        _serverInfo.value = _serverInfo.value.copy(
            activeClientsCount = activeClientsMap.size,
            totalConnectionsServed = totalConnections.get(),
            bytesSent = bytesSentCounter.get(),
            bytesReceived = bytesReceivedCounter.get()
        )
    }

    private fun log(level: LogLevel, tag: String, message: String) {
        val newLog = TcpLogMessage(
            timestamp = System.currentTimeMillis(),
            level = level,
            tag = tag,
            message = message
        )
        val current = _logs.value
        _logs.value = if (current.size > 200) {
            current.drop(1) + newLog
        } else {
            current + newLog
        }
    }

    private data class ConnectedClient(
        val id: String,
        val socket: Socket,
        val remoteAddress: String,
        val connectedAtMillis: Long,
        var isStreaming: Boolean = false,
        var lastCommand: String = "",
        var writer: PrintWriter? = null
    )
}
