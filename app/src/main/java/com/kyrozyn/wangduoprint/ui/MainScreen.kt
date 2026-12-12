package com.kyrozyn.wangduoprint.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyrozyn.wangduoprint.domain.model.PairedBluetoothDevice
import com.kyrozyn.wangduoprint.domain.model.PaperWidth
import com.kyrozyn.wangduoprint.domain.model.PrintJobLog
import com.kyrozyn.wangduoprint.domain.model.PrintJobStatus
import com.kyrozyn.wangduoprint.domain.model.PrintServiceState
import com.kyrozyn.wangduoprint.domain.model.PrintSource
import com.kyrozyn.wangduoprint.domain.model.PrinterConnectionState
import com.kyrozyn.wangduoprint.domain.model.RenderMode
import com.kyrozyn.wangduoprint.ui.theme.StatusAmber
import com.kyrozyn.wangduoprint.ui.theme.StatusBlue
import com.kyrozyn.wangduoprint.ui.theme.StatusGreen
import com.kyrozyn.wangduoprint.ui.theme.StatusRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    uiState: MainUiState,
    onRequestPermissions: () -> Unit,
    onOpenPrintSettings: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onRefreshDevices: () -> Unit,
    onSelectPrinter: (PairedBluetoothDevice) -> Unit,
    onProbeConnection: () -> Unit,
    onPaperWidthChange: (PaperWidth) -> Unit,
    onRenderModeChange: (RenderMode) -> Unit,
    onDensityChange: (Int) -> Unit,
    onSmartAutoCropChange: (Boolean) -> Unit,
    onUseWidePaperForChromeChange: (Boolean) -> Unit,
    onPrintScaleChange: (Int) -> Unit,
    onCompactVerticalSpacingChange: (Boolean) -> Unit,
    onFeedLinesChange: (Int) -> Unit,
    onAutoCutChange: (Boolean) -> Unit,
    onCashDrawerChange: (Boolean) -> Unit,
    onRunTestPrint: () -> Unit,
    onClearHistory: () -> Unit,
    onSnackbarConsumed: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showPrinterPicker by remember { mutableStateOf(false) }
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
                                text = "Thermal ESC/POS Print Service",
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
                    label = { Text("Printer Setup") }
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
            PrinterSetupContent(
                uiState = uiState,
                contentPadding = innerPadding,
                onRequestPermissions = onRequestPermissions,
                onOpenPrintSettings = onOpenPrintSettings,
                onOpenPrinterPicker = {
                    onRefreshDevices()
                    showPrinterPicker = true
                },
                onProbeConnection = onProbeConnection,
                onPaperWidthChange = onPaperWidthChange,
                onRenderModeChange = onRenderModeChange,
                onDensityChange = onDensityChange,
                onSmartAutoCropChange = onSmartAutoCropChange,
                onUseWidePaperForChromeChange = onUseWidePaperForChromeChange,
                onPrintScaleChange = onPrintScaleChange,
                onCompactVerticalSpacingChange = onCompactVerticalSpacingChange,
                onFeedLinesChange = onFeedLinesChange,
                onAutoCutChange = onAutoCutChange,
                onCashDrawerChange = onCashDrawerChange,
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

    if (showPrinterPicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPrinterPicker = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            PrinterPickerBottomSheet(
                devices = uiState.pairedDevices,
                selectedAddress = uiState.settings.selectedPrinterAddress,
                hasPermissions = uiState.hasBluetoothPermissions,
                isBluetoothEnabled = uiState.isBluetoothEnabled,
                onRefresh = onRefreshDevices,
                onRequestPermissions = onRequestPermissions,
                onOpenBluetoothSettings = onOpenBluetoothSettings,
                onSelectDevice = { device ->
                    onSelectPrinter(device)
                    showPrinterPicker = false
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
private fun PrinterSetupContent(
    uiState: MainUiState,
    contentPadding: PaddingValues,
    onRequestPermissions: () -> Unit,
    onOpenPrintSettings: () -> Unit,
    onOpenPrinterPicker: () -> Unit,
    onProbeConnection: () -> Unit,
    onPaperWidthChange: (PaperWidth) -> Unit,
    onRenderModeChange: (RenderMode) -> Unit,
    onDensityChange: (Int) -> Unit,
    onSmartAutoCropChange: (Boolean) -> Unit,
    onUseWidePaperForChromeChange: (Boolean) -> Unit,
    onPrintScaleChange: (Int) -> Unit,
    onCompactVerticalSpacingChange: (Boolean) -> Unit,
    onFeedLinesChange: (Int) -> Unit,
    onAutoCutChange: (Boolean) -> Unit,
    onCashDrawerChange: (Boolean) -> Unit,
    onRunTestPrint: () -> Unit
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
            BluetoothPrinterCard(
                selectedName = uiState.settings.selectedPrinterName,
                selectedAddress = uiState.settings.selectedPrinterAddress,
                connectionState = uiState.connectionState,
                onSelectPrinter = onOpenPrinterPicker,
                onProbeConnection = onProbeConnection
            )
        }

        item {
            PaperAndRasterCard(
                paperWidth = uiState.settings.paperWidth,
                renderMode = uiState.settings.renderMode,
                density = uiState.settings.printDensity,
                smartAutoCrop = uiState.settings.smartAutoCrop,
                useWidePaperForChrome = uiState.settings.useWidePaperForChrome,
                printScalePercent = uiState.settings.printScalePercent,
                compactVerticalSpacing = uiState.settings.compactVerticalSpacing,
                onPaperWidthChange = onPaperWidthChange,
                onRenderModeChange = onRenderModeChange,
                onDensityChange = onDensityChange,
                onSmartAutoCropChange = onSmartAutoCropChange,
                onUseWidePaperForChromeChange = onUseWidePaperForChromeChange,
                onPrintScaleChange = onPrintScaleChange,
                onCompactVerticalSpacingChange = onCompactVerticalSpacingChange
            )
        }

        item {
            FeedAndPeripheralsCard(
                feedLines = uiState.settings.feedLinesAfterPrint,
                autoCut = uiState.settings.autoCutEnabled,
                cashDrawer = uiState.settings.cashDrawerEnabled,
                onFeedLinesChange = onFeedLinesChange,
                onAutoCutChange = onAutoCutChange,
                onCashDrawerChange = onCashDrawerChange
            )
        }

        item {
            Button(
                onClick = onRunTestPrint,
                enabled = !uiState.isTestPrinting,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                if (uiState.isTestPrinting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Sending Test Receipt...")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Print,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Test Print (${uiState.settings.paperWidth.label} Receipt + QR)",
                        style = MaterialTheme.typography.titleMedium
                    )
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
                        "Bluetooth Permission Required"
                    } else {
                        "Legacy Bluetooth Permission Recommended"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "WangDuoPrint needs Bluetooth access to list paired thermal printers (e.g., RPP02N) and stream ESC/POS jobs from Chrome.",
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
                Text("Grant Permissions")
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
            "WangDuoPrint is enabled. In Google Chrome or Odoo POS, tap Print and pick your thermal printer.",
            StatusGreen,
            Icons.Rounded.CheckCircle
        )
        PrintServiceState.DISABLED -> Quad(
            "System Print Service Disabled",
            "Enable WangDuoPrint inside Android Printing Settings so Chrome and POS apps can discover your printer.",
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
private fun BluetoothPrinterCard(
    selectedName: String?,
    selectedAddress: String?,
    connectionState: PrinterConnectionState,
    onSelectPrinter: () -> Unit,
    onProbeConnection: () -> Unit
) {
    val (statusLabel, statusColor, btIcon) = when (connectionState) {
        PrinterConnectionState.CONNECTED -> Triple("Connected", StatusGreen, Icons.Rounded.BluetoothConnected)
        PrinterConnectionState.READY_PAIRED -> Triple("Paired & Ready", StatusBlue, Icons.Rounded.Bluetooth)
        PrinterConnectionState.CHECKING -> Triple("Checking...", StatusAmber, Icons.Rounded.Bluetooth)
        PrinterConnectionState.OFFLINE -> Triple("Offline / Unreachable", StatusRed, Icons.Rounded.BluetoothDisabled)
        PrinterConnectionState.BLUETOOTH_OFF -> Triple("Bluetooth Off", StatusRed, Icons.Rounded.BluetoothDisabled)
        PrinterConnectionState.PERMISSION_REQUIRED -> Triple("Permission Needed", StatusAmber, Icons.Rounded.BluetoothDisabled)
        PrinterConnectionState.NOT_CONFIGURED -> Triple("Not Selected", MaterialTheme.colorScheme.onSurfaceVariant, Icons.Rounded.Bluetooth)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Bluetooth Thermal Printer",
                    style = MaterialTheme.typography.titleMedium
                )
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

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(
                        imageVector = btIcon,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedName ?: "No Bluetooth printer selected",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = selectedAddress ?: "Tap Select Printer to pick paired device (e.g. RPP02N)",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = if (selectedAddress != null) FontFamily.Monospace else FontFamily.Default,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onSelectPrinter,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bluetooth,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Select Printer")
                }

                OutlinedButton(
                    onClick = onProbeConnection,
                    enabled = !selectedAddress.isNullOrBlank() && connectionState != PrinterConnectionState.CHECKING,
                    modifier = Modifier.weight(1f)
                ) {
                    if (connectionState == PrinterConnectionState.CHECKING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Verify Link")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaperAndRasterCard(
    paperWidth: PaperWidth,
    renderMode: RenderMode,
    density: Int,
    smartAutoCrop: Boolean,
    useWidePaperForChrome: Boolean,
    printScalePercent: Int,
    compactVerticalSpacing: Boolean,
    onPaperWidthChange: (PaperWidth) -> Unit,
    onRenderModeChange: (RenderMode) -> Unit,
    onDensityChange: (Int) -> Unit,
    onSmartAutoCropChange: (Boolean) -> Unit,
    onUseWidePaperForChromeChange: (Boolean) -> Unit,
    onPrintScaleChange: (Int) -> Unit,
    onCompactVerticalSpacingChange: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Paper & Rasterization",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Physical Printer Width (203 DPI)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            val widthOptions = listOf(PaperWidth.MM_58, PaperWidth.MM_80)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                widthOptions.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = paperWidth == option,
                        onClick = { onPaperWidthChange(option) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = widthOptions.size)
                    ) {
                        Text("${option.label} (${option.dotsWidth} dots)")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Monochrome Rendering Mode",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            val renderOptions = listOf(RenderMode.HIGH_CONTRAST_TEXT, RenderMode.FLOYD_STEINBERG_DITHER)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                renderOptions.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = renderMode == option,
                        onClick = { onRenderModeChange(option) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = renderOptions.size)
                    ) {
                        Text(
                            text = if (option == RenderMode.HIGH_CONTRAST_TEXT) "Crisp Text" else "Dither",
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = renderMode.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Print Density / Darkness",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$density%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = density.toFloat(),
                onValueChange = { onDensityChange(it.roundToInt()) },
                valueRange = 0f..100f
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Print Size / Scale (Optional)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$printScalePercent%${if (printScalePercent == 100) " (Full)" else " (Compact)"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = printScalePercent.toFloat(),
                onValueChange = { value ->
                    val snapped = ((value / 5f).roundToInt() * 5).coerceIn(60, 100)
                    onPrintScaleChange(snapped)
                },
                valueRange = 60f..100f,
                steps = 7
            )
            Text(
                text = "Shrinks receipt text & length proportionally while keeping QR codes scannable",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            Spacer(modifier = Modifier.height(12.dp))

            SettingSwitchRow(
                icon = Icons.Rounded.Language,
                title = "Web / Chrome Anti-Clip Mode (Standard Paper)",
                subtitle = "Reports A4/A5 paper to Chrome so wide HTML receipts (like Odoo POS) don't clip on the right, then auto-crops to fit your thermal paper.",
                checked = useWidePaperForChrome,
                onCheckedChange = onUseWidePaperForChromeChange
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            Spacer(modifier = Modifier.height(12.dp))

            SettingSwitchRow(
                icon = Icons.Rounded.Crop,
                title = "Smart Auto-Crop Whitespace & Fit to Width",
                subtitle = "Trims Chrome page margins & trailing blank roll space so right-aligned prices never clip",
                checked = smartAutoCrop,
                onCheckedChange = onSmartAutoCropChange
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            Spacer(modifier = Modifier.height(12.dp))

            SettingSwitchRow(
                icon = Icons.Rounded.Compress,
                title = "Compact Receipt Spacing (Trim Empty Gaps)",
                subtitle = "Compresses tall blank gaps between receipt sections (ideal for long Odoo POS receipts) to save paper without distorting text or QR codes.",
                checked = compactVerticalSpacing,
                onCheckedChange = onCompactVerticalSpacingChange
            )
        }
    }
}

@Composable
private fun FeedAndPeripheralsCard(
    feedLines: Int,
    autoCut: Boolean,
    cashDrawer: Boolean,
    onFeedLinesChange: (Int) -> Unit,
    onAutoCutChange: (Boolean) -> Unit,
    onCashDrawerChange: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Paper Feed & Peripherals",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Feed Lines After Print",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (feedLines == 0) {
                            "No extra blank space after receipt"
                        } else {
                            "$feedLines lines (~${feedLines * 4}mm blank feed after receipt)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(
                        onClick = { onFeedLinesChange((feedLines - 1).coerceAtLeast(0)) },
                        enabled = feedLines > 0,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease feed lines")
                    }
                    Text(
                        text = feedLines.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                    FilledTonalIconButton(
                        onClick = { onFeedLinesChange((feedLines + 1).coerceAtMost(10)) },
                        enabled = feedLines < 10,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase feed lines")
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            Spacer(modifier = Modifier.height(12.dp))

            SettingSwitchRow(
                icon = Icons.Rounded.ContentCut,
                title = "Auto-Cut Paper",
                subtitle = "Appends ESC/POS cut command (GS V 66 0) on supported cutters",
                checked = autoCut,
                onCheckedChange = onAutoCutChange
            )

            Spacer(modifier = Modifier.height(12.dp))

            SettingSwitchRow(
                icon = Icons.Rounded.PointOfSale,
                title = "Cash Drawer Kick",
                subtitle = "Sends RJ11 drawer pulse (ESC p 0 25 250) after each receipt",
                checked = cashDrawer,
                onCheckedChange = onCashDrawerChange
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PrinterPickerBottomSheet(
    devices: List<PairedBluetoothDevice>,
    selectedAddress: String?,
    hasPermissions: Boolean,
    isBluetoothEnabled: Boolean,
    onRefresh: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onSelectDevice: (PairedBluetoothDevice) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Paired Bluetooth Printers",
                style = MaterialTheme.typography.titleLarge
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh paired devices")
                }
                TextButton(onClick = onOpenBluetoothSettings) {
                    Text("BT Settings")
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (!hasPermissions) {
            Text(
                text = "Bluetooth permission is required to view paired printers.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = onRequestPermissions, modifier = Modifier.fillMaxWidth()) {
                Text("Grant Bluetooth Permission")
            }
            return
        }

        if (!isBluetoothEnabled) {
            Text(
                text = "Bluetooth is currently disabled. Turn on Bluetooth in system settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = StatusAmber
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (devices.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "No paired Bluetooth devices found",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Pair your thermal printer (e.g. RPP02N, PIN 0000 or 1234) in Android Bluetooth Settings, then tap Refresh.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    FilledTonalButton(onClick = onOpenBluetoothSettings) {
                        Text("Open Bluetooth Settings")
                    }
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(devices, key = { it.address }) { device ->
                    val isSelected = device.address.equals(selectedAddress, ignoreCase = true)
                    Surface(
                        onClick = { onSelectDevice(device) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        },
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        ) {
                            Icon(
                                imageVector = if (device.isLikelyThermalPrinter) {
                                    Icons.Rounded.Print
                                } else {
                                    Icons.Rounded.Bluetooth
                                },
                                contentDescription = null,
                                tint = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = device.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (device.isLikelyThermalPrinter) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                text = "Thermal",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = device.address,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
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
            Text(
                text = "${job.printerName} • ${job.paperWidthMm}mm • ${job.pageCount}p • ${formatBytes(job.bytesSent)} • ${job.durationMs}ms",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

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
