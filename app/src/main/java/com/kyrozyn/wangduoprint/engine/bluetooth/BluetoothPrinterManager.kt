package com.kyrozyn.wangduoprint.engine.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import com.kyrozyn.wangduoprint.domain.model.PairedBluetoothDevice
import com.kyrozyn.wangduoprint.domain.model.PrinterConnectionState
import com.kyrozyn.wangduoprint.engine.escpos.EscPosPrintJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import kotlin.math.min

class BluetoothPrinterManager(private val context: Context) {

    private val connectionMutex = Mutex()

    private val bluetoothAdapter: BluetoothAdapter?
        get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun isBluetoothAvailable(): Boolean = bluetoothAdapter != null

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun getPairedDevices(): List<PairedBluetoothDevice> {
        if (!BluetoothPermissionHelper.hasConnectPermission(context)) {
            return emptyList()
        }
        val adapter = bluetoothAdapter ?: return emptyList()
        val bonded = try {
            adapter.bondedDevices ?: emptySet()
        } catch (_: SecurityException) {
            emptySet()
        }

        return bonded.map { device ->
            val name = runCatching { device.name }.getOrNull().orEmpty().ifBlank { "Bluetooth Device" }
            val majorClass = runCatching { device.bluetoothClass?.majorDeviceClass }.getOrNull()
            val isThermal = isLikelyThermalPrinter(name, majorClass)
            PairedBluetoothDevice(
                name = name,
                address = device.address,
                isLikelyThermalPrinter = isThermal
            )
        }.sortedWith(
            compareByDescending<PairedBluetoothDevice> { it.isLikelyThermalPrinter }
                .thenBy { it.name.lowercase() }
        )
    }

