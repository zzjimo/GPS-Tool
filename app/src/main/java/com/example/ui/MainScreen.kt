package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.ModeNight
import androidx.compose.material.icons.filled.Satellite
import androidx.compose.material.icons.filled.Terminal
import com.example.BuildConfig
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ConnectedClientsCard
import com.example.ui.components.GpsFixCard
import com.example.ui.components.SatelliteSignalBars
import com.example.ui.components.SkyRadarView
import com.example.ui.components.TcpClientTesterCard
import com.example.ui.components.TcpLogTerminal
import com.example.ui.components.TcpServerControlCard
import com.example.ui.theme.SignalStrong
import com.example.ui.theme.SignalWeak
import com.example.util.AppLanguage
import com.example.util.AppStrings
import com.example.util.StringsEn
import com.example.util.StringsZh

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: GpsViewModel,
    hasLocationPermission: Boolean,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locationState by viewModel.locationState.collectAsStateWithLifecycle()
    val gnssSummary by viewModel.gnssSummary.collectAsStateWithLifecycle()
    val tcpServerInfo by viewModel.tcpServerInfo.collectAsStateWithLifecycle()
    val clientList by viewModel.clientList.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val portInput by viewModel.portInput.collectAsStateWithLifecycle()
    val satelliteFilter by viewModel.satelliteFilter.collectAsStateWithLifecycle()
    val isSimulationMode by viewModel.isSimulationMode.collectAsStateWithLifecycle()
    val isSimulatedSignalLost by viewModel.isSimulatedSignalLost.collectAsStateWithLifecycle()
    val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()

    val isTestClientConnected by viewModel.isTestClientConnected.collectAsStateWithLifecycle()
    val testClientResponses by viewModel.testClientResponses.collectAsStateWithLifecycle()
    val isKeepScreenOn by viewModel.isKeepScreenOn.collectAsStateWithLifecycle()

    val strings: AppStrings = if (appLanguage == AppLanguage.ZH) StringsZh else StringsEn
    var showRadarMap by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "${strings.appTitle} v${BuildConfig.BUILD_TIME}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (locationState.isFixed) SignalStrong else SignalWeak)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (locationState.isFixed) strings.gpsFixed else strings.gpsSearching,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (locationState.isFixed) SignalStrong else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "•  ${if (tcpServerInfo.isRunning) "${strings.tcpRunning}:${tcpServerInfo.port}" else strings.tcpStopped}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (tcpServerInfo.isRunning) SignalStrong else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                },
                actions = {
                    // Keep Screen On (防休眠常亮) Button
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isKeepScreenOn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clickable { viewModel.toggleKeepScreenOn() }
                            .testTag("keep_screen_on_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = if (isKeepScreenOn) Icons.Default.LightMode else Icons.Default.ModeNight,
                                contentDescription = strings.keepScreenOn,
                                modifier = Modifier.size(14.dp),
                                tint = if (isKeepScreenOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = strings.keepScreenOn,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = if (isKeepScreenOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }

                    // Language Switcher Button (中文 / English)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clickable { viewModel.toggleLanguage() }
                            .testTag("language_toggle_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = "Switch Language",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (appLanguage == AppLanguage.ZH) "中 / EN" else "EN / 中",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { viewModel.selectTab(0) },
                    icon = { Icon(Icons.Default.Dashboard, contentDescription = strings.tabDashboard) },
                    label = { Text(strings.tabDashboard) },
                    modifier = Modifier.testTag("tab_dashboard")
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { viewModel.selectTab(1) },
                    icon = { Icon(Icons.Default.Satellite, contentDescription = strings.tabSatellites) },
                    label = { Text("${strings.tabSatellites} (${gnssSummary.satellitesInView})") },
                    modifier = Modifier.testTag("tab_satellites")
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { viewModel.selectTab(2) },
                    icon = { Icon(Icons.Default.Dns, contentDescription = strings.tabServer) },
                    label = { Text("${strings.tabServer} (${clientList.size})") },
                    modifier = Modifier.testTag("tab_server")
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { viewModel.selectTab(3) },
                    icon = { Icon(Icons.Default.Terminal, contentDescription = strings.tabTerminal) },
                    label = { Text(strings.tabTerminal) },
                    modifier = Modifier.testTag("tab_terminal")
                )
            }
        },
        modifier = modifier.fillMaxSize()
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Permission Banner if location permission is not granted and not in simulation
            if (!hasLocationPermission && !isSimulationMode) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.locationPermissionRequired,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = strings.locationPermissionDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        FilterChip(
                            selected = false,
                            onClick = onRequestPermission,
                            label = { Text(strings.grantPermission) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        )
                    }
                }
            }

            // Tab Content
            when (selectedTab) {
                0 -> DashboardTab(
                    locationState = locationState,
                    gnssSummary = gnssSummary,
                    tcpServerInfo = tcpServerInfo,
                    portInput = portInput,
                    onPortChange = viewModel::setPortInput,
                    onStartServer = viewModel::startServer,
                    onStopServer = viewModel::stopServer,
                    onNavigateToSats = { viewModel.selectTab(1) },
                    isSimulationMode = isSimulationMode,
                    isSimulatedSignalLost = isSimulatedSignalLost,
                    onToggleSimulationMode = { viewModel.setSimulationMode(it) },
                    onToggleSimulatedLoss = viewModel::toggleSimulatedSignalLoss,
                    onClearFix = viewModel::clearFix,
                    strings = strings
                )
                1 -> SatellitesTab(
                    gnssSummary = gnssSummary,
                    selectedFilter = satelliteFilter,
                    onFilterSelected = viewModel::setSatelliteFilter,
                    showRadarMap = showRadarMap,
                    onToggleRadar = { showRadarMap = !showRadarMap },
                    strings = strings
                )
                2 -> TcpServerTab(
                    serverInfo = tcpServerInfo,
                    clients = clientList,
                    logs = logs,
                    portInput = portInput,
                    onPortChange = viewModel::setPortInput,
                    onStartServer = viewModel::startServer,
                    onStopServer = viewModel::stopServer,
                    onDisconnectClient = viewModel::disconnectClient,
                    onClearLogs = viewModel::clearLogs,
                    strings = strings
                )
                3 -> TerminalTab(
                    isConnected = isTestClientConnected,
                    responses = testClientResponses,
                    onConnect = { viewModel.connectTestClient() },
                    onDisconnect = { viewModel.disconnectTestClient() },
                    onSendCommand = viewModel::sendTestCommand,
                    onClear = viewModel::clearTestMessages,
                    strings = strings
                )
            }
        }
    }
}

