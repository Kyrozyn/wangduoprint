package com.kyrozyn.wangduoprint.engine.network

import com.kyrozyn.wangduoprint.domain.model.DiscoveredNetworkPrinter
import com.kyrozyn.wangduoprint.domain.model.PrinterConnectionState
import com.kyrozyn.wangduoprint.domain.model.SavedPrinter
import com.kyrozyn.wangduoprint.engine.escpos.EscPosPrintJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min

class NetworkPrinterManager {

    private val endpointMutexes = ConcurrentHashMap<String, Mutex>()

    private fun mutexFor(host: String, port: Int): Mutex {
        val key = "${host.trim().lowercase()}:$port"
        return endpointMutexes.computeIfAbsent(key) { Mutex() }
    }

    suspend fun probeConnection(
        host: String,
        port: Int,
        timeoutMs: Long = PROBE_TIMEOUT_MS
    ): PrinterConnectionState = withContext(Dispatchers.IO) {
        val trimmedHost = host.trim()
        if (!SavedPrinter.isValidHost(trimmedHost) || !SavedPrinter.isValidPort(port)) {
            return@withContext PrinterConnectionState.NOT_CONFIGURED
        }

        mutexFor(trimmedHost, port).withLock {
            val socket = Socket()
            val cancelHandle = coroutineContext.job.invokeOnCompletion { cause ->
                if (cause != null) {
                    runCatching { socket.close() }
                }
            }
            try {
                socket.connect(
                    InetSocketAddress(trimmedHost, port),
                    timeoutMs.toInt().coerceAtLeast(100)
                )
                PrinterConnectionState.CONNECTED
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                PrinterConnectionState.OFFLINE
            } finally {
                cancelHandle.dispose()
                runCatching { socket.close() }
            }
        }
    }

    suspend fun sendPrintJob(
        host: String,
        port: Int,
        job: EscPosPrintJob,
        copies: Int = 1,
        onProgress: (Float) -> Unit = {}
    ): Int = withContext(Dispatchers.IO) {
        val trimmedHost = host.trim()
        if (!SavedPrinter.isValidHost(trimmedHost)) {
            throw IllegalArgumentException("Invalid network printer IP or hostname: $host")
        }
        if (!SavedPrinter.isValidPort(port)) {
            throw IllegalArgumentException("Invalid TCP port: $port (must be 1..65535)")
        }

        val safeCopies = copies.coerceAtLeast(1)
        val totalBytes = job.totalBytes * safeCopies

        mutexFor(trimmedHost, port).withLock {
            var socket: Socket? = null
            try {
                socket = openConnectedSocket(
                    host = trimmedHost,
                    port = port,
                    maxAttempts = MAX_CONNECT_ATTEMPTS,
                    timeoutMs = CONNECT_TIMEOUT_MS
                )

                val outputStream = socket.getOutputStream()
                var totalWritten = 0

                for (copy in 1..safeCopies) {
                    coroutineContext.ensureActive()

                    // Phase 1: Init commands (ESC @ + column zeroing)
                    if (job.initCommands.isNotEmpty()) {
                        outputStream.write(job.initCommands)
                        outputStream.flush()
                        totalWritten += job.initCommands.size
                        if (totalBytes > 0) {
                            onProgress((totalWritten.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        }
                        delay(INIT_SETTLE_DELAY_MS)
                    }

                    // Phase 2: Stream 24-row raster bands over TCP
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
                        }
                        outputStream.flush()
                        if (bandIndex < job.rasterBands.lastIndex) {
                            delay(BAND_DELAY_MS)
                        }
                    }

                    // Phase 3: Trailer commands (LF / Auto-Cut / Cash Drawer)
                    if (job.trailerCommands.isNotEmpty()) {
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

                outputStream.flush()
                delay(FINAL_DRAIN_DELAY_MS)
                runCatching { socket.shutdownOutput() }
                runCatching { outputStream.close() }

                totalWritten
            } finally {
                runCatching { socket?.close() }
            }
        }
    }

    fun detectLocalIpv4SubnetPrefix(): Pair<String, String>? {
        val interfaces = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        }.getOrDefault(emptyList())

        data class Candidate(val priority: Int, val prefix: String, val ip: String)

        val candidates = mutableListOf<Candidate>()
        for (iface in interfaces) {
            val isActive = runCatching { iface.isUp && !iface.isLoopback && !iface.isVirtual }
                .getOrDefault(false)
            if (!isActive) continue

            val name = iface.name.orEmpty().lowercase()
            val priority = when {
                name.startsWith("wlan") || name.startsWith("ap") -> 0
                name.startsWith("eth") || name.startsWith("en") -> 1
                VPN_OR_CELL_PREFIXES.any { name.startsWith(it) } -> 3
                else -> 2
            }

            val addresses = runCatching { iface.inetAddresses?.toList().orEmpty() }
                .getOrDefault(emptyList())
            for (addr in addresses) {
                if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                    val hostAddr = addr.hostAddress ?: continue
                    val lastDot = hostAddr.lastIndexOf('.')
                    if (lastDot > 0) {
                        val prefix = hostAddr.substring(0, lastDot)
                        candidates.add(Candidate(priority, prefix, hostAddr))
                    }
                }
            }
        }

        val best = candidates.minByOrNull { it.priority } ?: return null
        return best.prefix to best.ip
    }

