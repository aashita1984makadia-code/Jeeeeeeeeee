package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.components.JeelSubScreenTopBar
import com.example.ui.navigation.JeelRoute
import com.example.ui.screens.BluetoothSettingsScreen
import com.example.ui.screens.ControllerScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DeviceManagementScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.DiscoveryScreen
import com.example.ui.screens.ManageHubScreen
import com.example.ui.screens.QrPairingScreen
import com.example.ui.screens.ReceiverScreen
import com.example.ui.screens.WifiSettingsScreen
import com.example.ui.theme.JeelWirelessTheme
import com.example.viewmodel.JeelViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JeelWirelessApp()
        }
    }
}

private data class TopNavItem(
    val route: JeelRoute,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun JeelWirelessApp(viewModel: JeelViewModel = viewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val discoveredDevices by viewModel.discoveredDevices.collectAsStateWithLifecycle()
    val isDiscovering by viewModel.isDiscovering.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val broadcastMode by viewModel.broadcastMode.collectAsStateWithLifecycle()
    val receiverState by viewModel.receiverState.collectAsStateWithLifecycle()
    val pairedDevices by viewModel.pairedDevices.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val shortcuts by viewModel.shortcuts.collectAsStateWithLifecycle()
    val customLayouts by viewModel.customLayouts.collectAsStateWithLifecycle()
    val diagnosticsLogs by viewModel.diagnosticsLogs.collectAsStateWithLifecycle()
    val accessibilityEnabled by viewModel.accessibilityEnabled.collectAsStateWithLifecycle()
    val imeEnabled by viewModel.imeEnabled.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val diagnosticProbeResult by viewModel.diagnosticProbeResult.collectAsStateWithLifecycle()
    val pendingClipboard by viewModel.pendingClipboard.collectAsStateWithLifecycle()

    val btSupported by viewModel.bluetoothManager.isSupported.collectAsStateWithLifecycle()
    val btEnabled by viewModel.bluetoothManager.isEnabled.collectAsStateWithLifecycle()
    val btScanning by viewModel.bluetoothManager.isScanning.collectAsStateWithLifecycle()
    val bondedBt by viewModel.bluetoothManager.bondedDevices.collectAsStateWithLifecycle()
    val discoveredBt by viewModel.bluetoothManager.discoveredDevices.collectAsStateWithLifecycle()
    val hidStatus by viewModel.bluetoothManager.hidStatus.collectAsStateWithLifecycle()
    val hidHost by viewModel.bluetoothManager.hidHostConnected.collectAsStateWithLifecycle()
    val activeRfcomm by viewModel.bluetoothManager.activeRfcommDevice.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val topNavItems = remember {
        listOf(
            TopNavItem(JeelRoute.Dashboard, "Deck", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
            TopNavItem(JeelRoute.Discovery, "Discover", Icons.Filled.Radar, Icons.Outlined.Radar, "nav_discovery"),
            TopNavItem(JeelRoute.Controller("KEYBOARD"), "Control", Icons.Filled.Gamepad, Icons.Outlined.Gamepad, "nav_controller"),
            TopNavItem(JeelRoute.Receiver, "Receiver", Icons.Filled.CellTower, Icons.Outlined.CellTower, "nav_receiver"),
            TopNavItem(JeelRoute.ManageHub, "Manage", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_manage")
        )
    }

    val isTopLevel = currentDestination == null ||
        currentDestination.hasRoute<JeelRoute.Dashboard>() ||
        currentDestination.hasRoute<JeelRoute.Discovery>() ||
        currentDestination.hasRoute<JeelRoute.Controller>() ||
        currentDestination.hasRoute<JeelRoute.Receiver>() ||
        currentDestination.hasRoute<JeelRoute.ManageHub>()

    fun navigateTopLevel(route: JeelRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    JeelWirelessTheme(themeMode = settings.themeMode) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 700.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    if (!isTopLevel) {
                        val title = when {
                            currentDestination?.hasRoute<JeelRoute.QrPairing>() == true -> "QR Device Pairing"
                            currentDestination?.hasRoute<JeelRoute.BluetoothSettings>() == true -> "Bluetooth & HID"
                            currentDestination?.hasRoute<JeelRoute.WifiSettings>() == true -> "Wi-Fi, Relay & Theme"
                            currentDestination?.hasRoute<JeelRoute.DeviceManagement>() == true -> "Device Management"
                            currentDestination?.hasRoute<JeelRoute.Diagnostics>() == true -> "Connection Diagnostics"
                            else -> "JEEL Wireless"
                        }
                        JeelSubScreenTopBar(
                            title = title,
                            subtitle = "JEEL WIRELESS PC • Universal Device Control",
                            onBack = { navController.popBackStack() }
                        )
                    }
                },
                bottomBar = {
                    if (isTopLevel && !useRail) {
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            topNavItems.forEach { item ->
                                val selected = when (item.route) {
                                    is JeelRoute.Dashboard -> currentDestination?.hasRoute<JeelRoute.Dashboard>() == true
                                    is JeelRoute.Discovery -> currentDestination?.hasRoute<JeelRoute.Discovery>() == true
                                    is JeelRoute.Controller -> currentDestination?.hasRoute<JeelRoute.Controller>() == true
                                    is JeelRoute.Receiver -> currentDestination?.hasRoute<JeelRoute.Receiver>() == true
                                    is JeelRoute.ManageHub -> currentDestination?.hasRoute<JeelRoute.ManageHub>() == true
                                    else -> false
                                }
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(item.route) },
                                    modifier = Modifier.testTag(item.testTag),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = item.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isTopLevel && useRail) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            topNavItems.forEach { item ->
                                val selected = when (item.route) {
                                    is JeelRoute.Dashboard -> currentDestination?.hasRoute<JeelRoute.Dashboard>() == true
                                    is JeelRoute.Discovery -> currentDestination?.hasRoute<JeelRoute.Discovery>() == true
                                    is JeelRoute.Controller -> currentDestination?.hasRoute<JeelRoute.Controller>() == true
                                    is JeelRoute.Receiver -> currentDestination?.hasRoute<JeelRoute.Receiver>() == true
                                    is JeelRoute.ManageHub -> currentDestination?.hasRoute<JeelRoute.ManageHub>() == true
                                    else -> false
                                }
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label) }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = JeelRoute.Dashboard,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 920.dp)
                        ) {
                            composable<JeelRoute.Dashboard> {
                                DashboardScreen(
                                    settings = settings,
                                    telemetry = telemetry,
                                    sessions = sessions,
                                    receiverState = receiverState,
                                    savedDevices = pairedDevices,
                                    onOpenDiscovery = { navigateTopLevel(JeelRoute.Discovery) },
                                    onOpenControllerTab = { tab ->
                                        navController.navigate(JeelRoute.Controller(tab))
                                    },
                                    onOpenReceiver = { navigateTopLevel(JeelRoute.Receiver) },
                                    onOpenQrPairing = { navController.navigate(JeelRoute.QrPairing) },
                                    onOpenBluetooth = { navController.navigate(JeelRoute.BluetoothSettings) },
                                    onOpenWifi = { navController.navigate(JeelRoute.WifiSettings) },
                                    onOpenDiagnostics = { navController.navigate(JeelRoute.Diagnostics) },
                                    onOpenDeviceManagement = { navController.navigate(JeelRoute.DeviceManagement) },
                                    onSelectSessionAndControl = { sid ->
                                        viewModel.setActiveSession(sid)
                                        navController.navigate(JeelRoute.Controller("KEYBOARD"))
                                    },
                                    onDisconnectSession = { viewModel.disconnectSession(it) },
                                    onReconnectSaved = { viewModel.reconnectSaved(it) }
                                )
                            }

                            composable<JeelRoute.Discovery> {
                                DiscoveryScreen(
                                    settings = settings,
                                    discoveredDevices = discoveredDevices,
                                    isDiscovering = isDiscovering,
                                    onStartDiscovery = { viewModel.startDiscovery() },
                                    onStopDiscovery = { viewModel.stopDiscovery() },
                                    onConnectDiscovered = { dev, pin -> viewModel.connectToDiscovered(dev, pin) },
                                    onConnectManual = { name, cat, host, port, pin, wss ->
                                        viewModel.connectManual(name, cat, host, port, pin, wss)
                                    },
                                    onConnectRelay = { name, cat, url, room, pin ->
                                        viewModel.connectRelay(name, cat, url, room, pin)
                                    },
                                    onOpenQrPairing = { navController.navigate(JeelRoute.QrPairing) }
                                )
                            }

                            composable<JeelRoute.Controller> { entry ->
                                val route = entry.toRoute<JeelRoute.Controller>()
                                ControllerScreen(
                                    initialTab = route.initialTab,
                                    settings = settings,
                                    sessions = sessions,
                                    activeSessionId = activeSessionId,
                                    broadcastMode = broadcastMode,
                                    shortcuts = shortcuts,
                                    customLayouts = customLayouts,
                                    onSelectSession = { viewModel.setActiveSession(it) },
                                    onToggleBroadcastMode = { viewModel.toggleBroadcastMode(it) },
                                    onToggleSessionBroadcast = { viewModel.toggleSessionBroadcast(it) },
                                    onOpenDiscovery = { navigateTopLevel(JeelRoute.Discovery) },
                                    onSelectKeyboardPreset = { viewModel.updateKeyboardPreset(it) },
                                    onSendKey = { code, mods -> viewModel.sendKey(code, mods) },
                                    onSendText = { viewModel.sendText(it) },
                                    onSendShortcut = { mods, code -> viewModel.sendShortcut(mods, code) },
                                    onSendClipboard = { viewModel.sendClipboardToTarget(it) },
                                    onMouseMove = { dx, dy -> viewModel.sendMouseMove(dx, dy) },
                                    onMouseClick = { btn, dbl -> viewModel.sendMouseClick(btn, dbl) },
                                    onMouseScroll = { sx, sy -> viewModel.sendMouseScroll(sx, sy) },
                                    onMouseDrag = { dx, dy -> viewModel.sendMouseDrag(dx, dy) },
                                    onUpdateMouseSettings = { s, sc, nat, tap ->
                                        viewModel.updateMouseSettings(s, sc, nat, tap)
                                    },
                                    onTvAction = { viewModel.sendTvRemote(it) },
                                    onAddShortcut = { l, m, k, d -> viewModel.addShortcut(l, m, k, d) },
                                    onDeleteShortcut = { viewModel.deleteShortcut(it) },
                                    onAddCustomLayout = { n, k -> viewModel.addCustomLayout(n, k) }
                                )
                            }

                            composable<JeelRoute.Receiver> {
                                ReceiverScreen(
                                    settings = settings,
                                    telemetry = telemetry,
                                    receiverState = receiverState,
                                    pairingPayload = viewModel.buildMyPairingPayload(),
                                    accessibilityEnabled = accessibilityEnabled,
                                    imeEnabled = imeEnabled,
                                    onStartReceiver = { viewModel.startReceiverService() },
                                    onStopReceiver = { viewModel.stopReceiverService() },
                                    onRegeneratePin = { viewModel.regeneratePin() },
                                    onConnectRelayReceiver = { viewModel.connectReceiverToRelay() },
                                    onApproveController = { viewModel.approveIncomingController(it) },
                                    onRejectController = { viewModel.rejectIncomingController(it) },
                                    onDisconnectAll = { viewModel.disconnectAllIncoming() },
                                    onPushClipboard = { viewModel.pushReceiverClipboard() }
                                )
                            }

                            composable<JeelRoute.ManageHub> {
                                ManageHubScreen(
                                    settings = settings,
                                    savedCount = pairedDevices.size,
                                    onUpdateTheme = { viewModel.updateThemeMode(it) },
                                    onOpenQrPairing = { navController.navigate(JeelRoute.QrPairing) },
                                    onOpenBluetooth = { navController.navigate(JeelRoute.BluetoothSettings) },
                                    onOpenWifi = { navController.navigate(JeelRoute.WifiSettings) },
                                    onOpenDeviceManagement = { navController.navigate(JeelRoute.DeviceManagement) },
                                    onOpenDiagnostics = { navController.navigate(JeelRoute.Diagnostics) }
                                )
                            }

                            composable<JeelRoute.QrPairing> {
                                QrPairingScreen(
                                    myPairingPayload = viewModel.buildMyPairingPayload(),
                                    onQrScanned = { raw ->
                                        val ok = viewModel.connectFromQr(raw)
                                        if (ok) {
                                            navController.navigate(JeelRoute.Controller("KEYBOARD"))
                                        }
                                        ok
                                    },
                                    onNotify = { viewModel.showBanner(it) }
                                )
                            }

                            composable<JeelRoute.BluetoothSettings> {
                                BluetoothSettingsScreen(
                                    bluetoothManager = viewModel.bluetoothManager,
                                    isSupported = btSupported,
                                    isEnabled = btEnabled,
                                    isScanning = btScanning,
                                    bondedDevices = bondedBt,
                                    discoveredDevices = discoveredBt,
                                    hidStatus = hidStatus,
                                    hidHostConnected = hidHost,
                                    activeRfcommDevice = activeRfcomm,
                                    onConnectRfcomm = { name, addr ->
                                        viewModel.transportManager.connectBluetoothSession(name, addr)
                                    },
                                    onNotify = { viewModel.showBanner(it) }
                                )
                            }

                            composable<JeelRoute.WifiSettings> {
                                WifiSettingsScreen(
                                    settings = settings,
                                    telemetry = telemetry,
                                    onUpdateDeviceName = { viewModel.updateDeviceName(it) },
                                    onUpdatePorts = { ws, http -> viewModel.updatePorts(ws, http) },
                                    onUpdateRelay = { u, r -> viewModel.updateRelay(u, r) },
                                    onUpdateToggles = { enc, rec, clip, nsd, udp ->
                                        viewModel.updateNetworkToggles(enc, rec, clip, nsd, udp)
                                    },
                                    onUpdateTheme = { viewModel.updateThemeMode(it) },
                                    onNotify = { viewModel.showBanner(it) }
                                )
                            }

                            composable<JeelRoute.DeviceManagement> {
                                DeviceManagementScreen(
                                    pairedDevices = pairedDevices,
                                    history = history,
                                    customLayouts = customLayouts,
                                    onReconnect = { viewModel.reconnectSaved(it) },
                                    onToggleAutoReconnect = { id, en -> viewModel.toggleSavedAutoReconnect(id, en) },
                                    onRemovePaired = { viewModel.removePairedDevice(it) },
                                    onDeleteLayout = { viewModel.deleteCustomLayout(it) },
                                    onClearHistory = { viewModel.clearHistory() }
                                )
                            }

                            composable<JeelRoute.Diagnostics> {
                                DiagnosticsScreen(
                                    telemetry = telemetry,
                                    accessibilityEnabled = accessibilityEnabled,
                                    imeEnabled = imeEnabled,
                                    bluetoothReady = btEnabled && viewModel.bluetoothManager.hasBluetoothPermissions(),
                                    probeResult = diagnosticProbeResult,
                                    logs = diagnosticsLogs,
                                    onRunProbe = { h, p -> viewModel.runDiagnosticProbe(h, p) },
                                    onClearLogs = { viewModel.clearDiagnostics() }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Global Consent-Gated Clipboard Sync Dialog
        pendingClipboard?.let { clipReq ->
            AlertDialog(
                onDismissRequest = { viewModel.dismissPendingClipboard() },
                title = { Text("Clipboard Sync Request") },
                text = {
                    Text("${clipReq.fromDeviceName} wants to copy text to your clipboard:\n\n\"${clipReq.text.take(220)}\"")
                },
                confirmButton = {
                    Button(onClick = { viewModel.acceptPendingClipboard() }) {
                        Text("Accept & Copy")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.dismissPendingClipboard() }) {
                        Text("Decline")
                    }
                }
            )
        }
    }
}
