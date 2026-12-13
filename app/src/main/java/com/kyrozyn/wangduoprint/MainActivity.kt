package com.kyrozyn.wangduoprint

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyrozyn.wangduoprint.engine.bluetooth.BluetoothPermissionHelper
import com.kyrozyn.wangduoprint.ui.MainScreen
import com.kyrozyn.wangduoprint.ui.MainViewModel
import com.kyrozyn.wangduoprint.ui.theme.WangDuoPrintTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.factory(application as WangDuoPrintApp)
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.refreshSystemState()
        val deniedAll = results.values.isNotEmpty() && results.values.all { !it }
        if (deniedAll) {
            viewModel.showSnackbar(
                "Bluetooth permission denied. Network printers still work; grant BT permission in Settings to use Bluetooth printers."
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    viewModel.refreshSystemState()
                }
            }
        )

        if (!BluetoothPermissionHelper.hasConnectPermission(this)) {
            requestRequiredPermissions()
        }

        setContent {
            WangDuoPrintTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                MainScreen(
                    uiState = uiState,
                    onRequestPermissions = ::requestRequiredPermissions,
                    onOpenPrintSettings = ::openSystemPrintSettings,
                    onOpenBluetoothSettings = ::openSystemBluetoothSettings,
                    onRefreshDevices = viewModel::refreshPairedDevices,
                    onAddBluetoothPrinter = viewModel::addBluetoothPrinter,
                    onAddNetworkPrinter = viewModel::addNetworkPrinter,
                    onUpdatePrinter = viewModel::updatePrinter,
                    onDeletePrinter = viewModel::deletePrinter,
                    onProbePrinter = { printer -> viewModel.probePrinter(printer, showFeedback = true) },
                    onTestNetworkEndpoint = viewModel::testNetworkEndpoint,
                    onStartLanScan = viewModel::startLanScan,
                    onStopLanScan = viewModel::stopLanScan,
                    onClearLanScanFeedback = viewModel::clearLanScanFeedback,
                    onRunTestPrint = viewModel::runTestPrint,
                    onClearHistory = viewModel::clearHistory,
                    onSnackbarConsumed = viewModel::consumeSnackbar
                )
            }
        }
    }

    private fun requestRequiredPermissions() {
        val perms = BluetoothPermissionHelper.requiredRuntimePermissions()
        if (perms.isNotEmpty()) {
            permissionLauncher.launch(perms)
        }
    }

    private fun openSystemPrintSettings() {
        val opened = runCatching {
            startActivity(Intent(Settings.ACTION_PRINT_SETTINGS))
        }.isSuccess
        if (!opened) {
            runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
                .onFailure { viewModel.showSnackbar("Unable to open system Printing Settings.") }
        }
    }

    private fun openSystemBluetoothSettings() {
        val opened = runCatching {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }.isSuccess
        if (!opened) {
            runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
                .onFailure { viewModel.showSnackbar("Unable to open Bluetooth Settings.") }
        }
    }
}