@Composable
private fun DashboardTab(
    locationState: com.example.model.GpsLocationState,
    gnssSummary: com.example.model.GnssSummary,
    tcpServerInfo: com.example.model.TcpServerInfo,
    portInput: String,
    onPortChange: (String) -> Unit,
    onStartServer: () -> Unit,
    onStopServer: () -> Unit,
    onNavigateToSats: () -> Unit,
    isSimulationMode: Boolean,
    isSimulatedSignalLost: Boolean,
    onToggleSimulationMode: (Boolean) -> Unit,
    onToggleSimulatedLoss: () -> Unit,
    onClearFix: () -> Unit,
    strings: AppStrings
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // GPS Hero Status Card
        GpsFixCard(
            location = locationState,
            satellitesInView = gnssSummary.satellitesInView,
            satellitesUsed = gnssSummary.satellitesUsedInFix,
            onClearFix = onClearFix,
            strings = strings
        )

        // TCP Server Status & Control
        TcpServerControlCard(
            serverInfo = tcpServerInfo,
            portInput = portInput,
            onPortChange = onPortChange,
            onStartServer = onStartServer,
            onStopServer = onStopServer,
            strings = strings
        )

        // Satellite Signal Highlights
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.topSatsTitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                    FilterChip(
                        selected = false,
                        onClick = onNavigateToSats,
                        label = { Text("${strings.viewAllSats} (${gnssSummary.satellitesInView})") }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                val topSats = gnssSummary.satellites.take(4)
                if (topSats.isEmpty()) {
                    Text(
                        text = strings.noSignalsReceived,
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        topSats.forEach { sat ->
                            com.example.ui.components.SatelliteItemCard(
                                satellite = sat,
                                strings = strings
                            )
                        }
                    }
                }
            }
        }

        // 4. Simulation Mode Switch & Signal Test (At the very bottom of Dashboard)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.simMode,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isSimulationMode) "GNSS 仿真运行中 (模拟卫星与定位)" else "开启仿真模式以在室内模拟测试卫星数据",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }

                    Switch(
                        checked = isSimulationMode,
                        onCheckedChange = onToggleSimulationMode,
                        modifier = Modifier.testTag("simulation_switch")
                    )
                }

                if (isSimulationMode) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSimulatedSignalLost) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isSimulatedSignalLost) strings.fixLostStatus + " (TTFF已清空)" else "卫星信号锁定正常",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSimulatedSignalLost) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
                                )
                            )

                            FilterChip(
                                selected = isSimulatedSignalLost,
                                onClick = onToggleSimulatedLoss,
                                label = {
                                    Text(if (isSimulatedSignalLost) strings.restoreSignal else strings.simulateLoss)
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    selectedContainerColor = MaterialTheme.colorScheme.error,
                                    selectedLabelColor = MaterialTheme.colorScheme.onError
                                ),
                                modifier = Modifier.testTag("signal_loss_toggle_button")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SatellitesTab(
    gnssSummary: com.example.model.GnssSummary,
    selectedFilter: String,
    onFilterSelected: (String) -> Unit,
    showRadarMap: Boolean,
    onToggleRadar: () -> Unit,
    strings: AppStrings
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Toggle between Radar Sky View and List
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.satsTitle,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )

            FilterChip(
                selected = showRadarMap,
                onClick = onToggleRadar,
                label = { Text(if (showRadarMap) strings.hideSkyRadar else strings.showSkyRadar) }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (showRadarMap) {
            SkyRadarView(satellites = gnssSummary.satellites, strings = strings)
            Spacer(modifier = Modifier.height(12.dp))
        }

        SatelliteSignalBars(
            gnssSummary = gnssSummary,
            selectedFilter = selectedFilter,
            onFilterSelected = onFilterSelected,
            strings = strings,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TcpServerTab(
    serverInfo: com.example.model.TcpServerInfo,
    clients: List<com.example.model.TcpClientInfo>,
    logs: List<com.example.model.TcpLogMessage>,
    portInput: String,
    onPortChange: (String) -> Unit,
    onStartServer: () -> Unit,
    onStopServer: () -> Unit,
    onDisconnectClient: (String) -> Unit,
    onClearLogs: () -> Unit,
    strings: AppStrings
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TcpServerControlCard(
            serverInfo = serverInfo,
            portInput = portInput,
            onPortChange = onPortChange,
            onStartServer = onStartServer,
            onStopServer = onStopServer,
            strings = strings
        )

        ConnectedClientsCard(
            clients = clients,
            onDisconnectClient = onDisconnectClient,
            strings = strings
        )

        TcpLogTerminal(
            logs = logs,
            onClearLogs = onClearLogs,
            strings = strings
        )
    }
}

@Composable
private fun TerminalTab(
    isConnected: Boolean,
    responses: List<String>,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSendCommand: (String) -> Unit,
    onClear: () -> Unit,
    strings: AppStrings
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TcpClientTesterCard(
            isConnected = isConnected,
            responses = responses,
            onConnect = onConnect,
            onDisconnect = onDisconnect,
            onSendCommand = onSendCommand,
            onClear = onClear,
            strings = strings
        )
    }
}
