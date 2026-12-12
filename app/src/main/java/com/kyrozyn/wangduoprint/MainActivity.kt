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
        viewModel.refreshSystemState(probeConnection = false)
        val deniedAll = results.values.isNotEmpty() && results.values.all { !it }
        if (deniedAll) {
            viewModel.showSnackbar("Bluetooth permission denied. Enable it in App Settings to print.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    viewModel.refreshSystemState(probeConnection = false)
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
                    onSelectPrinter = viewModel::selectPrinter,
                    onProbeConnection = { viewModel.probeSelectedPrinter(showFeedback = true) },
                    onPaperWidthChange = viewModel::setPaperWidth,
                    onRenderModeChange = viewModel::setRenderMode,
                    onDensityChange = viewModel::setPrintDensity,
                    onSmartAutoCropChange = viewModel::setSmartAutoCrop,
                    onUseWidePaperForChromeChange = viewModel::setUseWidePaperForChrome,
                    onPrintScaleChange = viewModel::setPrintScalePercent,
                    onCompactVerticalSpacingChange = viewModel::setCompactVerticalSpacing,
                    onFeedLinesChange = viewModel::setFeedLines,
                    onAutoCutChange = viewModel::setAutoCut,
                    onCashDrawerChange = viewModel::setCashDrawer,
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
