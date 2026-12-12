package com.kyrozyn.wangduoprint.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kyrozyn.wangduoprint.domain.model.PrintJobLog
import com.kyrozyn.wangduoprint.domain.model.PrintJobStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.historyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "print_history"
)

class PrintHistoryRepository(private val context: Context) {

    private object Keys {
        val HISTORY_JSON = stringPreferencesKey("history_json")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val historyFlow: Flow<List<PrintJobLog>> = context.historyDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            decodeList(prefs[Keys.HISTORY_JSON])
        }

    suspend fun recordJobStart(log: PrintJobLog) {
        context.historyDataStore.edit { prefs ->
            val current = decodeList(prefs[Keys.HISTORY_JSON]).toMutableList()
            current.removeAll { it.id == log.id }
            current.add(0, log)
            val trimmed = current.take(MAX_HISTORY_ENTRIES)
            prefs[Keys.HISTORY_JSON] = json.encodeToString(trimmed)
        }
    }

    suspend fun updateJobResult(
        id: String,
        status: PrintJobStatus,
        pageCount: Int? = null,
        bytesSent: Int? = null,
        durationMs: Long? = null,
        errorMessage: String? = null,
        debugInfo: String? = null
    ) {
        context.historyDataStore.edit { prefs ->
            val current = decodeList(prefs[Keys.HISTORY_JSON]).toMutableList()
            val index = current.indexOfFirst { it.id == id }
            if (index >= 0) {
                val existing = current[index]
                current[index] = existing.copy(
                    status = status,
                    pageCount = pageCount ?: existing.pageCount,
                    bytesSent = bytesSent ?: existing.bytesSent,
                    durationMs = durationMs ?: existing.durationMs,
                    errorMessage = errorMessage,
                    debugInfo = debugInfo ?: existing.debugInfo
                )
                prefs[Keys.HISTORY_JSON] = json.encodeToString(current)
            }
        }
    }

    suspend fun clearHistory() {
        context.historyDataStore.edit { prefs ->
            prefs.remove(Keys.HISTORY_JSON)
        }
    }

    private fun decodeList(raw: String?): List<PrintJobLog> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<PrintJobLog>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private const val MAX_HISTORY_ENTRIES = 50
    }
}
