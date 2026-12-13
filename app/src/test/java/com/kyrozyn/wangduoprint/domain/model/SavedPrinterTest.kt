package com.kyrozyn.wangduoprint.domain.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedPrinterTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun savedPrinter_jsonRoundTripPreservesBluetoothAndNetworkProfiles() {
        val btPrinter = SavedPrinter(
            id = "bt-1",
            name = "RPP02N Cashier",
            connectionType = PrinterConnectionType.BLUETOOTH,
            bluetoothAddress = "66:22:11:AA:BB:CC",
            paperWidth = PaperWidth.MM_58,
            printDensity = 60,
            renderMode = RenderMode.HIGH_CONTRAST_TEXT,
            smartAutoCrop = true,
            useWidePaperForChrome = true,
            printScalePercent = 85,
            compactVerticalSpacing = true,
            feedLinesAfterPrint = 4,
            autoCutEnabled = false,
            cashDrawerEnabled = false
        )
        val lanPrinter = SavedPrinter(
            id = "lan-1",
            name = "Kitchen LAN 80mm",
            connectionType = PrinterConnectionType.NETWORK,
            host = "192.168.1.120",
            port = 9100,
            paperWidth = PaperWidth.MM_80,
            printDensity = 55,
            renderMode = RenderMode.FLOYD_STEINBERG_DITHER,
            smartAutoCrop = true,
            useWidePaperForChrome = false,
            printScalePercent = 100,
            compactVerticalSpacing = false,
            feedLinesAfterPrint = 5,
            autoCutEnabled = true,
            cashDrawerEnabled = true
        )

        val encoded = json.encodeToString(listOf(btPrinter, lanPrinter))
        val decoded = json.decodeFromString<List<SavedPrinter>>(encoded)

        assertEquals(listOf(btPrinter, lanPrinter), decoded)
        assertEquals("66:22:11:AA:BB:CC", btPrinter.endpointLabel)
        assertEquals("192.168.1.120:9100", lanPrinter.endpointLabel)
    }

    @Test
    fun toPrinterSettings_mapsAllPerPrinterOptions() {
        val lanPrinter = SavedPrinter(
            id = "lan-2",
            name = "Bar Printer",
            connectionType = PrinterConnectionType.NETWORK,
            host = " 10.0.0.50 ",
            port = 9101,
            paperWidth = PaperWidth.MM_80,
            printDensity = 72,
            renderMode = RenderMode.FLOYD_STEINBERG_DITHER,
            smartAutoCrop = false,
            useWidePaperForChrome = false,
            printScalePercent = 80,
            compactVerticalSpacing = true,
            feedLinesAfterPrint = 6,
            autoCutEnabled = true,
            cashDrawerEnabled = true
        )

        val mapped = lanPrinter.toPrinterSettings()
        assertEquals("Bar Printer", mapped.selectedPrinterName)
        assertEquals("10.0.0.50:9101", mapped.selectedPrinterAddress)
        assertEquals(PaperWidth.MM_80, mapped.paperWidth)
        assertEquals(72, mapped.printDensity)
        assertEquals(RenderMode.FLOYD_STEINBERG_DITHER, mapped.renderMode)
        assertFalse(mapped.smartAutoCrop)
        assertFalse(mapped.useWidePaperForChrome)
        assertEquals(80, mapped.printScalePercent)
        assertTrue(mapped.compactVerticalSpacing)
        assertEquals(6, mapped.feedLinesAfterPrint)
        assertTrue(mapped.autoCutEnabled)
        assertTrue(mapped.cashDrawerEnabled)
    }

    @Test
    fun hostAndPortValidation_acceptsValidAndRejectsMalformedInputs() {
        assertTrue(SavedPrinter.isValidHost("192.168.1.100"))
        assertTrue(SavedPrinter.isValidHost("10.0.0.1"))
        assertTrue(SavedPrinter.isValidHost("printer-kitchen.local"))
        assertTrue(SavedPrinter.isValidHost("localhost"))

        assertFalse(SavedPrinter.isValidHost(""))
        assertFalse(SavedPrinter.isValidHost("   "))
        assertFalse(SavedPrinter.isValidHost("192.168.1"))
        assertFalse(SavedPrinter.isValidHost("192.168.1.256"))
        assertFalse(SavedPrinter.isValidHost("192.168.01.10"))
        assertFalse(SavedPrinter.isValidHost("192.168.1.10:9100"))
        assertTrue(SavedPrinter.isValidHost(" 192.168.1.10 "))
        assertFalse(SavedPrinter.isValidHost("192.168.1 10"))
        assertFalse(SavedPrinter.isValidHost("kitchen printer.local"))

        assertTrue(SavedPrinter.isValidPort(1))
        assertTrue(SavedPrinter.isValidPort(9100))
        assertTrue(SavedPrinter.isValidPort(65535))
        assertFalse(SavedPrinter.isValidPort(0))
        assertFalse(SavedPrinter.isValidPort(-1))
        assertFalse(SavedPrinter.isValidPort(65536))
    }

    @Test
    fun printJobLog_legacyJsonWithoutConnectionTypeDefaultsToBluetooth() {
        val legacyJson = """
            {
              "id": "job-1",
              "timestampMillis": 1700000000000,
              "documentName": "Odoo Receipt",
              "source": "SYSTEM_PRINT_SERVICE",
              "printerName": "RPP02N",
              "printerAddress": "66:22:11:AA:BB:CC",
              "paperWidthMm": 58,
              "pageCount": 1,
              "bytesSent": 4096,
              "durationMs": 620,
              "status": "SUCCESS"
            }
        """.trimIndent()

        val log = json.decodeFromString<PrintJobLog>(legacyJson)
        assertEquals(PrinterConnectionType.BLUETOOTH, log.connectionType)
        assertEquals("RPP02N", log.printerName)
    }
}
