package com.kyrozyn.wangduoprint.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kyrozyn.wangduoprint.WangDuoPrintApp
import com.kyrozyn.wangduoprint.data.preferences.PrintHistoryRepository
import com.kyrozyn.wangduoprint.data.preferences.SettingsRepository
import com.kyrozyn.wangduoprint.domain.model.PairedBluetoothDevice
import com.kyrozyn.wangduoprint.domain.model.PaperWidth
import com.kyrozyn.wangduoprint.domain.model.PrintJobLog
import com.kyrozyn.wangduoprint.domain.model.PrintJobStatus
import com.kyrozyn.wangduoprint.domain.model.PrintServiceState
import com.kyrozyn.wangduoprint.domain.model.PrintSource
import com.kyrozyn.wangduoprint.domain.model.PrinterConnectionState
import com.kyrozyn.wangduoprint.domain.model.PrinterSettings
import com.kyrozyn.wangduoprint.domain.model.RenderMode
import com.kyrozyn.wangduoprint.engine.bluetooth.BluetoothPermissionHelper
import com.kyrozyn.wangduoprint.engine.bluetooth.BluetoothPrinterManager
import com.kyrozyn.wangduoprint.engine.escpos.EscPosCommands
import com.kyrozyn.wangduoprint.engine.pdf.TestReceiptGenerator
import com.kyrozyn.wangduoprint.service.PrintServiceStatusChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class MainUiState(
    val settings: PrinterSettings = PrinterSettings(),
    val printServiceState: PrintServiceState = PrintServiceState.UNKNOWN_CHECK_SETTINGS,
    val hasBluetoothPermissions: Boolean = false,
    val hasLocationPermission: Boolean = true,
    val isBluetoothEnabled: Boolean = false,
    val connectionState: PrinterConnectionState = PrinterConnectionState.NOT_CONFIGURED,
    val pairedDevices: List<PairedBluetoothDevice> = emptyList(),
    val history: List<PrintJobLog> = emptyList(),
    val isTestPrinting: Boolean = false,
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
    val connectionOverride: PrinterConnectionState? = null,
    val isTestPrinting: Boolean = false,
    val snackbarMessage: String? = null
)

