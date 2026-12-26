package com.palantir.client

import android.content.Context
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

private val Context.weatherStore by preferencesDataStore(name = "palantir_weather")

data class WeatherSnapshot(
    val city: String = WeatherRepository.DEFAULT_CITY,
    val latitude: Double = WeatherRepository.DEFAULT_LAT,
    val longitude: Double = WeatherRepository.DEFAULT_LON,
    val temperatureC: Double? = null,
    val apparentC: Double? = null,
    val humidity: Int? = null,
    val windKmh: Double? = null,
    val weatherCode: Int? = null,
    val minC: Double? = null,
    val maxC: Double? = null,
    val updatedAtMs: Long = 0L,
    val fromCache: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
) {
    val hasData: Boolean
        get() = temperatureC != null
}

class WeatherRepository(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
    private val started = AtomicBoolean(false)
    private var loopJob: Job? = null

    private val _state = MutableStateFlow(WeatherSnapshot())
    val state: StateFlow<WeatherSnapshot> = _state.asStateFlow()

    fun start() {
        if (!started.compareAndSet(false, true)) return
        loopJob = scope.launch {
            restoreCache()
            refresh()
            while (isActive) {
                delay(REFRESH_MS)
                refresh()
            }
        }
    }

    fun refreshNow() {
        scope.launch { refresh() }
    }

    fun saveLocation(city: String, latitude: Double, longitude: Double) {
        scope.launch {
            appContext.weatherStore.edit { prefs ->
                prefs[KEY_CITY] = city.ifBlank { DEFAULT_CITY }
                prefs[KEY_LAT] = latitude
                prefs[KEY_LON] = longitude
            }
            _state.value = _state.value.copy(
                city = city.ifBlank { DEFAULT_CITY },
                latitude = latitude,
                longitude = longitude,
            )
            refresh()
        }
    }

    private suspend fun restoreCache() {
        val prefs = appContext.weatherStore.data.first()
        val city = prefs[KEY_CITY] ?: DEFAULT_CITY
        val lat = prefs[KEY_LAT] ?: DEFAULT_LAT
        val lon = prefs[KEY_LON] ?: DEFAULT_LON
        val cached = prefs[KEY_CACHE]
        val snapshot = if (cached.isNullOrBlank()) {
            WeatherSnapshot(city = city, latitude = lat, longitude = lon)
        } else {
            parseSnapshot(cached, city, lat, lon, fromCache = true)
                ?: WeatherSnapshot(city = city, latitude = lat, longitude = lon)
        }
        _state.value = snapshot
    }

    private suspend fun refresh() {
        val current = _state.value
        _state.value = current.copy(loading = true, error = null)
        val prefs = appContext.weatherStore.data.first()
        val city = prefs[KEY_CITY] ?: current.city.ifBlank { DEFAULT_CITY }
        val lat = prefs[KEY_LAT] ?: current.latitude
        val lon = prefs[KEY_LON] ?: current.longitude
        val fetched = fetch(lat, lon)
        if (fetched == null) {
            _state.value = _state.value.copy(
                city = city,
                latitude = lat,
                longitude = lon,
                loading = false,
                fromCache = _state.value.hasData,
                error = if (_state.value.hasData) null else "Нет данных о погоде",
            )
            return
        }
        val snapshot = fetched.copy(
            city = city,
            latitude = lat,
            longitude = lon,
            updatedAtMs = System.currentTimeMillis(),
            fromCache = false,
            loading = false,
            error = null,
        )
        _state.value = snapshot
        appContext.weatherStore.edit { store ->
            store[KEY_CITY] = city
            store[KEY_LAT] = lat
            store[KEY_LON] = lon
            store[KEY_CACHE] = encode(snapshot)
        }
    }

    private suspend fun fetch(lat: Double, lon: Double): WeatherSnapshot? = withContext(Dispatchers.IO) {
        val url =
            "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m" +
                "&daily=temperature_2m_max,temperature_2m_min" +
                "&timezone=auto"
        try {
            client.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string().orEmpty()
                parseApi(body)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseApi(raw: String): WeatherSnapshot? {
        return try {
            val json = JSONObject(raw)
            val current = json.getJSONObject("current")
            val daily = json.getJSONObject("daily")
            WeatherSnapshot(
                temperatureC = current.optDouble("temperature_2m").takeUnless { it.isNaN() },
                apparentC = current.optDouble("apparent_temperature").takeUnless { it.isNaN() },
                humidity = current.optInt("relative_humidity_2m"),
                windKmh = current.optDouble("wind_speed_10m").takeUnless { it.isNaN() },
                weatherCode = current.optInt("weather_code"),
                maxC = daily.getJSONArray("temperature_2m_max").optDouble(0).takeUnless { it.isNaN() },
                minC = daily.getJSONArray("temperature_2m_min").optDouble(0).takeUnless { it.isNaN() },
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseSnapshot(
        raw: String,
        city: String,
        lat: Double,
        lon: Double,
        fromCache: Boolean,
    ): WeatherSnapshot? {
        return try {
            val json = JSONObject(raw)
            WeatherSnapshot(
                city = city,
                latitude = lat,
                longitude = lon,
                temperatureC = json.optDouble("temperatureC").takeIf { json.has("temperatureC") },
                apparentC = json.optDouble("apparentC").takeIf { json.has("apparentC") },
                humidity = json.optInt("humidity").takeIf { json.has("humidity") },
                windKmh = json.optDouble("windKmh").takeIf { json.has("windKmh") },
                weatherCode = json.optInt("weatherCode").takeIf { json.has("weatherCode") },
                minC = json.optDouble("minC").takeIf { json.has("minC") },
                maxC = json.optDouble("maxC").takeIf { json.has("maxC") },
                updatedAtMs = json.optLong("updatedAtMs"),
                fromCache = fromCache,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun encode(snapshot: WeatherSnapshot): String {
        return JSONObject().apply {
            snapshot.temperatureC?.let { put("temperatureC", it) }
            snapshot.apparentC?.let { put("apparentC", it) }
            snapshot.humidity?.let { put("humidity", it) }
            snapshot.windKmh?.let { put("windKmh", it) }
            snapshot.weatherCode?.let { put("weatherCode", it) }
            snapshot.minC?.let { put("minC", it) }
            snapshot.maxC?.let { put("maxC", it) }
            put("updatedAtMs", snapshot.updatedAtMs)
        }.toString()
    }

    companion object {
        const val DEFAULT_CITY = "Кишинёв"
        const val DEFAULT_LAT = 47.0105
        const val DEFAULT_LON = 28.8638
        private const val REFRESH_MS = 10 * 60 * 1000L

        private val KEY_CITY = stringPreferencesKey("city")
        private val KEY_LAT = doublePreferencesKey("lat")
        private val KEY_LON = doublePreferencesKey("lon")
        private val KEY_CACHE = stringPreferencesKey("cache")

        fun formatTemp(value: Double?): String {
            if (value == null || value.isNaN()) return "—"
            val n = value.roundToInt()
            return if (n > 0) "+$n°" else "$n°"
        }

        fun conditionLabel(code: Int?): String {
            return when (code) {
                null -> "Нет данных"
                0 -> "Ясно"
                1 -> "Малооблачно"
                2 -> "Переменная облачность"
                3 -> "Облачно"
                45, 48 -> "Туман"
                in 51..57 -> "Морось"
                in 61..67 -> "Дождь"
                in 71..77 -> "Снег"
                in 80..82 -> "Ливень"
                in 85..86 -> "Снегопад"
                in 95..99 -> "Гроза"
                else -> "Облачно"
            }
        }
    }
}
