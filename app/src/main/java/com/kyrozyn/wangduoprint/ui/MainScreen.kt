package com.kyrozyn.wangduoprint.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyrozyn.wangduoprint.domain.model.PairedBluetoothDevice
import com.kyrozyn.wangduoprint.domain.model.PaperWidth
import com.kyrozyn.wangduoprint.domain.model.PrintJobLog
import com.kyrozyn.wangduoprint.domain.model.PrintJobStatus
import com.kyrozyn.wangduoprint.domain.model.PrintServiceState
import com.kyrozyn.wangduoprint.domain.model.PrintSource
import com.kyrozyn.wangduoprint.domain.model.PrinterConnectionState
import com.kyrozyn.wangduoprint.domain.model.PrinterConnectionType
import com.kyrozyn.wangduoprint.domain.model.RenderMode
import com.kyrozyn.wangduoprint.domain.model.SavedPrinter
import com.kyrozyn.wangduoprint.ui.theme.StatusAmber
import com.kyrozyn.wangduoprint.ui.theme.StatusBlue
import com.kyrozyn.wangduoprint.ui.theme.StatusGreen
import com.kyrozyn.wangduoprint.ui.theme.StatusRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    uiState: MainUiState,
    onRequestPermissions: () -> Unit,
    onOpenPrintSettings: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onRefreshDevices: () -> Unit,
    onAddBluetoothPrinter: (PairedBluetoothDevice, String, PaperWidth) -> Unit,
    onAddNetworkPrinter: (String, String, Int, PaperWidth, Boolean) -> Unit,
    onUpdatePrinter: (SavedPrinter) -> Unit,
    onDeletePrinter: (String) -> Unit,
    onProbePrinter: (SavedPrinter) -> Unit,
    onTestNetworkEndpoint: (String, Int, (Boolean, String) -> Unit) -> Unit,
    onStartLanScan: (Int) -> Unit,
    onStopLanScan: () -> Unit,
    onClearLanScanFeedback: () -> Unit,
    onRunTestPrint: (SavedPrinter) -> Unit,
    onClearHistory: () -> Unit,
    onSnackbarConsumed: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showAddBluetoothSheet by remember { mutableStateOf(false) }
    var showAddNetworkSheet by remember { mutableStateOf(false) }
    var configuringPrinterId by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            onSnackbarConsumed()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Print,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "WangDuoPrint",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Bluetooth & LAN ESC/POS Service",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    ServiceStatusBadge(
                        state = uiState.printServiceState,
                        onClick = onOpenPrintSettings,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            )
        },
        bottomBar = {
            val failedCount = uiState.history.count { it.status == PrintJobStatus.FAILED }
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    label = { Text("Printers (${uiState.printers.size})") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (failedCount > 0) {
                                    Badge(containerColor = StatusRed) {
                                        Text(failedCount.toString())
                                    }
                                } else if (uiState.history.isNotEmpty()) {
                                    Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                        Text(uiState.history.size.toString())
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null)
                        }
                    },
                    label = { Text("Job History") }
                )
            }
        }
    ) { innerPadding ->
        if (selectedTab == 0) {
            PrintersContent(
                uiState = uiState,
                contentPadding = innerPadding,
                onRequestPermissions = onRequestPermissions,
                onOpenPrintSettings = onOpenPrintSettings,
                onOpenAddBluetooth = {
                    onRefreshDevices()
                    showAddBluetoothSheet = true
                },
                onOpenAddNetwork = {
                    onClearLanScanFeedback()
                    showAddNetworkSheet = true
                },
                onConfigurePrinter = { printer ->
                    configuringPrinterId = printer.id
                },
                onProbePrinter = onProbePrinter,
                onRunTestPrint = onRunTestPrint
            )
        } else {
            PrintHistoryContent(
                history = uiState.history,
                contentPadding = innerPadding,
                onClearHistory = onClearHistory
            )
        }
    }

    if (showAddBluetoothSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val existingBt = remember(uiState.printers) {
            uiState.printers
                .filter { it.connectionType == PrinterConnectionType.BLUETOOTH }
                .mapNotNull { it.bluetoothAddress?.uppercase() }
                .toSet()
        }
        ModalBottomSheet(
            onDismissRequest = { showAddBluetoothSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            AddBluetoothPrinterSheet(
                devices = uiState.pairedDevices,
                existingBluetoothAddresses = existingBt,
                hasPermissions = uiState.hasBluetoothPermissions,
                isBluetoothEnabled = uiState.isBluetoothEnabled,
                onRefresh = onRefreshDevices,
                onRequestPermissions = onRequestPermissions,
                onOpenBluetoothSettings = onOpenBluetoothSettings,
                onAddPrinter = { device, customName, paperWidth ->
                    onAddBluetoothPrinter(device, customName, paperWidth)
                    showAddBluetoothSheet = false
                }
            )
        }
    }

    if (showAddNetworkSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val existingEndpoints = remember(uiState.printers) {
            uiState.printers
                .filter { it.connectionType == PrinterConnectionType.NETWORK }
                .map { it.endpointLabel.lowercase() }
                .toSet()
        }
        ModalBottomSheet(
            onDismissRequest = {
                onStopLanScan()
                showAddNetworkSheet = false
            },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            AddNetworkPrinterSheet(
                existingEndpoints = existingEndpoints,
                lanScanState = uiState.lanScanState,
                onStartScan = onStartLanScan,
                onStopScan = onStopLanScan,
                onTestEndpoint = onTestNetworkEndpoint,
                onAddPrinter = { name, host, port, paperWidth, autoCut ->
                    onStopLanScan()
                    onAddNetworkPrinter(name, host, port, paperWidth, autoCut)
                    showAddNetworkSheet = false
                }
            )
        }
    }

    val targetPrinter = configuringPrinterId?.let { id ->
        uiState.printers.firstOrNull { it.id == id }
    }
    if (targetPrinter != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { configuringPrinterId = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            ConfigurePrinterSheet(
                printer = targetPrinter,
                onTestEndpoint = onTestNetworkEndpoint,
                onSave = { updated ->
                    onUpdatePrinter(updated)
                    configuringPrinterId = null
                },
                onDelete = { printerId ->
                    onDeletePrinter(printerId)
                    configuringPrinterId = null
                }
            )
        }
    }
}