    suspend fun scanLanPrinters(
        port: Int = SavedPrinter.DEFAULT_NETWORK_PORT,
        timeoutMs: Int = SCAN_SOCKET_TIMEOUT_MS,
        subnetPrefixOverride: String? = null,
        skipHost: String? = null,
        onProgress: (scanned: Int, total: Int) -> Unit = { _, _ -> }
    ): List<DiscoveredNetworkPrinter> = withContext(Dispatchers.IO) {
        if (!SavedPrinter.isValidPort(port)) {
            throw IllegalArgumentException("Invalid TCP port: $port (must be 1..65535)")
        }

        val detected = detectLocalIpv4SubnetPrefix()
        val prefix = subnetPrefixOverride?.trim()?.takeIf { it.isNotEmpty() }
            ?: detected?.first
            ?: throw IllegalStateException(
                "No active Wi-Fi or LAN IPv4 network detected. Connect this device to the same network as your printer."
            )

        val selfIp = if (subnetPrefixOverride.isNullOrBlank()) {
            skipHost ?: detected?.second
        } else {
            skipHost
        }

        val targets = (1..254)
            .map { "$prefix.$it" }
            .filterNot { it == selfIp }

        val total = targets.size
        onProgress(0, total)

        val semaphore = Semaphore(SCAN_CONCURRENCY)
        val scanned = AtomicInteger(0)
        val found = Collections.synchronizedList(mutableListOf<DiscoveredNetworkPrinter>())

        coroutineScope {
            for (candidateHost in targets) {
                launch {
                    semaphore.withPermit {
                        coroutineContext.ensureActive()
                        val socket = Socket()
                        val cancelHandle = coroutineContext.job.invokeOnCompletion { cause ->
                            if (cause != null) {
                                runCatching { socket.close() }
                            }
                        }
                        try {
                            val start = System.currentTimeMillis()
                            socket.connect(
                                InetSocketAddress(candidateHost, port),
                                timeoutMs.coerceAtLeast(50)
                            )
                            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                            found.add(
                                DiscoveredNetworkPrinter(
                                    host = candidateHost,
                                    port = port,
                                    latencyMs = elapsed
                                )
                            )
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                            // Unreachable or port closed
                        } finally {
                            cancelHandle.dispose()
                            runCatching { socket.close() }
                            onProgress(scanned.incrementAndGet(), total)
                        }
                    }
                }
            }
        }

        found.sortedBy { it.host.substringAfterLast('.').toIntOrNull() ?: Int.MAX_VALUE }
    }

    private suspend fun openConnectedSocket(
        host: String,
        port: Int,
        maxAttempts: Int,
        timeoutMs: Int
    ): Socket = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        val attempts = maxAttempts.coerceAtLeast(1)

        for (attempt in 0 until attempts) {
            coroutineContext.ensureActive()
            val socket = Socket()
            val cancelHandle = coroutineContext.job.invokeOnCompletion { cause ->
                if (cause != null) {
                    runCatching { socket.close() }
                }
            }
            try {
                socket.tcpNoDelay = true
                socket.soTimeout = SOCKET_SO_TIMEOUT_MS
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                cancelHandle.dispose()
                return@withContext socket
            } catch (ce: CancellationException) {
                cancelHandle.dispose()
                runCatching { socket.close() }
                throw ce
            } catch (t: Throwable) {
                cancelHandle.dispose()
                lastError = t
                runCatching { socket.close() }
                if (attempt < attempts - 1) {
                    delay(RETRY_DELAY_MS)
                }
            }
        }

        throw IOException(
            "Unable to connect to network printer ($host:$port). Check IP, port, Wi-Fi/LAN, and printer power.",
            lastError
        )
    }

    companion object {
        private const val PROBE_TIMEOUT_MS = 2_500L
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val SOCKET_SO_TIMEOUT_MS = 10_000
        private const val MAX_CONNECT_ATTEMPTS = 2
        private const val RETRY_DELAY_MS = 300L
        private const val INIT_SETTLE_DELAY_MS = 40L
        private const val CHUNK_SIZE_BYTES = 1_024
        private const val BAND_DELAY_MS = 4L
        private const val COPY_GAP_DELAY_MS = 400L
        private const val FINAL_DRAIN_DELAY_MS = 350L
        private const val SCAN_SOCKET_TIMEOUT_MS = 350
        private const val SCAN_CONCURRENCY = 32

        private val VPN_OR_CELL_PREFIXES = listOf("tun", "ppp", "rmnet", "ccmni", "wg")
    }
}
