package com.kyrozyn.wangduoprint.engine

import com.kyrozyn.wangduoprint.domain.model.PrinterConnectionState
import com.kyrozyn.wangduoprint.domain.model.PrinterConnectionType
import com.kyrozyn.wangduoprint.domain.model.SavedPrinter
import com.kyrozyn.wangduoprint.engine.bluetooth.BluetoothPrinterManager
import com.kyrozyn.wangduoprint.engine.escpos.EscPosPrintJob
import com.kyrozyn.wangduoprint.engine.network.NetworkPrinterManager

class PrinterTransportManager(
    private val bluetoothPrinterManager: BluetoothPrinterManager,
    private val networkPrinterManager: NetworkPrinterManager
) {
    suspend fun probeConnection(printer: SavedPrinter): PrinterConnectionState {
        return when (printer.connectionType) {
            PrinterConnectionType.BLUETOOTH -> {
                bluetoothPrinterManager.probeConnection(printer.bluetoothAddress)
            }
            PrinterConnectionType.NETWORK -> {
                networkPrinterManager.probeConnection(
                    host = printer.host.orEmpty(),
                    port = printer.port
                )
            }
        }
    }

    suspend fun sendPrintJob(
        printer: SavedPrinter,
        job: EscPosPrintJob,
        copies: Int = 1,
        onProgress: (Float) -> Unit = {}
    ): Int {
        return when (printer.connectionType) {
            PrinterConnectionType.BLUETOOTH -> {
                val address = printer.bluetoothAddress?.trim()
                if (address.isNullOrBlank()) {
                    throw IllegalStateException("Printer '${printer.name}' does not have a Bluetooth MAC address configured.")
                }
                bluetoothPrinterManager.sendPrintJob(
                    macAddress = address,
                    job = job,
                    copies = copies,
                    onProgress = onProgress
                )
            }
            PrinterConnectionType.NETWORK -> {
                val host = printer.host?.trim()
                if (host.isNullOrBlank() || !SavedPrinter.isValidHost(host)) {
                    throw IllegalStateException("Printer '${printer.name}' has an invalid IP address or hostname.")
                }
                if (!SavedPrinter.isValidPort(printer.port)) {
                    throw IllegalStateException("Printer '${printer.name}' has an invalid TCP port (${printer.port}).")
                }
                networkPrinterManager.sendPrintJob(
                    host = host,
                    port = printer.port,
                    job = job,
                    copies = copies,
                    onProgress = onProgress
                )
            }
        }
    }
}
