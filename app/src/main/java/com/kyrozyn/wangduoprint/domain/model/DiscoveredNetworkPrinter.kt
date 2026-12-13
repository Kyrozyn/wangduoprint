package com.kyrozyn.wangduoprint.domain.model

data class DiscoveredNetworkPrinter(
    val host: String,
    val port: Int,
    val latencyMs: Long
)
