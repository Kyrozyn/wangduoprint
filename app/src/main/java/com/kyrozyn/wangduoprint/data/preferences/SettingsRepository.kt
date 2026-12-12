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
import com.kyrozyn.wangduoprint.domain.model.PrinterSettings
import com.kyrozyn.wangduoprint.domain.model.RenderMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "printer_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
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

    val settingsFlow: Flow<PrinterSettings> = context.settingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            PrinterSettings(
                selectedPrinterAddress = prefs[Keys.PRINTER_ADDRESS],
                selectedPrinterName = prefs[Keys.PRINTER_NAME],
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
        }

    suspend fun selectPrinter(address: String, name: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PRINTER_ADDRESS] = address
            prefs[Keys.PRINTER_NAME] = name
        }
    }

    suspend fun clearPrinter() {
        context.settingsDataStore.edit { prefs ->
            prefs.remove(Keys.PRINTER_ADDRESS)
            prefs.remove(Keys.PRINTER_NAME)
        }
    }

    suspend fun setPaperWidth(paperWidth: PaperWidth) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PAPER_WIDTH_MM] = paperWidth.widthMm
        }
    }

    suspend fun setPrintDensity(density: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PRINT_DENSITY] = density.coerceIn(0, 100)
        }
    }

    suspend fun setRenderMode(renderMode: RenderMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.RENDER_MODE] = renderMode.name
        }
    }

    suspend fun setSmartAutoCrop(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SMART_AUTO_CROP] = enabled
        }
    }

    suspend fun setUseWidePaperForChrome(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.USE_WIDE_PAPER_FOR_CHROME] = enabled
        }
    }

    suspend fun setPrintScalePercent(percent: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PRINT_SCALE_PERCENT] = percent.coerceIn(60, 100)
        }
    }

    suspend fun setCompactVerticalSpacing(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.COMPACT_VERTICAL_SPACING] = enabled
        }
    }

    suspend fun setFeedLinesAfterPrint(lines: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.FEED_LINES] = lines.coerceIn(0, 10)
        }
    }

    suspend fun setAutoCutEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AUTO_CUT] = enabled
        }
    }

    suspend fun setCashDrawerEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.CASH_DRAWER] = enabled
        }
    }
}
