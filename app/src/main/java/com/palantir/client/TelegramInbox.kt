package com.palantir.client

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.telegramStore by preferencesDataStore(name = "palantir_telegram")

class TelegramInbox(context: Context) {
    private val appContext = context.applicationContext
    private val clearedAtKey = longPreferencesKey("cleared_at_ms")
    private val clearedKeysKey = stringSetPreferencesKey("cleared_keys")

    @Volatile
    var ready: Boolean = false
        private set

    @Volatile
    var clearedAtMs: Long = 0L
        private set

    @Volatile
    private var clearedKeys: Set<String> = emptySet()

    suspend fun restore() {
        val prefs = appContext.telegramStore.data.first()
        clearedAtMs = prefs[clearedAtKey] ?: 0L
        clearedKeys = prefs[clearedKeysKey] ?: emptySet()
        ready = true
    }

    suspend fun clear(notifications: List<PcNotification>) {
        val now = System.currentTimeMillis()
        clearedAtMs = now
        clearedKeys = notifications.map { it.key }.toSet()
        appContext.telegramStore.edit { prefs ->
            prefs[clearedAtKey] = now
            prefs[clearedKeysKey] = clearedKeys
        }
        ready = true
    }

    fun visible(notifications: List<PcNotification>): List<PcNotification> {
        if (!ready) return emptyList()
        if (clearedAtMs <= 0L) return notifications
        return notifications.filter { isNew(it) }
    }

    private fun isNew(note: PcNotification): Boolean {
        if (note.key in clearedKeys) return false
        val timestampMs = normalizeMs(note.timestamp)
        if (timestampMs <= 0L) return true
        val minutePrecision = timestampMs % 60_000L == 0L
        return if (minutePrecision) {
            timestampMs + 59_999L > clearedAtMs
        } else {
            timestampMs > clearedAtMs
        }
    }

    private fun normalizeMs(timestamp: Long): Long {
        if (timestamp <= 0L) return 0L
        return if (timestamp < 10_000_000_000L) timestamp * 1000L else timestamp
    }
}
