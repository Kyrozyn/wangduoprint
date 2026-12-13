package com.kyrozyn.wangduoprint.di

import android.content.Context
import com.kyrozyn.wangduoprint.data.preferences.PrintHistoryRepository
import com.kyrozyn.wangduoprint.data.preferences.SettingsRepository
import com.kyrozyn.wangduoprint.engine.PrinterTransportManager
import com.kyrozyn.wangduoprint.engine.bluetooth.BluetoothPrinterManager
import com.kyrozyn.wangduoprint.engine.network.NetworkPrinterManager
import com.kyrozyn.wangduoprint.engine.pdf.PdfReceiptRasterizer
import com.kyrozyn.wangduoprint.service.PrintServiceStatusChecker

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(appContext)
    }

    val printHistoryRepository: PrintHistoryRepository by lazy {
        PrintHistoryRepository(appContext)
    }

    val bluetoothPrinterManager: BluetoothPrinterManager by lazy {
        BluetoothPrinterManager(appContext)
    }

    val networkPrinterManager: NetworkPrinterManager by lazy {
        NetworkPrinterManager()
    }

    val printerTransportManager: PrinterTransportManager by lazy {
        PrinterTransportManager(
            bluetoothPrinterManager = bluetoothPrinterManager,
            networkPrinterManager = networkPrinterManager
        )
    }

    val pdfReceiptRasterizer: PdfReceiptRasterizer by lazy {
        PdfReceiptRasterizer(appContext)
    }

    val printServiceStatusChecker: PrintServiceStatusChecker by lazy {
        PrintServiceStatusChecker()
    }
}
