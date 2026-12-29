package com.palantir.client

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class PalantirViewModel(application: Application) : AndroidViewModel(application) {
    private val connection = PalantirRuntime.connection(application)
    private val weather = PalantirRuntime.weather(application)
    private val artworkLoader = ArtworkLoader()
    private val telegramInbox = TelegramInbox(application)
    private val brightnessStore = BrightnessStore(application)

    val state = connection.state
    val weatherState = weather.state
    val artwork: StateFlow<Bitmap?> = artworkLoader.bitmap
    private val _brightnessSource = MutableStateFlow(BrightnessSource.MONITOR)
    val brightnessSource: StateFlow<BrightnessSource> = _brightnessSource.asStateFlow()

    private val seenTelegramIds = linkedSetOf<String>()
    private val _unreadTelegram = MutableStateFlow(0)
    val unreadTelegram: StateFlow<Int> = _unreadTelegram.asStateFlow()
    private val _telegramNotifications = MutableStateFlow<List<PcNotification>>(emptyList())
    val telegramNotifications: StateFlow<List<PcNotification>> = _telegramNotifications.asStateFlow()

    init {
        PalantirService.start(application)
        weather.start()
        viewModelScope.launch {
            _brightnessSource.value = brightnessStore.restore()
        }
        viewModelScope.launch {
            telegramInbox.restore()
            publishTelegram(connection.state.value.notifications)
        }
        viewModelScope.launch {
            connection.state
                .map { it.notifications }
                .distinctUntilChanged()
                .collect { publishTelegram(it) }
        }
        viewModelScope.launch {
            connection.state
                .map { Triple(it.link, it.endpoint, it.media.artId) }
                .distinctUntilChanged()
                .collect { (link, endpoint, artId) ->
                    if (link == LinkState.ONLINE) {
                        artworkLoader.sync(endpoint, artId)
                    } else {
                        artworkLoader.sync("", "")
                    }
                }
        }
    }

    private fun publishTelegram(raw: List<PcNotification>) {
        val visible = telegramInbox.visible(raw)
        _telegramNotifications.value = visible
        syncTelegramUnread(visible)
    }

    fun setMode(mode: ConnectionMode) = connection.setMode(mode)

    fun setBrightnessSource(source: BrightnessSource) {
        if (_brightnessSource.value == source) return
        _brightnessSource.value = source
        viewModelScope.launch { brightnessStore.save(source) }
    }

    fun togglePlayback() = connection.sendMedia("toggle")

    fun nextTrack() = connection.sendMedia("next")

    fun previousTrack() = connection.sendMedia("prev")

    fun refreshWeather() = weather.refreshNow()

    fun saveWeatherLocation(city: String, latitude: Double, longitude: Double) {
        weather.saveLocation(city, latitude, longitude)
    }

    fun syncTelegramUnread(notifications: List<PcNotification>) {
        val unread = notifications.count { it.key !in seenTelegramIds }
        _unreadTelegram.value = unread
    }

    fun markTelegramRead(notifications: List<PcNotification>) {
        notifications.forEach { seenTelegramIds += it.key }
        _unreadTelegram.value = 0
    }

    fun clearTelegram() {
        viewModelScope.launch {
            telegramInbox.clear(connection.state.value.notifications)
            seenTelegramIds.clear()
            _unreadTelegram.value = 0
            publishTelegram(connection.state.value.notifications)
        }
    }
}
