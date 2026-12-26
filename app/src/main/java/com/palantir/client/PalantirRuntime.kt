package com.palantir.client

import android.content.Context

object PalantirRuntime {
    @Volatile
    private var manager: PalantirConnectionManager? = null

    @Volatile
    private var weatherRepository: WeatherRepository? = null

    fun connection(context: Context): PalantirConnectionManager {
        val existing = manager
        if (existing != null) return existing
        return synchronized(this) {
            manager ?: PalantirConnectionManager(context.applicationContext).also {
                manager = it
                it.start()
            }
        }
    }

    fun weather(context: Context): WeatherRepository {
        val existing = weatherRepository
        if (existing != null) return existing
        return synchronized(this) {
            weatherRepository ?: WeatherRepository(context.applicationContext).also {
                weatherRepository = it
                it.start()
            }
        }
    }
}