@Composable
private fun ServiceStatusBadge(
    state: PrintServiceState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (label, color) = when (state) {
        PrintServiceState.ENABLED -> "Service On" to StatusGreen
        PrintServiceState.DISABLED -> "Service Off" to StatusRed
        PrintServiceState.UNKNOWN_CHECK_SETTINGS -> "Check Status" to StatusAmber
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = color
            )
        }
    }
}

@Composable
private fun PrintersContent(
    uiState: MainUiState,
    contentPadding: PaddingValues,
    onRequestPermissions: () -> Unit,
    onOpenPrintSettings: () -> Unit,
    onOpenAddBluetooth: () -> Unit,
    onOpenAddNetwork: () -> Unit,
    onConfigurePrinter: (SavedPrinter) -> Unit,
    onProbePrinter: (SavedPrinter) -> Unit,
    onRunTestPrint: (SavedPrinter) -> Unit
) {
    val needsRuntimePerms = !uiState.hasBluetoothPermissions ||
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && !uiState.hasLocationPermission)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 14.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (needsRuntimePerms) {
            item {
                PermissionWarningCard(
                    missingBluetoothConnect = !uiState.hasBluetoothPermissions,
                    onRequestPermissions = onRequestPermissions
                )
            }
        }

        item {
            PrintServiceStatusCard(
                serviceState = uiState.printServiceState,
                onOpenPrintSettings = onOpenPrintSettings
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Configured Printers",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = when (uiState.printers.size) {
                                0 -> "Add Bluetooth or Network printers to appear in Chrome / POS"
                                1 -> "1 printer selectable inside Android Print dialog"
                                else -> "${uiState.printers.size} printers selectable inside Android Print dialog"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenAddBluetooth,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bluetooth,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Bluetooth")
                    }

                    FilledTonalButton(
                        onClick = onOpenAddNetwork,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Network")
                    }
                }
            }
        }

        if (uiState.printers.isEmpty()) {
            item {
                EmptyPrintersCard(
                    onAddBluetooth = onOpenAddBluetooth,
                    onAddNetwork = onOpenAddNetwork
                )
            }
        } else {
            items(uiState.printers, key = { it.id }) { printer ->
                val state = uiState.connectionStates[printer.id] ?: PrinterConnectionState.NOT_CONFIGURED
                val isPrinting = printer.id in uiState.printingPrinterIds
                SavedPrinterCard(
                    printer = printer,
                    connectionState = state,
                    isTestPrinting = isPrinting,
                    onConfigure = { onConfigurePrinter(printer) },
                    onProbeConnection = { onProbePrinter(printer) },
                    onTestPrint = { onRunTestPrint(printer) }
                )
            }
        }
    }
}

