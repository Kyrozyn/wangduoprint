package com.kyrozyn.wangduoprint.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kyrozyn.wangduoprint.WangDuoPrintApp
import com.kyrozyn.wangduoprint.data.preferences.PrintHistoryRepository
import com.kyrozyn.wangduoprint.data.preferences.SettingsRepository
import com.kyrozyn.wangduoprint.domain.model.DiscoveredNetworkPrinter
import com.kyrozyn.wangduoprint.domain.model.PairedBluetoothDevice
import com.kyrozyn.wangduoprint.domain.model.PaperWidth
import com.kyrozyn.wangduoprint.domain.model.PrintJobLog
import com.kyrozyn.wangduoprint.domain.model.PrintJobStatus
import com.kyrozyn.wangduoprint.domain.model.PrintServiceState
import com.kyrozyn.wangduoprint.domain.model.PrintSource
import com.kyrozyn.wangduoprint.domain.model.PrinterConnectionState
import com.kyrozyn.wangduoprint.domain.model.PrinterConnectionType
import com.kyrozyn.wangduoprint.domain.model.SavedPrinter
import com.kyrozyn.wangduoprint.engine.PrinterTransportManager
import com.kyrozyn.wangduoprint.engine.bluetooth.BluetoothPermissionHelper
import com.kyrozyn.wangduoprint.engine.bluetooth.BluetoothPrinterManager
import com.kyrozyn.wangduoprint.engine.escpos.EscPosCommands
import com.kyrozyn.wangduoprint.engine.network.NetworkPrinterManager
import com.kyrozyn.wangduoprint.engine.pdf.TestReceiptGenerator
import com.kyrozyn.wangduoprint.service.PrintServiceStatusChecker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class LanScanState(
    val isScanning: Boolean = false,
    val scannedCount: Int = 0,
    val totalCount: Int = 0,
    val subnetLabel: String? = null,
    val discoveredPrinters: List<DiscoveredNetworkPrinter> = emptyList(),
    val errorMessage: String? = null
)

data class MainUiState(
    val printers: List<SavedPrinter> = emptyList(),
    val connectionStates: Map<String, PrinterConnectionState> = emptyMap(),
    val printingPrinterIds: Set<String> = emptySet(),
    val lanScanState: LanScanState = LanScanState(),
    val printServiceState: PrintServiceState = PrintServiceState.UNKNOWN_CHECK_SETTINGS,
    val hasBluetoothPermissions: Boolean = false,
    val hasLocationPermission: Boolean = true,
    val isBluetoothEnabled: Boolean = false,
    val pairedDevices: List<PairedBluetoothDevice> = emptyList(),
    val history: List<PrintJobLog> = emptyList(),
    val snackbarMessage: String? = null
)

private data class SystemSnapshot(
    val printServiceState: PrintServiceState = PrintServiceState.UNKNOWN_CHECK_SETTINGS,
    val hasBluetoothPermissions: Boolean = false,
    val hasLocationPermission: Boolean = true,
    val isBluetoothEnabled: Boolean = false,
    val pairedDevices: List<PairedBluetoothDevice> = emptyList()
)

private data class InteractionState(
    val connectionOverrides: Map<String, PrinterConnectionState> = emptyMap(),
    val printingPrinterIds: Set<String> = emptySet(),
    val lanScanState: LanScanState = LanScanState(),
    val snackbarMessage: String? = null
)

