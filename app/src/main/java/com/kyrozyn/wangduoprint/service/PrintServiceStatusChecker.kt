package com.kyrozyn.wangduoprint.service

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import com.kyrozyn.wangduoprint.domain.model.PrintServiceState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PrintServiceStatusChecker {

    private val _isServiceBound = MutableStateFlow(false)
    val isServiceBound: StateFlow<Boolean> = _isServiceBound.asStateFlow()

    @Volatile
    private var hasConnectedInSession: Boolean = false

    fun onServiceConnected() {
        hasConnectedInSession = true
        _isServiceBound.value = true
    }

    fun onServiceDisconnected() {
        _isServiceBound.value = false
    }

    fun checkStatus(context: Context): PrintServiceState {
        if (_isServiceBound.value || hasConnectedInSession) {
            return PrintServiceState.ENABLED
        }

        val component = ComponentName(context, WangDuoPrintService::class.java)
        val fullName = component.flattenToString()
        val shortName = component.flattenToShortString()

        val disabledRaw = runCatching {
            Settings.Secure.getString(context.contentResolver, "disabled_print_services")
        }.getOrNull()

        if (disabledRaw != null && containsComponent(disabledRaw, fullName, shortName)) {
            return PrintServiceState.DISABLED
        }

        val enabledRaw = runCatching {
            Settings.Secure.getString(context.contentResolver, "enabled_print_services")
        }.getOrNull()

        if (enabledRaw != null && containsComponent(enabledRaw, fullName, shortName)) {
            return PrintServiceState.ENABLED
        }

        if (disabledRaw != null && !containsComponent(disabledRaw, fullName, shortName)) {
            return PrintServiceState.ENABLED
        }

        return PrintServiceState.UNKNOWN_CHECK_SETTINGS
    }

    private fun containsComponent(
        rawSetting: String,
        fullName: String,
        shortName: String
    ): Boolean {
        if (rawSetting.isBlank()) return false
        return rawSetting.split(':').any { token ->
            val trimmed = token.trim()
            trimmed.equals(fullName, ignoreCase = true) ||
                trimmed.equals(shortName, ignoreCase = true)
        }
    }
}