@Composable
private fun EmptyPrintersCard(
    onAddBluetooth: () -> Unit,
    onAddNetwork: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.Print,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "No Printers Added Yet",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Define one or more Bluetooth printers (e.g., RPP02N) or Network ESC/POS printers (port 9100). Each saved printer appears directly in Chrome and Android's Print dialog.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onAddBluetooth) {
                    Text("Add Bluetooth")
                }
                OutlinedButton(onClick = onAddNetwork) {
                    Text("Add Network")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedPrinterCard(
    printer: SavedPrinter,
    connectionState: PrinterConnectionState,
    isTestPrinting: Boolean,
    onConfigure: () -> Unit,
    onProbeConnection: () -> Unit,
    onTestPrint: () -> Unit
) {
    val isNetwork = printer.connectionType == PrinterConnectionType.NETWORK
    val (statusLabel, statusColor) = when (connectionState) {
        PrinterConnectionState.CONNECTED -> "Connected" to StatusGreen
        PrinterConnectionState.READY_PAIRED -> "Paired" to StatusBlue
        PrinterConnectionState.READY_CONFIGURED -> "Ready" to StatusBlue
        PrinterConnectionState.CHECKING -> "Checking..." to StatusAmber
        PrinterConnectionState.OFFLINE -> "Offline" to StatusRed
        PrinterConnectionState.BLUETOOTH_OFF -> "BT Off" to StatusRed
        PrinterConnectionState.PERMISSION_REQUIRED -> "Perm Needed" to StatusAmber
        PrinterConnectionState.NOT_CONFIGURED -> "Invalid" to StatusRed
    }

    val linkIcon = when {
        isNetwork -> Icons.Rounded.Wifi
        connectionState == PrinterConnectionState.CONNECTED -> Icons.Rounded.BluetoothConnected
        connectionState == PrinterConnectionState.BLUETOOTH_OFF ||
            connectionState == PrinterConnectionState.PERMISSION_REQUIRED ||
            connectionState == PrinterConnectionState.OFFLINE -> Icons.Rounded.BluetoothDisabled
        else -> Icons.Rounded.Bluetooth
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = linkIcon,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = printer.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = printer.endpointLabel.ifBlank { "Endpoint not set" },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(50),
                    color = statusColor.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SmallTagChip(
                    label = if (isNetwork) "LAN TCP" else "Bluetooth",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary
                )
                SmallTagChip(
                    label = "${printer.paperWidth.label} (${printer.paperWidth.dotsWidth}px)",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SmallTagChip(
                    label = if (printer.useWidePaperForChrome) "Chrome Anti-Clip" else "Native Roll",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SmallTagChip(
                    label = if (printer.renderMode == RenderMode.HIGH_CONTRAST_TEXT) {
                        "Text ${printer.printDensity}%"
                    } else {
                        "Dither ${printer.printDensity}%"
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (printer.printScalePercent < 100) {
                    SmallTagChip(
                        label = "Scale ${printer.printScalePercent}%",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                if (printer.compactVerticalSpacing) {
                    SmallTagChip(
                        label = "Compact",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                if (printer.autoCutEnabled) {
                    SmallTagChip(
                        label = "Auto-Cut",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                if (printer.cashDrawerEnabled) {
                    SmallTagChip(
                        label = "Drawer",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onConfigure,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Settings", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onProbeConnection,
                    enabled = connectionState != PrinterConnectionState.CHECKING && !isTestPrinting,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(0.85f)
                ) {
                    if (connectionState == PrinterConnectionState.CHECKING && !isTestPrinting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Check", maxLines = 1)
                }

                Button(
                    onClick = onTestPrint,
                    enabled = !isTestPrinting,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1.05f)
                ) {
                    if (isTestPrinting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Printing", maxLines = 1)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Print,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Test Print", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionWarningCard(
    missingBluetoothConnect: Boolean,
    onRequestPermissions: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = StatusAmber.copy(alpha = 0.14f)
        ),
        border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = StatusAmber
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (missingBluetoothConnect) {
                        "Bluetooth Permission Needed for Bluetooth Printers"
                    } else {
                        "Legacy Bluetooth Permission Recommended"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Network (LAN/TCP) printers work right away, while Bluetooth printers (e.g., RPP02N) need Bluetooth permission.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            FilledTonalButton(
                onClick = onRequestPermissions,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = StatusAmber.copy(alpha = 0.25f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Text("Grant Bluetooth Permissions")
            }
        }
    }
}

@Composable
private fun PrintServiceStatusCard(
    serviceState: PrintServiceState,
    onOpenPrintSettings: () -> Unit
) {
    val (title, subtitle, accent, icon) = when (serviceState) {
        PrintServiceState.ENABLED -> Quad(
            "System Print Service Active",
            "WangDuoPrint is enabled. All printers below appear in Google Chrome and Odoo POS when you tap Print.",
            StatusGreen,
            Icons.Rounded.CheckCircle
        )
        PrintServiceState.DISABLED -> Quad(
            "System Print Service Disabled",
            "Enable WangDuoPrint inside Android Printing Settings so Chrome and POS apps can discover your printers.",
            StatusRed,
            Icons.Rounded.Error
        )
        PrintServiceState.UNKNOWN_CHECK_SETTINGS -> Quad(
            "Verify Android Print Service",
            "Ensure WangDuoPrint is toggled ON in Android Printing Settings before printing from Chrome.",
            StatusAmber,
            Icons.Rounded.Warning
        )
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            FilledTonalButton(
                onClick = onOpenPrintSettings,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open Android Printing Settings")
            }
        }
    }
}

@Composable
private fun PrintHistoryContent(
    history: List<PrintJobLog>,
    contentPadding: PaddingValues,
    onClearHistory: () -> Unit
) {
    val dateFormatter = remember { SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 14.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Recent Print Jobs",
                        style = MaterialTheme.typography.titleLarge
                    )
                    val okCount = history.count { it.status == PrintJobStatus.SUCCESS }
                    val failCount = history.count { it.status == PrintJobStatus.FAILED }
                    Text(
                        text = "${history.size} total • $okCount succeeded • $failCount failed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (history.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
            }
        }

        if (history.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No print jobs yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Run a Test Print or print a receipt from Google Chrome / Odoo POS to see job logs and raster telemetry.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(history, key = { it.id }) { job ->
                PrintJobHistoryCard(job = job, formattedTime = dateFormatter.format(Date(job.timestampMillis)))
            }
        }
    }
}

@Composable
private fun PrintJobHistoryCard(
    job: PrintJobLog,
    formattedTime: String
) {
    val (statusText, statusColor, statusIcon) = when (job.status) {
        PrintJobStatus.SUCCESS -> Triple("Success", StatusGreen, Icons.Rounded.CheckCircle)
        PrintJobStatus.FAILED -> Triple("Failed", StatusRed, Icons.Rounded.Error)
        PrintJobStatus.PRINTING -> Triple("Printing", StatusBlue, Icons.Rounded.Schedule)
        PrintJobStatus.CANCELED -> Triple("Canceled", StatusAmber, Icons.Rounded.Cancel)
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = job.documentName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$formattedTime • ${if (job.source == PrintSource.TEST_PRINT) "Test Print" else "System Print"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = statusColor.copy(alpha = 0.15f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmallTagChip(
                    label = if (job.connectionType == PrinterConnectionType.NETWORK) "LAN" else "BT",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "${job.printerName}${job.printerAddress?.let { " ($it)" } ?: ""} • ${job.paperWidthMm}mm • ${job.pageCount}p • ${formatBytes(job.bytesSent)} • ${job.durationMs}ms",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!job.errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = StatusRed.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = job.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (!job.debugInfo.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = job.debugInfo,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }
    }
}

private fun formatBytes(bytes: Int): String {
    if (bytes <= 0) return "0 B"
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    return String.format(Locale.US, "%.1f KB", kb)
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
