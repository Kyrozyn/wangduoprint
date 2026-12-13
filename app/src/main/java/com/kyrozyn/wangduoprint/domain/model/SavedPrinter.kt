package com.kyrozyn.wangduoprint.domain.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class PrinterConnectionType {
    BLUETOOTH,
    NETWORK
}

@Serializable
data class SavedPrinter(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val connectionType: PrinterConnectionType,
    val bluetoothAddress: String? = null,
    val host: String? = null,
    val port: Int = DEFAULT_NETWORK_PORT,
    val paperWidth: PaperWidth = PaperWidth.MM_58,
    val printDensity: Int = 55,
    val renderMode: RenderMode = RenderMode.HIGH_CONTRAST_TEXT,
    val smartAutoCrop: Boolean = true,
    val useWidePaperForChrome: Boolean = true,
    val printScalePercent: Int = 100,
    val compactVerticalSpacing: Boolean = false,
    val feedLinesAfterPrint: Int = 4,
    val autoCutEnabled: Boolean = false,
    val cashDrawerEnabled: Boolean = false
) {
    val endpointLabel: String
        get() = when (connectionType) {
            PrinterConnectionType.BLUETOOTH -> bluetoothAddress.orEmpty().trim()
            PrinterConnectionType.NETWORK -> {
                val trimmedHost = host.orEmpty().trim()
                if (trimmedHost.isEmpty()) "" else "$trimmedHost:$port"
            }
        }

    fun toPrinterSettings(): PrinterSettings = PrinterSettings(
        selectedPrinterAddress = endpointLabel.ifBlank { null },
        selectedPrinterName = name,
        paperWidth = paperWidth,
        printDensity = printDensity.coerceIn(0, 100),
        renderMode = renderMode,
        smartAutoCrop = smartAutoCrop,
        useWidePaperForChrome = useWidePaperForChrome,
        printScalePercent = printScalePercent.coerceIn(60, 100),
        compactVerticalSpacing = compactVerticalSpacing,
        feedLinesAfterPrint = feedLinesAfterPrint.coerceIn(0, 10),
        autoCutEnabled = autoCutEnabled,
        cashDrawerEnabled = cashDrawerEnabled
    )

    companion object {
        const val DEFAULT_NETWORK_PORT = 9100

        private val HOSTNAME_REGEX = Regex(
            "^[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*$"
        )
        private val IPV4_CANDIDATE_REGEX = Regex("^\\d+(\\.\\d+)*$")

        fun isValidPort(port: Int): Boolean = port in 1..65535

        fun isValidHost(host: String): Boolean {
            val trimmed = host.trim()
            if (trimmed.isEmpty() || trimmed.length > 253) return false
            if (trimmed.any { it.isWhitespace() }) return false
            if (IPV4_CANDIDATE_REGEX.matches(trimmed)) {
                val parts = trimmed.split('.')
                if (parts.size != 4) return false
                return parts.all { part ->
                    val octet = part.toIntOrNull() ?: return@all false
                    octet in 0..255 && (part.length == 1 || !part.startsWith('0'))
                }
            }
            return HOSTNAME_REGEX.matches(trimmed)
        }

        fun legacyBluetoothId(macAddress: String): String =
            UUID.nameUUIDFromBytes("legacy_bt:${macAddress.trim().uppercase()}".toByteArray()).toString()
    }
}
