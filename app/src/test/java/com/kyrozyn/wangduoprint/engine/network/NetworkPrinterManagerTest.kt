package com.kyrozyn.wangduoprint.engine.network

import com.kyrozyn.wangduoprint.domain.model.PrinterConnectionState
import com.kyrozyn.wangduoprint.engine.escpos.EscPosPrintJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class NetworkPrinterManagerTest {

    private val manager = NetworkPrinterManager()

    @Test
    fun probeConnection_returnsConnectedForReachableLoopbackPort() = runBlocking {
        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { server ->
            val accepted = CompletableFuture<Unit>()
            val worker = thread(isDaemon = true) {
                runCatching {
                    server.accept().use { accepted.complete(Unit) }
                }
            }

            val result = manager.probeConnection("127.0.0.1", server.localPort, timeoutMs = 1_500L)
            assertEquals(PrinterConnectionState.CONNECTED, result)
            accepted.get(2, TimeUnit.SECONDS)
            worker.join(1_000)
        }
    }

    @Test
    fun probeConnection_returnsOfflineForClosedPortAndNotConfiguredForInvalidInput() = runBlocking {
        val closedPort = ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { it.localPort }

        assertEquals(
            PrinterConnectionState.OFFLINE,
            manager.probeConnection("127.0.0.1", closedPort, timeoutMs = 1_000L)
        )
        assertEquals(
            PrinterConnectionState.NOT_CONFIGURED,
            manager.probeConnection("invalid host!", 9100)
        )
        assertEquals(
            PrinterConnectionState.NOT_CONFIGURED,
            manager.probeConnection("127.0.0.1", 70000)
        )
    }

    @Test
    fun sendPrintJob_streamsExactPhasedBytesForSingleAndMultipleCopies() = runBlocking {
        val init = byteArrayOf(0x1B, 0x40, 0x1B, 0x61, 0x00)
        val band1 = ByteArray(1500) { index -> (index and 0xFF).toByte() }
        val band2 = ByteArray(320) { index -> ((index * 3) and 0xFF).toByte() }
        val trailer = byteArrayOf(0x0A, 0x1D, 0x56, 0x42, 0x00)

        val job = EscPosPrintJob(
            initCommands = init,
            rasterBands = listOf(band1, band2),
            trailerCommands = trailer
        )

        val singleCopyExpected = ByteArrayOutputStream().apply {
            write(init)
            write(band1)
            write(band2)
            write(trailer)
        }.toByteArray()

        val doubleCopyExpected = ByteArrayOutputStream().apply {
            write(singleCopyExpected)
            write(singleCopyExpected)
        }.toByteArray()

        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { server ->
            val receivedFuture = CompletableFuture<ByteArray>()
            val worker = thread(isDaemon = true) {
                try {
                    server.accept().use { client ->
                        receivedFuture.complete(client.getInputStream().readBytes())
                    }
                } catch (t: Throwable) {
                    receivedFuture.completeExceptionally(t)
                }
            }

            val bytesSent = manager.sendPrintJob(
                host = "127.0.0.1",
                port = server.localPort,
                job = job,
                copies = 2
            )

            val received = receivedFuture.get(5, TimeUnit.SECONDS)
            worker.join(1_000)

            assertEquals(doubleCopyExpected.size, bytesSent)
            assertArrayEquals(doubleCopyExpected, received)
        }
    }
}
