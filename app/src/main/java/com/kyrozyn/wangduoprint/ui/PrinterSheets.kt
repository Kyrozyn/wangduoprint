package com.kyrozyn.wangduoprint.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyrozyn.wangduoprint.domain.model.PairedBluetoothDevice
import com.kyrozyn.wangduoprint.domain.model.PaperWidth
import com.kyrozyn.wangduoprint.domain.model.PrinterConnectionType
import com.kyrozyn.wangduoprint.domain.model.RenderMode
import com.kyrozyn.wangduoprint.domain.model.SavedPrinter
import com.kyrozyn.wangduoprint.ui.theme.StatusAmber
import com.kyrozyn.wangduoprint.ui.theme.StatusGreen
import com.kyrozyn.wangduoprint.ui.theme.StatusRed
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBluetoothPrinterSheet(
    devices: List<PairedBluetoothDevice>,
    existingBluetoothAddresses: Set<String>,
    hasPermissions: Boolean,
    isBluetoothEnabled: Boolean,
    onRefresh: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onAddPrinter: (device: PairedBluetoothDevice, customName: String, paperWidth: PaperWidth) -> Unit
) {
    var selectedDevice by remember { mutableStateOf<PairedBluetoothDevice?>(null) }
    var customName by remember { mutableStateOf("") }
    var paperWidth by remember { mutableStateOf(PaperWidth.MM_58) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Add Bluetooth Printer",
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

        Spacer(modifier = Modifier.height(6.dp))

        if (!hasPermissions) {
            Text(
                text = "Bluetooth permission is required to list paired Bluetooth printers.",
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
                text = "Bluetooth is currently disabled. Turn on Bluetooth in system settings to print via Bluetooth.",
                style = MaterialTheme.typography.bodySmall,
                color = StatusAmber
            )
            Spacer(modifier = Modifier.height(10.dp))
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
                        text = "Pair your thermal printer (e.g., RPP02N, PIN 0000 or 1234) in Android Bluetooth Settings, then tap Refresh.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    FilledTonalButton(onClick = onOpenBluetoothSettings) {
                        Text("Open Bluetooth Settings")
                    }
                }
            }
            return
        }

        Text(
            text = "1. Pick a paired Bluetooth device",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            devices.forEach { device ->
                val isSelected = selectedDevice?.address.equals(device.address, ignoreCase = true)
                val alreadyAdded = device.address.uppercase() in existingBluetoothAddresses

                Surface(
                    onClick = {
                        selectedDevice = device
                        customName = device.name
                    },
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
                            .padding(12.dp)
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = device.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (device.isLikelyThermalPrinter) {
                                    SmallTagChip(
                                        label = "Thermal",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                if (alreadyAdded) {
                                    SmallTagChip(
                                        label = "Added",
                                        containerColor = StatusGreen.copy(alpha = 0.16f),
                                        contentColor = StatusGreen
                                    )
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

        val chosen = selectedDevice
        if (chosen != null) {
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "2. Name & paper size",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = customName,
                onValueChange = { customName = it },
                label = { Text("Printer Display Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Physical Paper Width (203 DPI)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            val widthOptions = listOf(PaperWidth.MM_58, PaperWidth.MM_80)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                widthOptions.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = paperWidth == option,
                        onClick = { paperWidth = option },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = widthOptions.size)
                    ) {
                        Text("${option.label} (${option.dotsWidth} dots)")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = { onAddPrinter(chosen, customName, paperWidth) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add Bluetooth Printer")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddNetworkPrinterSheet(
    existingEndpoints: Set<String>,
    lanScanState: LanScanState,
    onStartScan: (port: Int) -> Unit,
    onStopScan: () -> Unit,
    onTestEndpoint: (host: String, port: Int, onResult: (Boolean, String) -> Unit) -> Unit,
    onAddPrinter: (name: String, host: String, port: Int, paperWidth: PaperWidth, autoCutEnabled: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf(SavedPrinter.DEFAULT_NETWORK_PORT.toString()) }
    var paperWidth by remember { mutableStateOf(PaperWidth.MM_80) }
    var autoCutEnabled by remember { mutableStateOf(true) }
    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val parsedPort = portText.trim().toIntOrNull()
    val effectiveScanPort = parsedPort?.takeIf { SavedPrinter.isValidPort(it) } ?: SavedPrinter.DEFAULT_NETWORK_PORT
    val hostValid = SavedPrinter.isValidHost(host)
    val portValid = parsedPort != null && SavedPrinter.isValidPort(parsedPort)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp)
    ) {
        Text(
            text = "Add Network Printer (TCP/IP)",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = "Raw ESC/POS over Wi-Fi or LAN (standard port 9100)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Auto LAN Scanner section
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Discover LAN Printers",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (lanScanState.subnetLabel != null) {
                                "Subnet ${lanScanState.subnetLabel} on port $effectiveScanPort"
                            } else {
                                "Scan active Wi-Fi / LAN subnet (port $effectiveScanPort)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    if (lanScanState.isScanning) {
                        OutlinedButton(onClick = onStopScan) {
                            Text("Stop")
                        }
                    } else {
                        FilledTonalButton(onClick = { onStartScan(effectiveScanPort) }) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Scan LAN")
                        }
                    }
                }

                if (lanScanState.isScanning) {
                    Spacer(modifier = Modifier.height(10.dp))
                    val progress = if (lanScanState.totalCount > 0) {
                        (lanScanState.scannedCount.toFloat() / lanScanState.totalCount.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Scanning ${lanScanState.subnetLabel ?: "LAN"} (${lanScanState.scannedCount}/${lanScanState.totalCount})...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!lanScanState.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = lanScanState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusRed
                    )
                }

                if (lanScanState.discoveredPrinters.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        lanScanState.discoveredPrinters.forEach { found ->
                            val endpointKey = "${found.host.lowercase()}:${found.port}"
                            val alreadyAdded = endpointKey in existingEndpoints
                            val isSelected = host.trim().equals(found.host, ignoreCase = true) &&
                                parsedPort == found.port

                            Surface(
                                onClick = {
                                    host = found.host
                                    portText = found.port.toString()
                                    testResult = null
                                    if (name.isBlank()) {
                                        name = "LAN Printer ${found.host.substringAfterLast('.')}"
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = if (isSelected) {
                                    BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
                                } else {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Router,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${found.host}:${found.port}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "Port ${found.port} open • ${found.latencyMs} ms",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (alreadyAdded) {
                                        SmallTagChip(
                                            label = "Added",
                                            containerColor = StatusGreen.copy(alpha = 0.16f),
                                            contentColor = StatusGreen
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (!lanScanState.isScanning && lanScanState.totalCount > 0 && lanScanState.errorMessage == null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No printers detected on port $effectiveScanPort. Enter the IP address manually below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Printer Name (e.g. Kitchen Printer)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = host,
                onValueChange = {
                    host = it
                    testResult = null
                },
                label = { Text("IP Address / Hostname") },
                placeholder = { Text("192.168.1.100") },
                singleLine = true,
                isError = host.isNotBlank() && !hostValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = portText,
                onValueChange = { input ->
                    if (input.length <= 5 && input.all { it.isDigit() }) {
                        portText = input
                        testResult = null
                    }
                },
                label = { Text("Port") },
                singleLine = true,
                isError = portText.isNotBlank() && !portValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(104.dp)
            )
        }

        if (host.isNotBlank() && !hostValid) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Enter a valid IPv4 address (e.g. 192.168.1.100) or hostname.",
                style = MaterialTheme.typography.bodySmall,
                color = StatusRed
            )
        } else if (portText.isNotBlank() && !portValid) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "TCP port must be between 1 and 65535 (default 9100).",
                style = MaterialTheme.typography.bodySmall,
                color = StatusRed
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Physical Paper Width (203 DPI)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))

        val widthOptions = listOf(PaperWidth.MM_58, PaperWidth.MM_80)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            widthOptions.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = paperWidth == option,
                    onClick = { paperWidth = option },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = widthOptions.size)
                ) {
                    Text("${option.label} (${option.dotsWidth} dots)")
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        SettingSwitchRow(
            icon = Icons.Rounded.ContentCut,
            title = "Auto-Cut Paper",
            subtitle = "Appends ESC/POS cut command (GS V 66 0)",
            checked = autoCutEnabled,
            onCheckedChange = { autoCutEnabled = it }
        )

        if (testResult != null) {
            val (ok, msg) = testResult!!
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = (if (ok) StatusGreen else StatusRed).copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(10.dp)
                ) {
                    Icon(
                        imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                        contentDescription = null,
                        tint = if (ok) StatusGreen else StatusRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ok) StatusGreen else StatusRed
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val p = parsedPort ?: SavedPrinter.DEFAULT_NETWORK_PORT
                    isTesting = true
                    testResult = null
                    onTestEndpoint(host.trim(), p) { ok, msg ->
                        isTesting = false
                        testResult = ok to msg
                    }
                },
                enabled = hostValid && portValid && !isTesting,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                if (isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Testing...")
                } else {
                    Text("Test Connection")
                }
            }

            Button(
                onClick = {
                    val safePort = parsedPort ?: SavedPrinter.DEFAULT_NETWORK_PORT
                    val finalName = name.trim().ifBlank { "${host.trim()}:$safePort" }
                    onAddPrinter(finalName, host.trim(), safePort, paperWidth, autoCutEnabled)
                },
                enabled = hostValid && portValid,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Text("Save Printer")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigurePrinterSheet(
    printer: SavedPrinter,
    onTestEndpoint: (host: String, port: Int, onResult: (Boolean, String) -> Unit) -> Unit,
    onSave: (SavedPrinter) -> Unit,
    onDelete: (String) -> Unit
) {
    var name by remember(printer.id) { mutableStateOf(printer.name) }
    var host by remember(printer.id) { mutableStateOf(printer.host.orEmpty()) }
    var portText by remember(printer.id) { mutableStateOf(printer.port.toString()) }
    var paperWidth by remember(printer.id) { mutableStateOf(printer.paperWidth) }
    var renderMode by remember(printer.id) { mutableStateOf(printer.renderMode) }
    var density by remember(printer.id) { mutableIntStateOf(printer.printDensity) }
    var printScalePercent by remember(printer.id) { mutableIntStateOf(printer.printScalePercent) }
    var useWidePaperForChrome by remember(printer.id) { mutableStateOf(printer.useWidePaperForChrome) }
    var smartAutoCrop by remember(printer.id) { mutableStateOf(printer.smartAutoCrop) }
    var compactVerticalSpacing by remember(printer.id) { mutableStateOf(printer.compactVerticalSpacing) }
    var feedLines by remember(printer.id) { mutableIntStateOf(printer.feedLinesAfterPrint) }
    var autoCutEnabled by remember(printer.id) { mutableStateOf(printer.autoCutEnabled) }
    var cashDrawerEnabled by remember(printer.id) { mutableStateOf(printer.cashDrawerEnabled) }

    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val parsedPort = portText.trim().toIntOrNull()
    val isNetwork = printer.connectionType == PrinterConnectionType.NETWORK
    val endpointValid = if (isNetwork) {
        SavedPrinter.isValidHost(host) && parsedPort != null && SavedPrinter.isValidPort(parsedPort)
    } else {
        true
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isNetwork) Icons.Rounded.Wifi else Icons.Rounded.Bluetooth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Printer Settings",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            SmallTagChip(
                label = if (isNetwork) "Network TCP/IP" else "Bluetooth SPP",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Printer Display Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (isNetwork) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = host,
                    onValueChange = {
                        host = it
                        testResult = null
                    },
                    label = { Text("IP Address / Hostname") },
                    singleLine = true,
                    isError = !SavedPrinter.isValidHost(host),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { input ->
                        if (input.length <= 5 && input.all { it.isDigit() }) {
                            portText = input
                            testResult = null
                        }
                    },
                    label = { Text("Port") },
                    singleLine = true,
                    isError = parsedPort == null || !SavedPrinter.isValidPort(parsedPort),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(104.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    val p = parsedPort ?: SavedPrinter.DEFAULT_NETWORK_PORT
                    isTesting = true
                    testResult = null
                    onTestEndpoint(host.trim(), p) { ok, msg ->
                        isTesting = false
                        testResult = ok to msg
                    }
                },
                enabled = endpointValid && !isTesting,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Testing TCP Connection...")
                } else {
                    Text("Test Connection (${host.trim()}:${parsedPort ?: printer.port})")
                }
            }

            if (testResult != null) {
                val (ok, msg) = testResult!!
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ok) StatusGreen else StatusRed
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bluetooth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = printer.bluetoothAddress.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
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
                    onClick = { paperWidth = option },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = widthOptions.size)
                ) {
                    Text("${option.label} (${option.dotsWidth} dots)")
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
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
                    onClick = { renderMode = option },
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

        Spacer(modifier = Modifier.height(14.dp))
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
            onValueChange = { density = it.roundToInt() },
            valueRange = 0f..100f
        )

        Spacer(modifier = Modifier.height(6.dp))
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
                printScalePercent = ((value / 5f).roundToInt() * 5).coerceIn(60, 100)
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
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
        Spacer(modifier = Modifier.height(12.dp))

        SettingSwitchRow(
            icon = Icons.Rounded.Language,
            title = "Web / Chrome Anti-Clip Mode (Standard Paper)",
            subtitle = "Reports A4/A5 paper to Chrome so wide HTML receipts (like Odoo POS) don't clip on the right, then auto-crops to fit your thermal paper.",
            checked = useWidePaperForChrome,
            onCheckedChange = { useWidePaperForChrome = it }
        )

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        Spacer(modifier = Modifier.height(12.dp))

        SettingSwitchRow(
            icon = Icons.Rounded.Crop,
            title = "Smart Auto-Crop Whitespace & Fit to Width",
            subtitle = "Trims Chrome page margins & trailing blank roll space so right-aligned prices never clip",
            checked = smartAutoCrop,
            onCheckedChange = { smartAutoCrop = it }
        )

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        Spacer(modifier = Modifier.height(12.dp))

        SettingSwitchRow(
            icon = Icons.Rounded.Compress,
            title = "Compact Receipt Spacing (Trim Empty Gaps)",
            subtitle = "Compresses tall blank gaps between receipt sections to save paper without distorting text or QR codes.",
            checked = compactVerticalSpacing,
            onCheckedChange = { compactVerticalSpacing = it }
        )

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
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
                        "$feedLines lines (~${feedLines * 4}mm blank feed)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(
                    onClick = { feedLines = (feedLines - 1).coerceAtLeast(0) },
                    enabled = feedLines > 0,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease feed lines")
                }
                Text(
                    text = feedLines.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                FilledTonalIconButton(
                    onClick = { feedLines = (feedLines + 1).coerceAtMost(10) },
                    enabled = feedLines < 10,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Increase feed lines")
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        SettingSwitchRow(
            icon = Icons.Rounded.ContentCut,
            title = "Auto-Cut Paper",
            subtitle = "Appends ESC/POS cut command (GS V 66 0) on supported cutters",
            checked = autoCutEnabled,
            onCheckedChange = { autoCutEnabled = it }
        )

        Spacer(modifier = Modifier.height(12.dp))
        SettingSwitchRow(
            icon = Icons.Rounded.PointOfSale,
            title = "Cash Drawer Kick",
            subtitle = "Sends RJ11 drawer pulse (ESC p 0 25 250) after each receipt",
            checked = cashDrawerEnabled,
            onCheckedChange = { cashDrawerEnabled = it }
        )

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = {
                val updated = printer.copy(
                    name = name.trim().ifBlank { printer.name },
                    host = if (isNetwork) host.trim() else printer.host,
                    port = if (isNetwork) (parsedPort ?: printer.port) else printer.port,
                    paperWidth = paperWidth,
                    printDensity = density,
                    renderMode = renderMode,
                    smartAutoCrop = smartAutoCrop,
                    useWidePaperForChrome = useWidePaperForChrome,
                    printScalePercent = printScalePercent,
                    compactVerticalSpacing = compactVerticalSpacing,
                    feedLinesAfterPrint = feedLines,
                    autoCutEnabled = autoCutEnabled,
                    cashDrawerEnabled = cashDrawerEnabled
                )
                onSave(updated)
            },
            enabled = endpointValid,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("Save Changes")
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = { confirmDelete = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusRed),
            border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
        ) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Remove Printer")
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Remove Printer?") },
            text = {
                Text("\"${printer.name}\" will be removed from WangDuoPrint and the Android Print dialog.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete(printer.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed)
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
internal fun SmallTagChip(
    label: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
internal fun SettingSwitchRow(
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
