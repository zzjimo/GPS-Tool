package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.GnssSummary
import com.example.model.GpsLocationState
import com.example.model.TcpClientInfo
import com.example.model.TcpLogMessage
import com.example.model.TcpServerInfo
import com.example.service.GpsServerController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.Socket

class GpsViewModel(application: Application) : AndroidViewModel(application) {

    init {
        GpsServerController.initialize(application)
    }

    val locationState: StateFlow<GpsLocationState> = GpsServerController.gpsManager.locationState
    val gnssSummary: StateFlow<GnssSummary> = GpsServerController.gpsManager.gnssSummary
    val isGpsActive: StateFlow<Boolean> = GpsServerController.gpsManager.isGpsActive
    val isSimulationMode: StateFlow<Boolean> = GpsServerController.gpsManager.isSimulationMode
    val isSimulatedSignalLost: StateFlow<Boolean> = GpsServerController.gpsManager.isSimulatedSignalLost

    val tcpServerInfo: StateFlow<TcpServerInfo> = GpsServerController.tcpServer.serverInfo
    val clientList: StateFlow<List<TcpClientInfo>> = GpsServerController.tcpServer.clientsList
    val logs: StateFlow<List<TcpLogMessage>> = GpsServerController.tcpServer.logs

    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    private val _portInput = MutableStateFlow("8088")
    val portInput: StateFlow<String> = _portInput.asStateFlow()

    private val _satelliteFilter = MutableStateFlow("ALL")
    val satelliteFilter: StateFlow<String> = _satelliteFilter.asStateFlow()

    private val _appLanguage = MutableStateFlow(com.example.util.AppLanguage.ZH)
    val appLanguage: StateFlow<com.example.util.AppLanguage> = _appLanguage.asStateFlow()

    private val _isKeepScreenOn = MutableStateFlow(true)
    val isKeepScreenOn: StateFlow<Boolean> = _isKeepScreenOn.asStateFlow()

    fun toggleKeepScreenOn() {
        _isKeepScreenOn.value = !_isKeepScreenOn.value
    }

    fun toggleLanguage() {
        _appLanguage.value = if (_appLanguage.value == com.example.util.AppLanguage.ZH) {
            com.example.util.AppLanguage.EN
        } else {
            com.example.util.AppLanguage.ZH
        }
    }

    fun setLanguage(language: com.example.util.AppLanguage) {
        _appLanguage.value = language
    }

    // --- In-App TCP Client Tester State ---
    private val _isTestClientConnected = MutableStateFlow(false)
    val isTestClientConnected: StateFlow<Boolean> = _isTestClientConnected.asStateFlow()

    private val _testClientResponses = MutableStateFlow<List<String>>(emptyList())
    val testClientResponses: StateFlow<List<String>> = _testClientResponses.asStateFlow()

    private var testSocket: Socket? = null
    private var testWriter: PrintWriter? = null
    private var testReaderJob: Job? = null

    fun selectTab(index: Int) {
        _selectedTab.value = index
    }

    fun setPortInput(value: String) {
        _portInput.value = value.filter { it.isDigit() }.take(5)
    }

    fun setSatelliteFilter(filter: String) {
        _satelliteFilter.value = filter
    }

    fun startServer() {
        val port = _portInput.value.toIntOrNull() ?: 8088
        GpsServerController.startService(port)
    }

    fun stopServer() {
        GpsServerController.stopService()
    }

    fun setSimulationMode(enabled: Boolean) {
        GpsServerController.gpsManager.setSimulationMode(enabled)
    }

    fun toggleSimulatedSignalLoss() {
        GpsServerController.gpsManager.toggleSimulatedSignalLoss()
    }

    fun startGps() {
        GpsServerController.gpsManager.startListening()
    }

    fun disconnectClient(clientId: String) {
        GpsServerController.tcpServer.disconnectClient(clientId)
    }

    fun clearLogs() {
        GpsServerController.tcpServer.clearLogs()
    }

    fun clearFix() {
        GpsServerController.gpsManager.clearAgpsColdStart()
    }

    // --- Built-in TCP Client Tester Actions ---

    fun connectTestClient(port: Int = _portInput.value.toIntOrNull() ?: 8088) {
        if (_isTestClientConnected.value) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                addTestClientMessage("Connecting to 127.0.0.1:$port...")
                val socket = Socket("127.0.0.1", port)
                testSocket = socket
                testWriter = PrintWriter(socket.getOutputStream(), true)
                _isTestClientConnected.value = true
                addTestClientMessage(" Connected to local TCP Server!")

                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                testReaderJob = launch {
                    while (isActive && socket.isConnected && !socket.isClosed) {
                        try {
                            val line = reader.readLine() ?: break
                            addTestClientMessage("< $line")
                        } catch (_: Exception) {
                            break
                        }
                    }
                    withContext(Dispatchers.Main) {
                        disconnectTestClient()
                    }
                }
            } catch (e: Exception) {
                addTestClientMessage(" Connection failed: ${e.message}")
                _isTestClientConnected.value = false
            }
        }
    }

    fun sendTestCommand(command: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (testSocket == null || testSocket?.isClosed == true) {
                    addTestClientMessage("⚠️ Not connected. Please connect first.")
                    return@launch
                }
                addTestClientMessage("> $command")
                testWriter?.println(command)
                testWriter?.flush()
            } catch (e: Exception) {
                addTestClientMessage("❌ Send error: ${e.message}")
            }
        }
    }

    fun disconnectTestClient() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                testReaderJob?.cancel()
                testReaderJob = null
                testWriter?.println("EXIT")
                testWriter?.flush()
                testSocket?.close()
            } catch (_: Exception) {}
            testSocket = null
            testWriter = null
            _isTestClientConnected.value = false
            addTestClientMessage("Disconnected from TCP Server")
        }
    }

    fun clearTestMessages() {
        _testClientResponses.value = emptyList()
    }

    private fun addTestClientMessage(msg: String) {
        val current = _testClientResponses.value
        val updated = if (current.size >= 100) current.drop(20) + msg else current + msg
        _testClientResponses.value = updated
    }

    override fun onCleared() {
        super.onCleared()
        disconnectTestClient()
    }
}
