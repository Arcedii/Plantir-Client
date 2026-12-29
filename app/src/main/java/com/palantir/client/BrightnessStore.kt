package com.palantir.client

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.brightnessStore by preferencesDataStore(name = "palantir_brightness")

class BrightnessStore(context: Context) {
    private val appContext = context.applicationContext
    private val sourceKey = stringPreferencesKey("source")

    suspend fun restore(): BrightnessSource {
        val raw = appContext.brightnessStore.data.first()[sourceKey]
        return runCatching { BrightnessSource.valueOf(raw ?: BrightnessSource.MONITOR.name) }
            .getOrDefault(BrightnessSource.MONITOR)
    }

    suspend fun save(source: BrightnessSource) {
        appContext.brightnessStore.edit { prefs ->
            prefs[sourceKey] = source.name
        }
    }
}
