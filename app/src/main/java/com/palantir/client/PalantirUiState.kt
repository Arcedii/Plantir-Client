package com.palantir.client

enum class ConnectionMode {
    USB,
    WIFI,
}

enum class LinkState {
    DISCONNECTED,
    CONNECTING,
    ONLINE,
}

enum class RightPanelMode {
    SPLIT,
    WEATHER_EXPANDED,
    TELEGRAM_EXPANDED,
}

enum class BrightnessSource {
    SENSOR,
    MONITOR,
}

data class MediaInfo(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val source: String = "",
    val artId: String = "",
    val isPlaying: Boolean = false,
) {
    val hasTrack: Boolean
        get() = title.isNotBlank() || artist.isNotBlank()
}

data class PcNotification(
    val id: String = "",
    val app: String = "",
    val title: String = "",
    val body: String = "",
    val timestamp: Long = 0L,
) {
    val key: String
        get() = id.ifBlank { "$timestamp|$title|$body" }
}

data class PalantirUiState(
    val preferredMode: ConnectionMode = ConnectionMode.USB,
    val activeTransport: ConnectionMode = ConnectionMode.USB,
    val link: LinkState = LinkState.DISCONNECTED,
    val hostname: String = "",
    val deviceId: String = "",
    val cpu: Int = 0,
    val ram: Int = 0,
    val netUpKb: Int = 0,
    val netDownKb: Int = 0,
    val brightness: Int = -1,
    val pcSleep: Boolean = false,
    val media: MediaInfo = MediaInfo(),
    val notifications: List<PcNotification> = emptyList(),
    val endpoint: String = "",
    val statusText: String = "Нет связи",
)