    @SuppressLint("MissingPermission")
    suspend fun probeConnection(
        macAddress: String?,
        timeoutMs: Long = 5_000L
    ): PrinterConnectionState = withContext(Dispatchers.IO) {
        if (macAddress.isNullOrBlank()) {
            return@withContext PrinterConnectionState.NOT_CONFIGURED
        }
        if (!BluetoothPermissionHelper.hasConnectPermission(context)) {
            return@withContext PrinterConnectionState.PERMISSION_REQUIRED
        }
        val adapter = bluetoothAdapter ?: return@withContext PrinterConnectionState.BLUETOOTH_OFF
        if (!adapter.isEnabled) {
            return@withContext PrinterConnectionState.BLUETOOTH_OFF
        }
        val device = runCatching { adapter.getRemoteDevice(macAddress) }.getOrNull()
            ?: return@withContext PrinterConnectionState.OFFLINE

        connectionMutex.withLock {
            var socket: BluetoothSocket? = null
            try {
                socket = openConnectedSocket(adapter, device, maxAttempts = 2, timeoutMs = timeoutMs)
                PrinterConnectionState.CONNECTED
            } catch (_: Exception) {
                val isPaired = runCatching {
                    adapter.bondedDevices?.any { it.address.equals(macAddress, ignoreCase = true) } == true
                }.getOrDefault(false)
                if (isPaired) PrinterConnectionState.OFFLINE else PrinterConnectionState.NOT_CONFIGURED
            } finally {
                runCatching { socket?.close() }
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun sendPrintJob(
        macAddress: String,
        job: EscPosPrintJob,
        copies: Int = 1,
        onProgress: (Float) -> Unit = {}
    ): Int = withContext(Dispatchers.IO) {
        if (!BluetoothPermissionHelper.hasConnectPermission(context)) {
            throw SecurityException("Bluetooth Connect permission is required. Open WangDuoPrint to grant it.")
        }
        val adapter = bluetoothAdapter
            ?: throw IllegalStateException("Bluetooth hardware is not available on this device.")
        if (!adapter.isEnabled) {
            throw IllegalStateException("Bluetooth is turned off. Please enable Bluetooth and try again.")
        }
        val device = try {
            adapter.getRemoteDevice(macAddress)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("Invalid Bluetooth printer address: $macAddress", e)
        }

        val safeCopies = copies.coerceAtLeast(1)
        val totalBytes = job.totalBytes * safeCopies

        connectionMutex.withLock {
            var socket: BluetoothSocket? = null
            try {
                socket = openConnectedSocket(
                    adapter = adapter,
                    device = device,
                    maxAttempts = 3,
                    timeoutMs = CONNECT_TIMEOUT_MS
                )

                // Give portable printer UART/MCU time to wake after RFCOMM link establishment
                delay(POST_CONNECT_WARMUP_MS)

                val outputStream = socket.outputStream
                var totalWritten = 0

                for (copy in 1..safeCopies) {
                    coroutineContext.ensureActive()

                    // Phase 1: Flush printer reset & column-zeroing commands and let MCU settle before Band 0
                    if (job.initCommands.isNotEmpty()) {
                        outputStream.write(job.initCommands)
                        outputStream.flush()
                        totalWritten += job.initCommands.size
                        if (totalBytes > 0) {
                            onProgress((totalWritten.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                        delay(INIT_SETTLE_DELAY_MS)
                    }

                    // Phase 2: Stream 24-row raster bands at paced 256-byte chunks with per-band flush
                    for ((bandIndex, band) in job.rasterBands.withIndex()) {
                        var offset = 0
                        while (offset < band.size) {
                            coroutineContext.ensureActive()
                            val chunkLen = min(CHUNK_SIZE_BYTES, band.size - offset)
                            outputStream.write(band, offset, chunkLen)
                            offset += chunkLen
                            totalWritten += chunkLen

                            if (totalBytes > 0) {
                                onProgress((totalWritten.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                            }

                            if (offset < band.size) {
                                delay(CHUNK_DELAY_MS)
                            }
                        }
                        outputStream.flush()
                        if (bandIndex < job.rasterBands.lastIndex) {
                            delay(BAND_DELAY_MS)
                        }
                    }

                    // Phase 3: Flush trailer (LF / Auto-Cut / Cash Drawer)
                    if (job.trailerCommands.isNotEmpty()) {
                        delay(TRAILER_PRE_DELAY_MS)
                        outputStream.write(job.trailerCommands)
                        outputStream.flush()
                        totalWritten += job.trailerCommands.size
                        if (totalBytes > 0) {
                            onProgress((totalWritten.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                    }

                    if (copy < safeCopies) {
                        delay(COPY_GAP_DELAY_MS)
                    }
                }

                // Allow Bluetooth RFCOMM buffer to finish draining to thermal printer before closing socket
                outputStream.flush()
                val drainDelayMs = (MIN_FINAL_DRAIN_DELAY_MS + (job.totalBytes / 40L))
                    .coerceIn(MIN_FINAL_DRAIN_DELAY_MS, MAX_FINAL_DRAIN_DELAY_MS)
                delay(drainDelayMs)
                runCatching { outputStream.close() }

                totalWritten
            } finally {
                runCatching { socket?.close() }
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun sendEscPosData(
        macAddress: String,
        payload: ByteArray,
        copies: Int = 1,
        onProgress: (Float) -> Unit = {}
    ): Int = withContext(Dispatchers.IO) {
        if (!BluetoothPermissionHelper.hasConnectPermission(context)) {
            throw SecurityException("Bluetooth Connect permission is required. Open WangDuoPrint to grant it.")
        }
        val adapter = bluetoothAdapter
            ?: throw IllegalStateException("Bluetooth hardware is not available on this device.")
        if (!adapter.isEnabled) {
            throw IllegalStateException("Bluetooth is turned off. Please enable Bluetooth and try again.")
        }
        val device = try {
            adapter.getRemoteDevice(macAddress)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("Invalid Bluetooth printer address: $macAddress", e)
        }

        val safeCopies = copies.coerceAtLeast(1)
        val totalBytes = payload.size * safeCopies

        connectionMutex.withLock {
            var socket: BluetoothSocket? = null
            try {
                socket = openConnectedSocket(
                    adapter = adapter,
                    device = device,
                    maxAttempts = 3,
                    timeoutMs = CONNECT_TIMEOUT_MS
                )

                delay(POST_CONNECT_WARMUP_MS)

                val outputStream = socket.outputStream
                var totalWritten = 0

                for (copy in 1..safeCopies) {
                    var offset = 0
                    var chunksSinceFlush = 0
                    while (offset < payload.size) {
                        coroutineContext.ensureActive()
                        val chunkLen = min(CHUNK_SIZE_BYTES, payload.size - offset)
                        outputStream.write(payload, offset, chunkLen)
                        offset += chunkLen
                        totalWritten += chunkLen
                        chunksSinceFlush++

                        if (chunksSinceFlush >= FLUSH_EVERY_CHUNKS) {
                            outputStream.flush()
                            chunksSinceFlush = 0
                        }

                        if (totalBytes > 0) {
                            onProgress((totalWritten.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }

                        delay(CHUNK_DELAY_MS)
                    }
                    outputStream.flush()
                    if (copy < safeCopies) {
                        delay(COPY_GAP_DELAY_MS)
                    }
                }

                // Allow Bluetooth RFCOMM buffer to finish draining to thermal printer before closing socket
                outputStream.flush()
                val drainDelayMs = (MIN_FINAL_DRAIN_DELAY_MS + (payload.size / 40L))
                    .coerceIn(MIN_FINAL_DRAIN_DELAY_MS, MAX_FINAL_DRAIN_DELAY_MS)
                delay(drainDelayMs)
                runCatching { outputStream.close() }

                totalWritten
            } finally {
                runCatching { socket?.close() }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun openConnectedSocket(
        adapter: BluetoothAdapter,
        device: BluetoothDevice,
        maxAttempts: Int,
        timeoutMs: Long
    ): BluetoothSocket = withContext(Dispatchers.IO) {
        if (BluetoothPermissionHelper.hasScanPermission(context)) {
            runCatching {
                if (adapter.isDiscovering) {
                    adapter.cancelDiscovery()
                }
            }
        }

        var lastError: Throwable? = null
        val strategies = listOf(
            "Secure SPP" to { d: BluetoothDevice -> d.createRfcommSocketToServiceRecord(SPP_UUID) },
            "Insecure SPP" to { d: BluetoothDevice -> d.createInsecureRfcommSocketToServiceRecord(SPP_UUID) },
            "RFCOMM Channel 1" to { d: BluetoothDevice -> createReflectionChannel1Socket(d) }
        )

        val attempts = maxAttempts.coerceIn(1, strategies.size)
        for (i in 0 until attempts) {
            coroutineContext.ensureActive()
            val (_, creator) = strategies[i]
            var socket: BluetoothSocket? = null
            try {
                socket = creator(device)
                connectSocketWithTimeout(socket, timeoutMs)
                return@withContext socket
            } catch (t: Throwable) {
                lastError = t
                runCatching { socket?.close() }
                if (i < attempts - 1) {
                    delay(RETRY_DELAY_MS)
                }
            }
        }

        throw IOException(
            "Unable to connect to printer (${device.address}). Ensure printer is powered on and within range.",
            lastError
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectSocketWithTimeout(
        socket: BluetoothSocket,
        timeoutMs: Long
    ) = withContext(Dispatchers.IO) {
        val job = coroutineContext.job
        var timedOut = false
        val watchdog = launch {
            delay(timeoutMs)
            timedOut = true
            runCatching { socket.close() }
        }
        val cancelHandle = job.invokeOnCompletion { cause ->
            if (cause != null) {
                runCatching { socket.close() }
            }
        }
        try {
            socket.connect()
        } catch (e: IOException) {
            if (timedOut) {
                throw IOException("Bluetooth connection timed out after ${timeoutMs}ms.", e)
            }
            throw e
        } finally {
            watchdog.cancel()
            cancelHandle.dispose()
        }
    }

    private fun createReflectionChannel1Socket(device: BluetoothDevice): BluetoothSocket {
        val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
        return method.invoke(device, 1) as BluetoothSocket
    }

    private fun isLikelyThermalPrinter(name: String, majorDeviceClass: Int?): Boolean {
        if (majorDeviceClass == BluetoothClass.Device.Major.IMAGING) {
            return true
        }
        val upper = name.uppercase()
        return PRINTER_NAME_TOKENS.any { token -> upper.contains(token) }
    }

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

        private const val CONNECT_TIMEOUT_MS = 8_000L
        private const val RETRY_DELAY_MS = 350L
        private const val POST_CONNECT_WARMUP_MS = 80L
        private const val INIT_SETTLE_DELAY_MS = 120L
        private const val CHUNK_SIZE_BYTES = 256
        private const val FLUSH_EVERY_CHUNKS = 2
        private const val CHUNK_DELAY_MS = 8L
        private const val BAND_DELAY_MS = 25L
        private const val TRAILER_PRE_DELAY_MS = 25L
        private const val COPY_GAP_DELAY_MS = 600L
        private const val MIN_FINAL_DRAIN_DELAY_MS = 1_200L
        private const val MAX_FINAL_DRAIN_DELAY_MS = 4_000L

        private val PRINTER_NAME_TOKENS = listOf(
            "RPP", "MTP", "MPT", "POS", "PT-", "XP-", "BT-", "PRINTER",
            "THERMAL", "SUNMI", "XPRINTER", "GPRINTER", "EPSON", "STAR",
            "BIXOLON", "58MM", "80MM", "RECEIPT", "BLUEPRINT", "EPP"
        )
    }
}
