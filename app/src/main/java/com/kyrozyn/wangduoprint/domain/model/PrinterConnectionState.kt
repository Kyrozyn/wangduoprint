package com.kyrozyn.wangduoprint.domain.model

enum class PrinterConnectionState {
    NOT_CONFIGURED,
    PERMISSION_REQUIRED,
    BLUETOOTH_OFF,
    CHECKING,
    CONNECTED,
    READY_PAIRED,
    READY_CONFIGURED,
    OFFLINE
}
