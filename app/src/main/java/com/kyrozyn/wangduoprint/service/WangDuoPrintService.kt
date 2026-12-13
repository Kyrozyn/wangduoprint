package com.kyrozyn.wangduoprint.service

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
import com.kyrozyn.wangduoprint.domain.model.PrinterConnectionType
import com.kyrozyn.wangduoprint.domain.model.PrinterSettings
import com.kyrozyn.wangduoprint.domain.model.SavedPrinter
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
                appContainer.settingsRepository.migrateLegacyIfNeeded()
                val printers = appContainer.settingsRepository.printersFlow.first()
                val targetPrinter = resolveTargetPrinter(targetPrinterLocalId, printers)
                appContainer.printHistoryRepository.recordJobStart(
                    PrintJobLog(
                        id = UUID.randomUUID().toString(),
                        timestampMillis = System.currentTimeMillis(),
                        documentName = jobLabel,
                        source = PrintSource.SYSTEM_PRINT_SERVICE,
                        connectionType = targetPrinter?.connectionType ?: PrinterConnectionType.BLUETOOTH,
                        printerName = targetPrinter?.name ?: "Unconfigured",
                        printerAddress = targetPrinter?.endpointLabel?.ifBlank { null },
                        paperWidthMm = (targetPrinter?.paperWidth ?: PaperWidth.MM_58).widthMm,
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
            appContainer.settingsRepository.migrateLegacyIfNeeded()
            val printers = appContainer.settingsRepository.printersFlow.first()
            val targetPrinter = resolveTargetPrinter(targetPrinterLocalId, printers)

            if (targetPrinter == null) {
                runCatching { docPfd.close() }
                val err = "Selected printer is not configured in WangDuoPrint. Open WangDuoPrint to add or re-select a printer."
                appContainer.printHistoryRepository.recordJobStart(
                    PrintJobLog(
                        id = logId,
                        timestampMillis = startTime,
                        documentName = jobLabel,
                        source = PrintSource.SYSTEM_PRINT_SERVICE,
                        connectionType = PrinterConnectionType.BLUETOOTH,
                        printerName = "Unconfigured",
                        printerAddress = targetPrinterLocalId?.takeUnless { it == UNCONFIGURED_PRINTER_ID },
                        paperWidthMm = PaperWidth.MM_58.widthMm,
                        pageCount = 0,
                        bytesSent = 0,
                        durationMs = System.currentTimeMillis() - startTime,
                        status = PrintJobStatus.FAILED,
                        errorMessage = err
                    )
                )
                if (!printJob.isFailed && !printJob.isCompleted && !printJob.isCancelled) {
                    printJob.fail(err)
                }
                activeJobs.remove(jobId)
                return@launch
            }

            val settings = targetPrinter.toPrinterSettings()
            val effectivePaperWidth = resolvePaperWidth(selectedMediaId, settings)

            appContainer.printHistoryRepository.recordJobStart(
                PrintJobLog(
                    id = logId,
                    timestampMillis = startTime,
                    documentName = jobLabel,
                    source = PrintSource.SYSTEM_PRINT_SERVICE,
                    connectionType = targetPrinter.connectionType,
                    printerName = targetPrinter.name,
                    printerAddress = targetPrinter.endpointLabel.ifBlank { null },
                    paperWidthMm = effectivePaperWidth.widthMm,
                    pageCount = 0,
                    bytesSent = 0,
                    durationMs = 0L,
                    status = PrintJobStatus.PRINTING
                )
            )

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

                val jobPayload = withContext(Dispatchers.Default) {
                    EscPosCommands.buildPrintJob(
                        pages = rasterized.pages,
                        feedLines = settings.feedLinesAfterPrint,
                        autoCut = settings.autoCutEnabled,
                        cashDrawer = settings.cashDrawerEnabled
                    )
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    printJob.setStatus("Printing to ${targetPrinter.name}...")
                    printJob.setProgress(0.25f)
                }

                val bytesSent = appContainer.printerTransportManager.sendPrintJob(
                    printer = targetPrinter,
                    job = jobPayload,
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

                val debugInfo = "${rasterized.debugSummary} | ${targetPrinter.connectionType.name} | copies=$copies | ${bytesSent}B"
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

    private fun resolveTargetPrinter(
        localId: String?,
        printers: List<SavedPrinter>
    ): SavedPrinter? {
        if (!localId.isNullOrBlank() && localId != UNCONFIGURED_PRINTER_ID) {
            printers.firstOrNull { it.id == localId }?.let { return it }
            printers.firstOrNull {
                it.connectionType == PrinterConnectionType.BLUETOOTH &&
                    it.bluetoothAddress.equals(localId, ignoreCase = true)
            }?.let { return it }
        }
        if (localId.isNullOrBlank() && printers.size == 1) {
            return printers.first()
        }
        return null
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

    private inner class WangDuoPrinterDiscoverySession : PrinterDiscoverySession() {
        private var printersObserverJob: Job? = null
        private val publishedPrinterIds = LinkedHashSet<PrinterId>()
        private val lastPrinterSignatures = LinkedHashMap<PrinterId, Triple<String, Boolean, PaperWidth>>()
        private var isSessionDestroyed: Boolean = false

        override fun onStartPrinterDiscovery(priorityList: MutableList<PrinterId>) {
            ensurePrintersObserver()
        }

        override fun onStopPrinterDiscovery() = Unit

        override fun onValidatePrinters(printerIds: MutableList<PrinterId>) {
            ensurePrintersObserver()
            refreshOnce()
        }

        override fun onStartPrinterStateTracking(printerId: PrinterId) {
            ensurePrintersObserver()
            refreshOnce()
        }

        override fun onStopPrinterStateTracking(printerId: PrinterId) = Unit

        override fun onDestroy() {
            isSessionDestroyed = true
            printersObserverJob?.cancel()
            printersObserverJob = null
        }

        private fun ensurePrintersObserver() {
            if (isSessionDestroyed) return
            if (printersObserverJob?.isActive == true) return
            printersObserverJob = serviceScope.launch {
                appContainer.settingsRepository.migrateLegacyIfNeeded()
                appContainer.settingsRepository.printersFlow.collect { savedPrinters ->
                    if (!isSessionDestroyed) {
                        publishPrinters(savedPrinters)
                    }
                }
            }
        }

        private fun refreshOnce() {
            if (isSessionDestroyed) return
            serviceScope.launch {
                appContainer.settingsRepository.migrateLegacyIfNeeded()
                val savedPrinters = appContainer.settingsRepository.printersFlow.first()
                if (!isSessionDestroyed) {
                    publishPrinters(savedPrinters)
                }
            }
        }

        private fun publishPrinters(savedPrinters: List<SavedPrinter>) {
            if (isSessionDestroyed) return

            val btManager = appContainer.bluetoothPrinterManager
            val hasBtPermission = BluetoothPermissionHelper.hasConnectPermission(this@WangDuoPrintService)
            val btEnabled = btManager.isBluetoothEnabled()

            val printerInfos = mutableListOf<PrinterInfo>()
            val newSignatures = LinkedHashMap<PrinterId, Triple<String, Boolean, PaperWidth>>()

            for (printer in savedPrinters) {
                val printerId = generatePrinterId(printer.id)
                val settings = printer.toPrinterSettings()
                val modeLabel = if (printer.useWidePaperForChrome) "Chrome Anti-Clip" else "Native Roll"

                val (status, description) = when (printer.connectionType) {
                    PrinterConnectionType.NETWORK -> {
                        val validEndpoint = SavedPrinter.isValidHost(printer.host.orEmpty()) &&
                            SavedPrinter.isValidPort(printer.port)
                        if (validEndpoint) {
                            PrinterInfo.STATUS_IDLE to
                                "Network • ${printer.paperWidth.label} ($modeLabel) • ${printer.endpointLabel}"
                        } else {
                            PrinterInfo.STATUS_UNAVAILABLE to
                                "Invalid network IP/port. Edit in WangDuoPrint"
                        }
                    }

                    PrinterConnectionType.BLUETOOTH -> {
                        when {
                            !hasBtPermission -> PrinterInfo.STATUS_UNAVAILABLE to
                                "Open WangDuoPrint to grant Bluetooth permission"
                            !btEnabled -> PrinterInfo.STATUS_UNAVAILABLE to
                                "Turn on Bluetooth to print"
                            printer.bluetoothAddress.isNullOrBlank() -> PrinterInfo.STATUS_UNAVAILABLE to
                                "Missing Bluetooth address. Edit in WangDuoPrint"
                            else -> PrinterInfo.STATUS_IDLE to
                                "Bluetooth • ${printer.paperWidth.label} ($modeLabel) • ${printer.bluetoothAddress}"
                        }
                    }
                }

                printerInfos.add(
                    PrinterInfo.Builder(printerId, printer.name, status)
                        .setDescription(description)
                        .setCapabilities(buildCapabilities(printerId, settings))
                        .build()
                )
                newSignatures[printerId] = Triple(
                    printer.name,
                    printer.useWidePaperForChrome,
                    printer.paperWidth
                )
            }

            if (printerInfos.isEmpty()) {
                val fallbackId = generatePrinterId(UNCONFIGURED_PRINTER_ID)
                val defaultSettings = PrinterSettings()
                printerInfos.add(
                    PrinterInfo.Builder(
                        fallbackId,
                        "WangDuoPrint (Add a Printer)",
                        PrinterInfo.STATUS_UNAVAILABLE
                    )
                        .setDescription("Open WangDuoPrint to add Bluetooth or Network printers")
                        .setCapabilities(buildCapabilities(fallbackId, defaultSettings))
                        .build()
                )
                newSignatures[fallbackId] = Triple(
                    "WangDuoPrint (Add a Printer)",
                    defaultSettings.useWidePaperForChrome,
                    defaultSettings.paperWidth
                )
            }

            val newIds = printerInfos.map { it.id }.toSet()
            val toRemove = publishedPrinterIds.filter { id ->
                id !in newIds || (lastPrinterSignatures[id] != null && lastPrinterSignatures[id] != newSignatures[id])
            }
            if (toRemove.isNotEmpty()) {
                removePrinters(toRemove)
            }

            addPrinters(printerInfos)

            publishedPrinterIds.clear()
            publishedPrinterIds.addAll(newIds)
            lastPrinterSignatures.clear()
            lastPrinterSignatures.putAll(newSignatures)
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
