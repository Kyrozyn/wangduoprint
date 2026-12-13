package com.kyrozyn.wangduoprint.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kyrozyn.wangduoprint.domain.model.PaperWidth
import com.kyrozyn.wangduoprint.domain.model.PrinterConnectionType
import com.kyrozyn.wangduoprint.domain.model.RenderMode
import com.kyrozyn.wangduoprint.domain.model.SavedPrinter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "printer_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SAVED_PRINTERS_JSON = stringPreferencesKey("saved_printers_json")
        val LEGACY_MIGRATED = booleanPreferencesKey("legacy_printers_migrated")

        // Legacy single-printer flat keys (v1.0.0 - v1.0.4) kept for seamless migration
        val PRINTER_ADDRESS = stringPreferencesKey("selected_printer_address")
        val PRINTER_NAME = stringPreferencesKey("selected_printer_name")
        val PAPER_WIDTH_MM = intPreferencesKey("paper_width_mm")
        val PRINT_DENSITY = intPreferencesKey("print_density")
        val RENDER_MODE = stringPreferencesKey("render_mode")
        val SMART_AUTO_CROP = booleanPreferencesKey("smart_auto_crop")
        val USE_WIDE_PAPER_FOR_CHROME = booleanPreferencesKey("use_wide_paper_for_chrome")
        val PRINT_SCALE_PERCENT = intPreferencesKey("print_scale_percent")
        val COMPACT_VERTICAL_SPACING = booleanPreferencesKey("compact_vertical_spacing")
        val FEED_LINES = intPreferencesKey("feed_lines_after_print")
        val AUTO_CUT = booleanPreferencesKey("auto_cut_enabled")
        val CASH_DRAWER = booleanPreferencesKey("cash_drawer_enabled")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val printersFlow: Flow<List<SavedPrinter>> = context.settingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> extractPrinters(prefs) }

    suspend fun migrateLegacyIfNeeded() {
        context.settingsDataStore.edit { prefs ->
            if (prefs[Keys.SAVED_PRINTERS_JSON] == null && prefs[Keys.LEGACY_MIGRATED] != true) {
                val migrated = extractPrinters(prefs)
                prefs[Keys.SAVED_PRINTERS_JSON] = json.encodeToString(migrated)
                prefs[Keys.LEGACY_MIGRATED] = true
            }
        }
    }

    suspend fun savePrinter(printer: SavedPrinter) {
        val normalized = normalizePrinter(printer)
        context.settingsDataStore.edit { prefs ->
            val current = extractPrinters(prefs).toMutableList()
            val index = current.indexOfFirst { it.id == normalized.id }
            if (index >= 0) {
                current[index] = normalized
            } else {
                current.add(normalized)
            }
            prefs[Keys.SAVED_PRINTERS_JSON] = json.encodeToString(current)
            prefs[Keys.LEGACY_MIGRATED] = true
        }
    }

    suspend fun deletePrinter(printerId: String) {
        context.settingsDataStore.edit { prefs ->
            val updated = extractPrinters(prefs).filterNot { it.id == printerId }
            prefs[Keys.SAVED_PRINTERS_JSON] = json.encodeToString(updated)
            prefs[Keys.LEGACY_MIGRATED] = true
        }
    }

    suspend fun getPrinterById(printerId: String): SavedPrinter? {
        return printersFlow.first().firstOrNull { it.id == printerId }
    }

    private fun extractPrinters(prefs: Preferences): List<SavedPrinter> {
        val rawJson = prefs[Keys.SAVED_PRINTERS_JSON]
        if (rawJson != null) {
            return runCatching { json.decodeFromString<List<SavedPrinter>>(rawJson) }
                .getOrDefault(emptyList())
                .map(::normalizePrinter)
        }

        if (prefs[Keys.LEGACY_MIGRATED] != true) {
            val legacyAddress = prefs[Keys.PRINTER_ADDRESS]?.trim()
            if (!legacyAddress.isNullOrBlank()) {
                val legacyName = prefs[Keys.PRINTER_NAME]?.trim()?.takeIf { it.isNotBlank() } ?: legacyAddress
                return listOf(
                    SavedPrinter(
                        id = SavedPrinter.legacyBluetoothId(legacyAddress),
                        name = legacyName,
                        connectionType = PrinterConnectionType.BLUETOOTH,
                        bluetoothAddress = legacyAddress,
                        paperWidth = PaperWidth.fromWidthMm(prefs[Keys.PAPER_WIDTH_MM] ?: PaperWidth.MM_58.widthMm),
                        printDensity = (prefs[Keys.PRINT_DENSITY] ?: 55).coerceIn(0, 100),
                        renderMode = RenderMode.fromName(prefs[Keys.RENDER_MODE]),
                        smartAutoCrop = prefs[Keys.SMART_AUTO_CROP] ?: true,
                        useWidePaperForChrome = prefs[Keys.USE_WIDE_PAPER_FOR_CHROME] ?: true,
                        printScalePercent = (prefs[Keys.PRINT_SCALE_PERCENT] ?: 100).coerceIn(60, 100),
                        compactVerticalSpacing = prefs[Keys.COMPACT_VERTICAL_SPACING] ?: false,
                        feedLinesAfterPrint = (prefs[Keys.FEED_LINES] ?: 4).coerceIn(0, 10),
                        autoCutEnabled = prefs[Keys.AUTO_CUT] ?: false,
                        cashDrawerEnabled = prefs[Keys.CASH_DRAWER] ?: false
                    )
                )
            }
        }

        return emptyList()
    }

    private fun normalizePrinter(printer: SavedPrinter): SavedPrinter {
        val trimmedHost = printer.host?.trim()?.takeIf { it.isNotEmpty() }
        val trimmedBt = printer.bluetoothAddress?.trim()?.takeIf { it.isNotEmpty() }
        val fallbackName = when (printer.connectionType) {
            PrinterConnectionType.BLUETOOTH -> trimmedBt ?: "Bluetooth Printer"
            PrinterConnectionType.NETWORK -> trimmedHost?.let { "$it:${printer.port}" } ?: "Network Printer"
        }
        return printer.copy(
            name = printer.name.trim().ifBlank { fallbackName },
            bluetoothAddress = trimmedBt,
            host = trimmedHost,
            port = if (SavedPrinter.isValidPort(printer.port)) printer.port else SavedPrinter.DEFAULT_NETWORK_PORT,
            printDensity = printer.printDensity.coerceIn(0, 100),
            printScalePercent = printer.printScalePercent.coerceIn(60, 100),
            feedLinesAfterPrint = printer.feedLinesAfterPrint.coerceIn(0, 10)
        )
    }
}
