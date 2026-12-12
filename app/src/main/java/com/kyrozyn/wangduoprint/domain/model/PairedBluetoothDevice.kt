package com.kyrozyn.wangduoprint.domain.model

data class PairedBluetoothDevice(
    val name: String,
    val address: String,
    val isLikelyThermalPrinter: Boolean
)