class MainViewModel(
    private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val printHistoryRepository: PrintHistoryRepository,
    private val bluetoothPrinterManager: BluetoothPrinterManager,
    private val printServiceStatusChecker: PrintServiceStatusChecker
) : ViewModel() {

    private val systemSnapshot = MutableStateFlow(SystemSnapshot())
    private val interactionState = MutableStateFlow(InteractionState())

    val uiState: StateFlow<MainUiState> = combine(
        settingsRepository.settingsFlow,
        printHistoryRepository.historyFlow,
        printServiceStatusChecker.isServiceBound,
        systemSnapshot,
        interactionState
    ) { settings, history, isServiceBound, snapshot, interaction ->
        val resolvedServiceState = if (isServiceBound) {
            PrintServiceState.ENABLED
        } else {
            snapshot.printServiceState
        }

        val resolvedConnectionState = when {
            settings.selectedPrinterAddress.isNullOrBlank() -> PrinterConnectionState.NOT_CONFIGURED
            !snapshot.hasBluetoothPermissions -> PrinterConnectionState.PERMISSION_REQUIRED
            !snapshot.isBluetoothEnabled -> PrinterConnectionState.BLUETOOTH_OFF
            interaction.connectionOverride != null -> interaction.connectionOverride
            snapshot.pairedDevices.any {
                it.address.equals(settings.selectedPrinterAddress, ignoreCase = true)
            } -> PrinterConnectionState.READY_PAIRED
            else -> PrinterConnectionState.OFFLINE
        }

        MainUiState(
            settings = settings,
            printServiceState = resolvedServiceState,
            hasBluetoothPermissions = snapshot.hasBluetoothPermissions,
            hasLocationPermission = snapshot.hasLocationPermission,
            isBluetoothEnabled = snapshot.isBluetoothEnabled,
            connectionState = resolvedConnectionState,
            pairedDevices = snapshot.pairedDevices,
            history = history,
            isTestPrinting = interaction.isTestPrinting,
            snackbarMessage = interaction.snackbarMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState()
    )

    init {
        refreshSystemState(probeConnection = false)
    }

    fun refreshSystemState(probeConnection: Boolean = false) {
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

            if (probeConnection) {
                probeSelectedPrinter(showFeedback = false)
            }
        }
    }

    fun refreshPairedDevices() {
        refreshSystemState(probeConnection = false)
    }

    fun selectPrinter(device: PairedBluetoothDevice) {
        viewModelScope.launch {
            settingsRepository.selectPrinter(device.address, device.name)
            interactionState.update {
                it.copy(
                    connectionOverride = null,
                    snackbarMessage = "Selected ${device.name} (${device.address})"
                )
            }
            probeSelectedPrinter(showFeedback = false)
        }
    }

    fun probeSelectedPrinter(showFeedback: Boolean = true) {
        viewModelScope.launch {
            val settings = settingsRepository.settingsFlow.first()
            val address = settings.selectedPrinterAddress
            if (address.isNullOrBlank()) {
                if (showFeedback) {
                    showSnackbar("Select a paired Bluetooth printer first.")
                }
                return@launch
            }

            interactionState.update { it.copy(connectionOverride = PrinterConnectionState.CHECKING) }
            val result = bluetoothPrinterManager.probeConnection(address)
            interactionState.update { state ->
                val message = if (showFeedback) {
                    when (result) {
                        PrinterConnectionState.CONNECTED -> "Connected to ${settings.selectedPrinterName ?: address}."
                        PrinterConnectionState.OFFLINE -> "Printer did not respond. Check power & Bluetooth range."
                        PrinterConnectionState.BLUETOOTH_OFF -> "Turn on Bluetooth to connect."
                        PrinterConnectionState.PERMISSION_REQUIRED -> "Grant Bluetooth permission first."
                        else -> state.snackbarMessage
                    }
                } else {
                    state.snackbarMessage
                }
                state.copy(connectionOverride = result, snackbarMessage = message)
            }
        }
    }

    fun setPaperWidth(paperWidth: PaperWidth) {
        viewModelScope.launch {
            settingsRepository.setPaperWidth(paperWidth)
        }
    }

    fun setRenderMode(renderMode: RenderMode) {
        viewModelScope.launch {
            settingsRepository.setRenderMode(renderMode)
        }
    }

    fun setPrintDensity(density: Int) {
        viewModelScope.launch {
            settingsRepository.setPrintDensity(density)
        }
    }

    fun setSmartAutoCrop(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setSmartAutoCrop(enabled)
        }
    }

    fun setUseWidePaperForChrome(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setUseWidePaperForChrome(enabled)
            showSnackbar(
                if (enabled) {
                    "Chrome Anti-Clip ON: Advertising A4/A5 wide paper."
                } else {
                    "Chrome Anti-Clip OFF: Advertising native thermal roll sizes."
                }
            )
        }
    }

    fun setPrintScalePercent(percent: Int) {
        viewModelScope.launch {
            settingsRepository.setPrintScalePercent(percent)
        }
    }

    fun setCompactVerticalSpacing(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setCompactVerticalSpacing(enabled)
        }
    }

    fun setFeedLines(lines: Int) {
        viewModelScope.launch {
            settingsRepository.setFeedLinesAfterPrint(lines)
        }
    }

    fun setAutoCut(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAutoCutEnabled(enabled)
        }
    }

    fun setCashDrawer(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setCashDrawerEnabled(enabled)
        }
    }

    fun runTestPrint() {
        if (interactionState.value.isTestPrinting) return

        viewModelScope.launch {
            val settings = settingsRepository.settingsFlow.first()
            val address = settings.selectedPrinterAddress

            if (address.isNullOrBlank()) {
                showSnackbar("Please select a Bluetooth thermal printer first.")
                return@launch
            }
            if (!BluetoothPermissionHelper.hasConnectPermission(appContext)) {
                showSnackbar("Bluetooth permission is required to test print.")
                return@launch
            }
            if (!bluetoothPrinterManager.isBluetoothEnabled()) {
                showSnackbar("Please turn on Bluetooth before test printing.")
                return@launch
            }

            interactionState.update {
                it.copy(isTestPrinting = true, connectionOverride = PrinterConnectionState.CHECKING)
            }

            val startTime = System.currentTimeMillis()
            val logId = UUID.randomUUID().toString()
            val printerName = settings.selectedPrinterName ?: address

            printHistoryRepository.recordJobStart(
                PrintJobLog(
                    id = logId,
                    timestampMillis = startTime,
                    documentName = "WangDuoPrint Test Receipt",
                    source = PrintSource.TEST_PRINT,
                    printerName = printerName,
                    printerAddress = address,
                    paperWidthMm = settings.paperWidth.widthMm,
                    pageCount = 1,
                    bytesSent = 0,
                    durationMs = 0L,
                    status = PrintJobStatus.PRINTING
                )
            )

            try {
                val (mono, debugSummary) = withContext(Dispatchers.Default) {
                    TestReceiptGenerator.generate(settings)
                }

                val jobPayload = withContext(Dispatchers.Default) {
                    EscPosCommands.buildPrintJob(
                        pages = listOf(mono),
                        feedLines = settings.feedLinesAfterPrint,
                        autoCut = settings.autoCutEnabled,
                        cashDrawer = settings.cashDrawerEnabled
                    )
                }

                val bytesSent = bluetoothPrinterManager.sendPrintJob(
                    macAddress = address,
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
                    debugInfo = "$debugSummary | ${bytesSent}B"
                )

                interactionState.update {
                    it.copy(
                        isTestPrinting = false,
                        connectionOverride = PrinterConnectionState.CONNECTED,
                        snackbarMessage = "Test print sent to $printerName (${bytesSent / 1024} KB)."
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

                interactionState.update {
                    it.copy(
                        isTestPrinting = false,
                        connectionOverride = PrinterConnectionState.OFFLINE,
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
                        printServiceStatusChecker = container.printServiceStatusChecker
                    ) as T
                }
            }
        }
    }
}
