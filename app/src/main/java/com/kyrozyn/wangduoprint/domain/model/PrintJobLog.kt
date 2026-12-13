package com.kyrozyn.wangduoprint.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class PrintJobStatus {
    PRINTING,
    SUCCESS,
    FAILED,
    CANCELED
}

@Serializable
enum class PrintSource {
    SYSTEM_PRINT_SERVICE,
    TEST_PRINT
}

@Serializable
data class PrintJobLog(
    val id: String,
    val timestampMillis: Long,
    val documentName: String,
    val source: PrintSource,
    val connectionType: PrinterConnectionType = PrinterConnectionType.BLUETOOTH,
    val printerName: String,
    val printerAddress: String?,
    val paperWidthMm: Int,
    val pageCount: Int,
    val bytesSent: Int,
    val durationMs: Long,
    val status: PrintJobStatus,
    val errorMessage: String? = null,
    val debugInfo: String? = null
)