class MainViewModel(
    private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val printHistoryRepository: PrintHistoryRepository,
    private val bluetoothPrinterManager: BluetoothPrinterManager,
    private val networkPrinterManager: NetworkPrinterManager,
    private val printerTransportManager: PrinterTransportManager,
    private val printServiceStatusChecker: PrintServiceStatusChecker
) : ViewModel() {

    private val systemSnapshot = MutableStateFlow(SystemSnapshot())
    private val interactionState = MutableStateFlow(InteractionState())
    private var lanScanJob: Job? = null

    val uiState: StateFlow<MainUiState> = combine(
        settingsRepository.printersFlow,
        printHistoryRepository.historyFlow,
        printServiceStatusChecker.isServiceBound,
        systemSnapshot,
        interactionState
    ) { printers, history, isServiceBound, snapshot, interaction ->
        val resolvedServiceState = if (isServiceBound) {
            PrintServiceState.ENABLED
        } else {
            snapshot.printServiceState
        }

        val resolvedConnectionStates = printers.associate { printer ->
            val override = interaction.connectionOverrides[printer.id]
            val state = when (printer.connectionType) {
                PrinterConnectionType.NETWORK -> when {
                    override != null -> override
                    !SavedPrinter.isValidHost(printer.host.orEmpty()) ||
                        !SavedPrinter.isValidPort(printer.port) -> PrinterConnectionState.NOT_CONFIGURED
                    else -> PrinterConnectionState.READY_CONFIGURED
                }
                PrinterConnectionType.BLUETOOTH -> when {
                    printer.bluetoothAddress.isNullOrBlank() -> PrinterConnectionState.NOT_CONFIGURED
                    !snapshot.hasBluetoothPermissions -> PrinterConnectionState.PERMISSION_REQUIRED
                    !snapshot.isBluetoothEnabled -> PrinterConnectionState.BLUETOOTH_OFF
                    override != null -> override
                    snapshot.pairedDevices.any {
                        it.address.equals(printer.bluetoothAddress, ignoreCase = true)
                    } -> PrinterConnectionState.READY_PAIRED
                    else -> PrinterConnectionState.OFFLINE
                }
            }
            printer.id to state
        }

        MainUiState(
            printers = printers,
            connectionStates = resolvedConnectionStates,
            printingPrinterIds = interaction.printingPrinterIds,
            lanScanState = interaction.lanScanState,
            printServiceState = resolvedServiceState,
            hasBluetoothPermissions = snapshot.hasBluetoothPermissions,
            hasLocationPermission = snapshot.hasLocationPermission,
            isBluetoothEnabled = snapshot.isBluetoothEnabled,
            pairedDevices = snapshot.pairedDevices,
            history = history,
            snackbarMessage = interaction.snackbarMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState()
    )

    init {
        viewModelScope.launch {
            settingsRepository.migrateLegacyIfNeeded()
        }
        refreshSystemState()
    }

    fun refreshSystemState() {
        viewModelScope.launch {
            val hasConnectPerm = BluetoothPermissionHelper.hasConnectPermission(appContext)
            val hasLocationPerm = BluetoothPermissionHelper.hasLocationPermission(appContext)
            val btEnabled = bluetoothPrinterManager.isBluetoothEnabled()
            val paired = if (hasConnectPerm) {
                withContext(Dispatchers.IO) { bluetoothPrinterManager.getPairedDevices() }
            } else {
                emptyList()
            }
            val serviceState = printServiceStatusChecker.checkStatus(appContext)

            systemSnapshot.value = SystemSnapshot(
                printServiceState = serviceState,
                hasBluetoothPermissions = hasConnectPerm,
                hasLocationPermission = hasLocationPerm,
                isBluetoothEnabled = btEnabled,
                pairedDevices = paired
            )
        }
    }

    fun refreshPairedDevices() {
        refreshSystemState()
    }

    fun addBluetoothPrinter(
        device: PairedBluetoothDevice,
        customName: String,
        paperWidth: PaperWidth
    ) {
        viewModelScope.launch {
            val cleanName = customName.trim().ifBlank { device.name }
            val newPrinter = SavedPrinter(
                name = cleanName,
                connectionType = PrinterConnectionType.BLUETOOTH,
                bluetoothAddress = device.address,
                paperWidth = paperWidth,
                autoCutEnabled = false,
                feedLinesAfterPrint = 4
            )
            settingsRepository.savePrinter(newPrinter)
            interactionState.update { state ->
                state.copy(
                    connectionOverrides = state.connectionOverrides - newPrinter.id,
                    snackbarMessage = "Added Bluetooth printer: ${newPrinter.name}"
                )
            }
            probePrinter(newPrinter, showFeedback = false)
        }
    }

    fun addNetworkPrinter(
        name: String,
        host: String,
        port: Int,
        paperWidth: PaperWidth,
        autoCutEnabled: Boolean
    ) {
        val trimmedHost = host.trim()
        if (!SavedPrinter.isValidHost(trimmedHost)) {
            showSnackbar("Invalid IP address or hostname: $host")
            return
        }
        if (!SavedPrinter.isValidPort(port)) {
            showSnackbar("Invalid TCP port: $port (must be 1–65535)")
            return
        }

        viewModelScope.launch {
            val cleanName = name.trim().ifBlank { "$trimmedHost:$port" }
            val newPrinter = SavedPrinter(
                name = cleanName,
                connectionType = PrinterConnectionType.NETWORK,
                host = trimmedHost,
                port = port,
                paperWidth = paperWidth,
                autoCutEnabled = autoCutEnabled,
                feedLinesAfterPrint = 4
            )
            settingsRepository.savePrinter(newPrinter)
            interactionState.update { state ->
                state.copy(
                    connectionOverrides = state.connectionOverrides - newPrinter.id,
                    snackbarMessage = "Added Network printer: ${newPrinter.name} (${newPrinter.endpointLabel})"
                )
            }
            probePrinter(newPrinter, showFeedback = false)
        }
    }

    fun updatePrinter(printer: SavedPrinter) {
        viewModelScope.launch {
            settingsRepository.savePrinter(printer)
            interactionState.update { state ->
                state.copy(
                    connectionOverrides = state.connectionOverrides - printer.id,
                    snackbarMessage = "Saved settings for ${printer.name}"
                )
            }
        }
    }

    fun deletePrinter(printerId: String) {
        viewModelScope.launch {
            val targetName = uiState.value.printers.firstOrNull { it.id == printerId }?.name
            settingsRepository.deletePrinter(printerId)
            interactionState.update { state ->
                state.copy(
                    connectionOverrides = state.connectionOverrides - printerId,
                    snackbarMessage = if (targetName != null) {
                        "Removed printer $targetName"
                    } else {
                        "Removed printer"
                    }
                )
            }
        }
    }

    fun probePrinter(printer: SavedPrinter, showFeedback: Boolean = true) {
        viewModelScope.launch {
            interactionState.update { state ->
                state.copy(connectionOverrides = state.connectionOverrides + (printer.id to PrinterConnectionState.CHECKING))
            }

            val result = printerTransportManager.probeConnection(printer)
            interactionState.update { state ->
                val message = if (showFeedback) {
                    when (result) {
                        PrinterConnectionState.CONNECTED ->
                            "Connected to ${printer.name} (${printer.endpointLabel})."
                        PrinterConnectionState.OFFLINE ->
                            if (printer.connectionType == PrinterConnectionType.NETWORK) {
                                "No response from ${printer.endpointLabel}. Check IP, port, Wi-Fi/LAN, and printer power."
                            } else {
                                "Printer did not respond. Check power & Bluetooth range."
                            }
                        PrinterConnectionState.BLUETOOTH_OFF ->
                            "Turn on Bluetooth to connect."
                        PrinterConnectionState.PERMISSION_REQUIRED ->
                            "Grant Bluetooth permission first."
                        PrinterConnectionState.NOT_CONFIGURED ->
                            "Printer address or IP configuration is invalid."
                        else -> state.snackbarMessage
                    }
                } else {
                    state.snackbarMessage
                }

                state.copy(
                    connectionOverrides = state.connectionOverrides + (printer.id to result),
                    snackbarMessage = message
                )
            }
        }
    }

    fun testNetworkEndpoint(
        host: String,
        port: Int,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        val trimmedHost = host.trim()
        if (!SavedPrinter.isValidHost(trimmedHost)) {
            onResult(false, "Enter a valid IPv4 address or hostname first.")
            return
        }
        if (!SavedPrinter.isValidPort(port)) {
            onResult(false, "Port must be between 1 and 65535.")
            return
        }

        viewModelScope.launch {
            val result = networkPrinterManager.probeConnection(trimmedHost, port, timeoutMs = 2_500L)
            if (result == PrinterConnectionState.CONNECTED) {
                onResult(true, "Reachable at $trimmedHost:$port")
            } else {
                onResult(false, "Cannot connect to $trimmedHost:$port. Check Wi-Fi, IP, port & power.")
            }
        }
    }

    fun startLanScan(port: Int = SavedPrinter.DEFAULT_NETWORK_PORT) {
        if (!SavedPrinter.isValidPort(port)) {
            interactionState.update { state ->
                state.copy(
                    lanScanState = state.lanScanState.copy(
                        isScanning = false,
                        errorMessage = "TCP port must be between 1 and 65535."
                    )
                )
            }
            return
        }

        lanScanJob?.cancel()
        val subnetPrefix = networkPrinterManager.detectLocalIpv4SubnetPrefix()?.first
        interactionState.update { state ->
            state.copy(
                lanScanState = LanScanState(
                    isScanning = true,
                    scannedCount = 0,
                    totalCount = 253,
                    subnetLabel = subnetPrefix?.let { "$it.x" },
                    discoveredPrinters = emptyList(),
                    errorMessage = null
                )
            )
        }

        lanScanJob = viewModelScope.launch {
            try {
                val results = networkPrinterManager.scanLanPrinters(
                    port = port,
                    onProgress = { scanned, total ->
                        if (scanned == total || scanned == 0 || scanned % 10 == 0) {
                            interactionState.update { state ->
                                state.copy(
                                    lanScanState = state.lanScanState.copy(
                                        scannedCount = scanned,
                                        totalCount = total
                                    )
                                )
                            }
                        }
                    }
                )
                interactionState.update { state ->
                    state.copy(
                        lanScanState = state.lanScanState.copy(
                            isScanning = false,
                            scannedCount = state.lanScanState.totalCount,
                            discoveredPrinters = results,
                            errorMessage = null
                        )
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                interactionState.update { state ->
                    state.copy(
                        lanScanState = state.lanScanState.copy(
                            isScanning = false,
                            errorMessage = t.message ?: "Failed to scan local network."
                        )
                    )
                }
            }
        }
    }

    fun stopLanScan() {
        lanScanJob?.cancel()
        lanScanJob = null
        interactionState.update { state ->
            state.copy(lanScanState = state.lanScanState.copy(isScanning = false))
        }
    }

    fun clearLanScanFeedback() {
        interactionState.update { state ->
            state.copy(lanScanState = LanScanState())
        }
    }

    fun runTestPrint(printer: SavedPrinter) {
        if (printer.id in interactionState.value.printingPrinterIds) return

        when (printer.connectionType) {
            PrinterConnectionType.BLUETOOTH -> {
                if (printer.bluetoothAddress.isNullOrBlank()) {
                    showSnackbar("Bluetooth MAC address is missing for ${printer.name}.")
                    return
                }
                if (!BluetoothPermissionHelper.hasConnectPermission(appContext)) {
                    showSnackbar("Bluetooth permission is required to print to ${printer.name}.")
                    return
                }
                if (!bluetoothPrinterManager.isBluetoothEnabled()) {
                    showSnackbar("Turn on Bluetooth before printing to ${printer.name}.")
                    return
                }
            }
            PrinterConnectionType.NETWORK -> {
                if (!SavedPrinter.isValidHost(printer.host.orEmpty()) || !SavedPrinter.isValidPort(printer.port)) {
                    showSnackbar("Invalid IP/port configured for ${printer.name}.")
                    return
                }
            }
        }

        viewModelScope.launch {
            interactionState.update { state ->
                state.copy(
                    printingPrinterIds = state.printingPrinterIds + printer.id,
                    connectionOverrides = state.connectionOverrides + (printer.id to PrinterConnectionState.CHECKING)
                )
            }

            val startTime = System.currentTimeMillis()
            val logId = UUID.randomUUID().toString()
            val settings = printer.toPrinterSettings()
            val linkPrefix = if (printer.connectionType == PrinterConnectionType.NETWORK) "LAN" else "BT"
            val linkLabel = "$linkPrefix ${printer.endpointLabel}"

            printHistoryRepository.recordJobStart(
                PrintJobLog(
                    id = logId,
                    timestampMillis = startTime,
                    documentName = "WangDuoPrint Test Receipt",
                    source = PrintSource.TEST_PRINT,
                    connectionType = printer.connectionType,
                    printerName = printer.name,
                    printerAddress = printer.endpointLabel.ifBlank { null },
                    paperWidthMm = settings.paperWidth.widthMm,
                    pageCount = 1,
                    bytesSent = 0,
                    durationMs = 0L,
                    status = PrintJobStatus.PRINTING
                )
            )

            try {
                val (mono, debugSummary) = withContext(Dispatchers.Default) {
                    TestReceiptGenerator.generate(settings = settings, connectionLabel = linkLabel)
                }

                val jobPayload = withContext(Dispatchers.Default) {
                    EscPosCommands.buildPrintJob(
                        pages = listOf(mono),
                        feedLines = settings.feedLinesAfterPrint,
                        autoCut = settings.autoCutEnabled,
                        cashDrawer = settings.cashDrawerEnabled
                    )
                }

                val bytesSent = printerTransportManager.sendPrintJob(
                    printer = printer,
                    job = jobPayload,
                    copies = 1
                )

                val durationMs = System.currentTimeMillis() - startTime
                printHistoryRepository.updateJobResult(
                    id = logId,
                    status = PrintJobStatus.SUCCESS,
                    pageCount = 1,
                    bytesSent = bytesSent,
                    durationMs = durationMs,
                    errorMessage = null,
                    debugInfo = "$debugSummary | ${printer.connectionType.name} | ${bytesSent}B"
                )

                interactionState.update { state ->
                    state.copy(
                        printingPrinterIds = state.printingPrinterIds - printer.id,
                        connectionOverrides = state.connectionOverrides + (printer.id to PrinterConnectionState.CONNECTED),
                        snackbarMessage = "Test print sent to ${printer.name} (${bytesSent / 1024} KB)."
                    )
                }
            } catch (t: Throwable) {
                val durationMs = System.currentTimeMillis() - startTime
                val reason = t.message?.takeIf { it.isNotBlank() } ?: "Test print failed."
                printHistoryRepository.updateJobResult(
                    id = logId,
                    status = PrintJobStatus.FAILED,
                    durationMs = durationMs,
                    errorMessage = reason
                )

                interactionState.update { state ->
                    state.copy(
                        printingPrinterIds = state.printingPrinterIds - printer.id,
                        connectionOverrides = state.connectionOverrides + (printer.id to PrinterConnectionState.OFFLINE),
                        snackbarMessage = reason
                    )
                }
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            printHistoryRepository.clearHistory()
            showSnackbar("Print history cleared.")
        }
    }

    fun showSnackbar(message: String) {
        interactionState.update { it.copy(snackbarMessage = message) }
    }

    fun consumeSnackbar() {
        interactionState.update { it.copy(snackbarMessage = null) }
    }

    override fun onCleared() {
        lanScanJob?.cancel()
        super.onCleared()
    }

    companion object {
        fun factory(app: WangDuoPrintApp): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val container = app.container
                    return MainViewModel(
                        appContext = app,
                        settingsRepository = container.settingsRepository,
                        printHistoryRepository = container.printHistoryRepository,
                        bluetoothPrinterManager = container.bluetoothPrinterManager,
                        networkPrinterManager = container.networkPrinterManager,
                        printerTransportManager = container.printerTransportManager,
                        printServiceStatusChecker = container.printServiceStatusChecker
                    ) as T
                }
            }
        }
    }
}
