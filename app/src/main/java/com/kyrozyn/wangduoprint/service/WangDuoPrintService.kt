package com.kyrozyn.wangduoprint.service

import android.bluetooth.BluetoothAdapter
import android.os.Build
import android.print.PrintAttributes
import android.print.PrintJobId
import android.print.PrinterCapabilitiesInfo
import android.print.PrinterId
import android.print.PrinterInfo
import android.printservice.PrintJob
import android.printservice.PrintService
import android.printservice.PrinterDiscoverySession
import com.kyrozyn.wangduoprint.R
import com.kyrozyn.wangduoprint.WangDuoPrintApp
import com.kyrozyn.wangduoprint.domain.model.PaperWidth
import com.kyrozyn.wangduoprint.domain.model.PrintJobLog
import com.kyrozyn.wangduoprint.domain.model.PrintJobStatus
import com.kyrozyn.wangduoprint.domain.model.PrintSource
import com.kyrozyn.wangduoprint.domain.model.PrinterSettings
import com.kyrozyn.wangduoprint.engine.bluetooth.BluetoothPermissionHelper
import com.kyrozyn.wangduoprint.engine.escpos.EscPosCommands
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class WangDuoPrintService : PrintService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val activeJobs = ConcurrentHashMap<PrintJobId, Job>()

    private val appContainer by lazy {
        (application as WangDuoPrintApp).container
    }

    override fun onConnected() {
        super.onConnected()
        appContainer.printServiceStatusChecker.onServiceConnected()
    }

    override fun onDisconnected() {
        appContainer.printServiceStatusChecker.onServiceDisconnected()
        super.onDisconnected()
    }

    override fun onDestroy() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onCreatePrinterDiscoverySession(): PrinterDiscoverySession {
        return WangDuoPrinterDiscoverySession()
    }

    override fun onPrintJobQueued(printJob: PrintJob) {
        val jobId = printJob.id
        val docPfd = printJob.document.data
        val jobLabel = printJob.info.label?.takeIf { it.isNotBlank() } ?: "Chrome / POS Receipt"
        val copies = printJob.info.copies.coerceAtLeast(1)
        val targetPrinterLocalId = printJob.info.printerId?.localId
        val selectedMediaId = printJob.info.attributes.mediaSize?.id

        if (docPfd == null) {
            if (!printJob.isFailed && !printJob.isCompleted && !printJob.isCancelled) {
                printJob.fail("No PDF document data was provided by the printing app.")
            }
            serviceScope.launch {
                val settings = appContainer.settingsRepository.settingsFlow.first()
                appContainer.printHistoryRepository.recordJobStart(
                    PrintJobLog(
                        id = UUID.randomUUID().toString(),
                        timestampMillis = System.currentTimeMillis(),
                        documentName = jobLabel,
                        source = PrintSource.SYSTEM_PRINT_SERVICE,
                        printerName = settings.selectedPrinterName ?: "Unconfigured",
                        printerAddress = settings.selectedPrinterAddress,
                        paperWidthMm = settings.paperWidth.widthMm,
                        pageCount = 0,
                        bytesSent = 0,
                        durationMs = 0L,
                        status = PrintJobStatus.FAILED,
                        errorMessage = "No PDF document data received."
                    )
                )
            }
            return
        }

        if (printJob.isQueued) {
            printJob.start()
        }

        val job = serviceScope.launch {
            val startTime = System.currentTimeMillis()
            val logId = UUID.randomUUID().toString()
            val settings = appContainer.settingsRepository.settingsFlow.first()

            val effectivePaperWidth = resolvePaperWidth(selectedMediaId, settings)
            val resolvedAddress = resolveTargetAddress(targetPrinterLocalId, settings.selectedPrinterAddress)
            val resolvedName = resolveTargetName(
                resolvedAddress = resolvedAddress,
                configuredAddress = settings.selectedPrinterAddress,
                configuredName = settings.selectedPrinterName
            )

            appContainer.printHistoryRepository.recordJobStart(
                PrintJobLog(
                    id = logId,
                    timestampMillis = startTime,
                    documentName = jobLabel,
                    source = PrintSource.SYSTEM_PRINT_SERVICE,
                    printerName = resolvedName,
                    printerAddress = resolvedAddress,
                    paperWidthMm = effectivePaperWidth.widthMm,
                    pageCount = 0,
                    bytesSent = 0,
                    durationMs = 0L,
                    status = PrintJobStatus.PRINTING
                )
            )

            if (resolvedAddress.isNullOrBlank()) {
                runCatching { docPfd.close() }
                val err = "No Bluetooth thermal printer selected. Open WangDuoPrint to pick your printer."
                if (!printJob.isFailed && !printJob.isCompleted && !printJob.isCancelled) {
                    printJob.fail(err)
                }
                appContainer.printHistoryRepository.updateJobResult(
                    id = logId,
                    status = PrintJobStatus.FAILED,
                    durationMs = System.currentTimeMillis() - startTime,
                    errorMessage = err
                )
                return@launch
            }

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    printJob.setStatus("Rasterizing receipt PDF...")
                    printJob.setProgress(0.1f)
                }

                val rasterized = appContainer.pdfReceiptRasterizer.rasterize(
                    pfd = docPfd,
                    settings = settings,
                    overridePaperWidth = effectivePaperWidth
                )

                val payload = withContext(Dispatchers.Default) {
                    EscPosCommands.buildPrintJobPayload(
                        pages = rasterized.pages,
                        feedLines = settings.feedLinesAfterPrint,
                        autoCut = settings.autoCutEnabled,
                        cashDrawer = settings.cashDrawerEnabled
                    )
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    printJob.setStatus("Printing to $resolvedName...")
                    printJob.setProgress(0.25f)
                }

                val bytesSent = appContainer.bluetoothPrinterManager.sendEscPosData(
                    macAddress = resolvedAddress,
                    payload = payload,
                    copies = copies,
                    onProgress = { txProgress ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            serviceScope.launch {
                                if (printJob.isStarted) {
                                    printJob.setProgress(0.25f + txProgress * 0.75f)
                                }
                            }
                        }
                    }
                )

                val durationMs = System.currentTimeMillis() - startTime
                if (!printJob.isCompleted && !printJob.isCancelled && !printJob.isFailed) {
                    printJob.complete()
                }

                val debugInfo = "${rasterized.debugSummary} | copies=$copies | ${bytesSent}B"
                appContainer.printHistoryRepository.updateJobResult(
                    id = logId,
                    status = PrintJobStatus.SUCCESS,
                    pageCount = rasterized.pages.size,
                    bytesSent = bytesSent,
                    durationMs = durationMs,
                    errorMessage = null,
                    debugInfo = debugInfo
                )
            } catch (ce: CancellationException) {
                withContext(NonCancellable + Dispatchers.Main.immediate) {
                    runCatching { docPfd.close() }
                    if (!printJob.isCancelled && !printJob.isCompleted && !printJob.isFailed) {
                        printJob.cancel()
                    }
                    appContainer.printHistoryRepository.updateJobResult(
                        id = logId,
                        status = PrintJobStatus.CANCELED,
                        durationMs = System.currentTimeMillis() - startTime,
                        errorMessage = "Print job canceled."
                    )
                }
                throw ce
            } catch (t: Throwable) {
                val durationMs = System.currentTimeMillis() - startTime
                val reason = t.message?.takeIf { it.isNotBlank() } ?: "Failed to print to thermal printer."
                withContext(NonCancellable + Dispatchers.Main.immediate) {
                    runCatching { docPfd.close() }
                    if (!printJob.isFailed && !printJob.isCompleted && !printJob.isCancelled) {
                        printJob.fail(reason)
                    }
                    appContainer.printHistoryRepository.updateJobResult(
                        id = logId,
                        status = PrintJobStatus.FAILED,
                        durationMs = durationMs,
                        errorMessage = reason
                    )
                }
            } finally {
                activeJobs.remove(jobId)
            }
        }

        activeJobs[jobId] = job
    }

    override fun onRequestCancelPrintJob(printJob: PrintJob) {
        val jobId = printJob.id
        activeJobs[jobId]?.cancel()
        if (!printJob.isCancelled && !printJob.isCompleted && !printJob.isFailed) {
            printJob.cancel()
        }
    }

    private fun resolvePaperWidth(mediaId: String?, settings: PrinterSettings): PaperWidth {
        if (settings.useWidePaperForChrome) {
            return settings.paperWidth
        }
        return when {
            mediaId?.startsWith(MEDIA_PREFIX_80MM) == true -> PaperWidth.MM_80
            mediaId?.startsWith(MEDIA_PREFIX_58MM) == true -> PaperWidth.MM_58
            else -> settings.paperWidth
        }
    }

    private fun resolveTargetAddress(localId: String?, configuredAddress: String?): String? {
        if (!localId.isNullOrBlank() &&
            localId != UNCONFIGURED_PRINTER_ID &&
            BluetoothAdapter.checkBluetoothAddress(localId)
        ) {
            return localId
        }
        return configuredAddress
    }

    private fun resolveTargetName(
        resolvedAddress: String?,
        configuredAddress: String?,
        configuredName: String?
    ): String {
        if (resolvedAddress == null) return "Unconfigured"
        if (resolvedAddress.equals(configuredAddress, ignoreCase = true) && !configuredName.isNullOrBlank()) {
            return configuredName
        }
        val paired = appContainer.bluetoothPrinterManager.getPairedDevices()
            .firstOrNull { it.address.equals(resolvedAddress, ignoreCase = true) }
        return paired?.name ?: configuredName ?: resolvedAddress
    }

    private inner class WangDuoPrinterDiscoverySession : PrinterDiscoverySession() {
        private var settingsObserverJob: Job? = null
        private val publishedPrinterIds = LinkedHashSet<PrinterId>()
        private var lastCapabilitiesSignature: Pair<Boolean, PaperWidth>? = null
        private var isSessionDestroyed: Boolean = false

        override fun onStartPrinterDiscovery(priorityList: MutableList<PrinterId>) {
            ensureSettingsObserver()
        }

        override fun onStopPrinterDiscovery() = Unit

        override fun onValidatePrinters(printerIds: MutableList<PrinterId>) {
            ensureSettingsObserver()
            refreshOnce()
        }

        override fun onStartPrinterStateTracking(printerId: PrinterId) {
            ensureSettingsObserver()
            refreshOnce()
        }

        override fun onStopPrinterStateTracking(printerId: PrinterId) = Unit

        override fun onDestroy() {
            isSessionDestroyed = true
            settingsObserverJob?.cancel()
            settingsObserverJob = null
        }

        private fun ensureSettingsObserver() {
            if (isSessionDestroyed) return
            if (settingsObserverJob?.isActive == true) return
            settingsObserverJob = serviceScope.launch {
                appContainer.settingsRepository.settingsFlow.collect { settings ->
                    if (!isSessionDestroyed) {
                        publishPrinters(settings)
                    }
                }
            }
        }

        private fun refreshOnce() {
            if (isSessionDestroyed) return
            serviceScope.launch {
                val settings = appContainer.settingsRepository.settingsFlow.first()
                if (!isSessionDestroyed) {
                    publishPrinters(settings)
                }
            }
        }

        private fun publishPrinters(settings: PrinterSettings) {
            if (isSessionDestroyed) return

            val btManager = appContainer.bluetoothPrinterManager
            val hasPermission = BluetoothPermissionHelper.hasConnectPermission(this@WangDuoPrintService)
            val btEnabled = btManager.isBluetoothEnabled()
            val printers = mutableListOf<PrinterInfo>()
            val addedAddresses = HashSet<String>()
            val modeLabel = if (settings.useWidePaperForChrome) "Chrome Anti-Clip" else "Native Roll"

            // 1. User's configured primary Bluetooth printer
            val selectedAddress = settings.selectedPrinterAddress
            if (!selectedAddress.isNullOrBlank()) {
                val printerId = generatePrinterId(selectedAddress)
                val name = settings.selectedPrinterName ?: "WangDuoPrint Printer"
                val (status, description) = when {
                    !hasPermission -> PrinterInfo.STATUS_UNAVAILABLE to
                        "Open WangDuoPrint to grant Bluetooth permission"
                    !btEnabled -> PrinterInfo.STATUS_UNAVAILABLE to
                        "Turn on Bluetooth to print"
                    else -> PrinterInfo.STATUS_IDLE to
                        "${settings.paperWidth.label} ($modeLabel) • $selectedAddress"
                }

                printers.add(
                    PrinterInfo.Builder(printerId, name, status)
                        .setDescription(description)
                        .setCapabilities(buildCapabilities(printerId, settings))
                        .build()
                )
                addedAddresses.add(selectedAddress.uppercase())
            }

            // 2. Additional paired thermal printer candidates so Chrome lists them dynamically
            if (hasPermission) {
                val pairedThermal = btManager.getPairedDevices().filter { it.isLikelyThermalPrinter }
                for (device in pairedThermal) {
                    if (addedAddresses.contains(device.address.uppercase())) continue
                    val printerId = generatePrinterId(device.address)
                    val status = if (btEnabled) PrinterInfo.STATUS_IDLE else PrinterInfo.STATUS_UNAVAILABLE
                    val description = if (btEnabled) {
                        "${settings.paperWidth.label} ($modeLabel) • Paired (${device.address})"
                    } else {
                        "Turn on Bluetooth to print"
                    }
                    printers.add(
                        PrinterInfo.Builder(printerId, device.name, status)
                            .setDescription(description)
                            .setCapabilities(buildCapabilities(printerId, settings))
                            .build()
                    )
                    addedAddresses.add(device.address.uppercase())
                }
            }

            // 3. Fallback placeholder if no configured or paired thermal printer exists yet
            if (printers.isEmpty()) {
                val fallbackId = generatePrinterId(UNCONFIGURED_PRINTER_ID)
                val description = if (!hasPermission) {
                    "Open WangDuoPrint to grant Bluetooth permission"
                } else {
                    "Open WangDuoPrint to select your Bluetooth printer"
                }
                printers.add(
                    PrinterInfo.Builder(fallbackId, "WangDuoPrint (Select Printer)", PrinterInfo.STATUS_UNAVAILABLE)
                        .setDescription(description)
                        .setCapabilities(buildCapabilities(fallbackId, settings))
                        .build()
                )
            }

            val signature = settings.useWidePaperForChrome to settings.paperWidth
            val capabilitiesChanged = lastCapabilitiesSignature != null && lastCapabilitiesSignature != signature
            lastCapabilitiesSignature = signature

            if (capabilitiesChanged && publishedPrinterIds.isNotEmpty()) {
                // Force Android Print Spooler to drop stale cached MediaSize defaults cleanly
                removePrinters(publishedPrinterIds.toList())
                publishedPrinterIds.clear()
            } else {
                val newIds = printers.map { it.id }.toSet()
                val toRemove = publishedPrinterIds.filterNot { it in newIds }
                if (toRemove.isNotEmpty()) {
                    removePrinters(toRemove)
                }
            }

            addPrinters(printers)
            publishedPrinterIds.clear()
            publishedPrinterIds.addAll(printers.map { it.id })
        }

        private fun buildCapabilities(
            printerId: PrinterId,
            settings: PrinterSettings
        ): PrinterCapabilitiesInfo {
            val resolution203 = PrintAttributes.Resolution(
                "THERMAL_203DPI",
                getString(R.string.resolution_203dpi),
                203,
                203
            )

            val builder = PrinterCapabilitiesInfo.Builder(printerId)
                .addResolution(resolution203, true)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .setColorModes(
                    PrintAttributes.COLOR_MODE_MONOCHROME,
                    PrintAttributes.COLOR_MODE_MONOCHROME
                )
                .setDuplexModes(
                    PrintAttributes.DUPLEX_MODE_NONE,
                    PrintAttributes.DUPLEX_MODE_NONE
                )

            if (settings.useWidePaperForChrome) {
                builder
                    .addMediaSize(PrintAttributes.MediaSize.ISO_A4, true)
                    .addMediaSize(PrintAttributes.MediaSize.ISO_A5, false)
                    .addMediaSize(PrintAttributes.MediaSize.NA_LETTER, false)
            } else {
                val defaultWidth = settings.paperWidth
                val media58Roll = PrintAttributes.MediaSize(
                    "${MEDIA_PREFIX_58MM}_ROLL",
                    getString(R.string.media_58mm_roll),
                    PaperWidth.MM_58.mediaWidthMils,
                    19685 // 500mm continuous roll target
                )
                val media58Long = PrintAttributes.MediaSize(
                    "${MEDIA_PREFIX_58MM}_LONG",
                    getString(R.string.media_58mm_long),
                    PaperWidth.MM_58.mediaWidthMils,
                    39370 // 1000mm
                )
                val media58Short = PrintAttributes.MediaSize(
                    "${MEDIA_PREFIX_58MM}_297",
                    getString(R.string.media_58mm_297),
                    PaperWidth.MM_58.mediaWidthMils,
                    11693 // 297mm
                )

                val media80Roll = PrintAttributes.MediaSize(
                    "${MEDIA_PREFIX_80MM}_ROLL",
                    getString(R.string.media_80mm_roll),
                    PaperWidth.MM_80.mediaWidthMils,
                    19685 // 500mm continuous roll target
                )
                val media80Long = PrintAttributes.MediaSize(
                    "${MEDIA_PREFIX_80MM}_LONG",
                    getString(R.string.media_80mm_long),
                    PaperWidth.MM_80.mediaWidthMils,
                    39370 // 1000mm
                )
                val media80Short = PrintAttributes.MediaSize(
                    "${MEDIA_PREFIX_80MM}_297",
                    getString(R.string.media_80mm_297),
                    PaperWidth.MM_80.mediaWidthMils,
                    11693 // 297mm
                )

                builder
                    .addMediaSize(media58Roll, defaultWidth == PaperWidth.MM_58)
                    .addMediaSize(media58Long, false)
                    .addMediaSize(media58Short, false)
                    .addMediaSize(media80Roll, defaultWidth == PaperWidth.MM_80)
                    .addMediaSize(media80Long, false)
                    .addMediaSize(media80Short, false)
            }

            return builder.build()
        }
    }

    companion object {
        private const val UNCONFIGURED_PRINTER_ID = "wangduoprint_unconfigured"
        private const val MEDIA_PREFIX_58MM = "WANGDUO_58MM"
        private const val MEDIA_PREFIX_80MM = "WANGDUO_80MM"
    }
}
