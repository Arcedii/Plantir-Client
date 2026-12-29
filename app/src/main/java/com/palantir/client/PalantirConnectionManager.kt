package com.palantir.client

import android.content.Context
import android.net.wifi.WifiManager
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

private val Context.palantirStore by preferencesDataStore(name = "palantir")

class PalantirConnectionManager(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .pingInterval(8, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .connectTimeout(4, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val _state = MutableStateFlow(PalantirUiState())
    val state: StateFlow<PalantirUiState> = _state.asStateFlow()

    private var loopJob: Job? = null
    private var socket: WebSocket? = null
    private val started = AtomicBoolean(false)
    @Volatile private var sessionMode: ConnectionMode? = null
    @Volatile private var lastMessageAt = 0L

    fun start() {
        if (!started.compareAndSet(false, true)) return
        loopJob = scope.launch {
            restorePrefs()
            while (isActive) {
                val connected = connectOnce()
                if (!connected) {
                    _state.update {
                        it.copy(
                            link = LinkState.DISCONNECTED,
                            statusText = "Нет связи",
                        )
                    }
                }
                delay(if (connected) 400 else RECONNECT_MS)
            }
        }
    }

    fun stop() {
        started.set(false)
        loopJob?.cancel()
        loopJob = null
        socket?.close(1000, "stop")
        socket = null
    }

    fun setMode(mode: ConnectionMode) {
        _state.update {
            it.copy(
                preferredMode = mode,
                activeTransport = mode,
                statusText = "Переключение...",
            )
        }
        persistMode(mode)
        sessionMode = null
        socket?.close(1000, "mode")
    }

    fun sendMedia(action: String) {
        socket?.send("""{"type":"media","action":"$action"}""")
    }

    fun lastDataAt(): Long = lastMessageAt

    fun hasFreshData(maxAgeMs: Long = DATA_TIMEOUT_MS): Boolean {
        if (_state.value.pcSleep) return false
        val at = lastMessageAt
        return at > 0L && System.currentTimeMillis() - at <= maxAgeMs
    }

    private fun persistMode(mode: ConnectionMode) {
        scope.launch {
            appContext.palantirStore.edit { prefs ->
                prefs[KEY_MODE] = mode.name
            }
        }
    }

    private suspend fun restorePrefs() {
        val prefs = appContext.palantirStore.data.first()
        val mode = runCatching {
            ConnectionMode.valueOf(prefs[KEY_MODE] ?: ConnectionMode.USB.name)
        }.getOrDefault(ConnectionMode.USB)
        _state.update { it.copy(preferredMode = mode, activeTransport = mode) }
    }

    private suspend fun connectOnce(): Boolean {
        _state.update {
            it.copy(link = LinkState.CONNECTING, statusText = "Подключение...")
        }

        val requested = _state.value.preferredMode
        val target = resolveTarget()
        if (_state.value.preferredMode != requested) return false
        if (target == null) {
            _state.update {
                it.copy(
                    link = LinkState.DISCONNECTED,
                    statusText = if (requested == ConnectionMode.USB) {
                        "Нет USB-туннеля и ПК не найден по Wi-Fi"
                    } else {
                        "ПК не найден по Wi-Fi"
                    },
                )
            }
            return false
        }
        _state.update {
            it.copy(
                endpoint = "${target.ip}:${target.port}",
                activeTransport = target.mode,
            )
        }

        val opened = openSocket(target)
        if (!opened) return false

        sessionMode = _state.value.preferredMode
        var lastUsbRetryAt = System.currentTimeMillis()

        // Держим сессию, пока сокет жив и пользователь не сменил режим.
        while (started.get() && socket != null && _state.value.link == LinkState.ONLINE) {
            delay(250)
            if (_state.value.preferredMode != sessionMode) break
            if (System.currentTimeMillis() - lastMessageAt > DATA_TIMEOUT_MS) break

            // Если сидим на Wi-Fi как запасном канале, пробуем вернуться на USB.
            if (
                _state.value.preferredMode == ConnectionMode.USB &&
                target.mode == ConnectionMode.WIFI &&
                System.currentTimeMillis() - lastUsbRetryAt > USB_RETRY_MS
            ) {
                lastUsbRetryAt = System.currentTimeMillis()
                if (probeUsb()) break
            }
        }
        sessionMode = null
        socket?.close(1000, "reconnect")
        socket = null
        _state.update {
            it.copy(link = LinkState.DISCONNECTED, pcSleep = false, statusText = "Нет связи")
        }
        return true
    }

    private suspend fun resolveTarget(): Target? {
        val preferred = _state.value.preferredMode
        val order = if (preferred == ConnectionMode.USB) {
            listOf(ConnectionMode.USB, ConnectionMode.WIFI)
        } else {
            listOf(ConnectionMode.WIFI, ConnectionMode.USB)
        }

        for (mode in order) {
            val target = if (mode == ConnectionMode.USB) resolveUsb() else resolveWifi()
            if (target != null) return target
        }
        return null
    }

    private suspend fun resolveUsb(): Target? {
        _state.update {
            it.copy(
                activeTransport = ConnectionMode.USB,
                statusText = "USB: проверка туннеля...",
            )
        }
        repeat(USB_PROBE_ATTEMPTS) { attempt ->
            if (probeUsb()) {
                return Target("127.0.0.1", WS_PORT, ConnectionMode.USB)
            }
            if (attempt < USB_PROBE_ATTEMPTS - 1) delay(400)
        }
        return null
    }

    private suspend fun probeUsb(): Boolean {
        // TCP-проверка без лишнего WebSocket: reverse часто поднимается с задержкой.
        return withContext(Dispatchers.IO) {
            try {
                java.net.Socket().use { sock ->
                    sock.connect(java.net.InetSocketAddress("127.0.0.1", WS_PORT), 700)
                    true
                }
            } catch (_: Exception) {
                false
            }
        }
    }

    private suspend fun resolveWifi(): Target? {
        _state.update {
            it.copy(
                activeTransport = ConnectionMode.WIFI,
                statusText = "Wi-Fi: поиск ПК...",
            )
        }
        val prefs = appContext.palantirStore.data.first()
        val lastIp = prefs[KEY_LAST_IP].orEmpty()
        val lastPort = prefs[KEY_LAST_PORT] ?: WS_PORT
        if (lastIp.isNotBlank() && probeWebSocket(lastIp, lastPort)) {
            return Target(lastIp, lastPort, ConnectionMode.WIFI)
        }

        val discovered = discoverPc() ?: return null
        if (!probeWebSocket(discovered.ip, discovered.port)) {
            return null
        }
        appContext.palantirStore.edit { store ->
            store[KEY_LAST_IP] = discovered.ip
            store[KEY_LAST_PORT] = discovered.port
        }
        return Target(discovered.ip, discovered.port, ConnectionMode.WIFI)
    }

    private suspend fun probeWebSocket(ip: String, port: Int): Boolean {
        return withTimeoutOrNull(PROBE_MS) {
            suspendCancellableCoroutine { cont ->
                val request = Request.Builder().url(wsUrl(ip, port)).build()
                val probe = client.newWebSocket(
                    request,
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            webSocket.close(1000, "probe")
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            if (cont.isActive) cont.resume(false)
                        }
                    },
                )
                cont.invokeOnCancellation { probe.cancel() }
            }
        } ?: false
    }

    private suspend fun openSocket(target: Target): Boolean {
        return withTimeoutOrNull(PROBE_MS) {
            suspendCancellableCoroutine { cont ->
                val request = Request.Builder().url(wsUrl(target.ip, target.port)).build()
                val webSocket = client.newWebSocket(
                    request,
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            socket = webSocket
                            lastMessageAt = System.currentTimeMillis()
                            _state.update {
                                val channel = if (target.mode == ConnectionMode.USB) "USB" else "Wi-Fi"
                                it.copy(
                                    link = LinkState.ONLINE,
                                    activeTransport = target.mode,
                                    statusText = "ONLINE · $channel",
                                )
                            }
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            lastMessageAt = System.currentTimeMillis()
                            applyState(text)
                        }

                        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                            webSocket.close(1000, null)
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            if (socket === webSocket) socket = null
                            _state.update {
                                it.copy(
                                    link = LinkState.DISCONNECTED,
                                    pcSleep = false,
                                    statusText = "Нет связи",
                                )
                            }
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            if (socket === webSocket) socket = null
                            _state.update {
                                it.copy(
                                    link = LinkState.DISCONNECTED,
                                    pcSleep = false,
                                    statusText = "Нет связи",
                                )
                            }
                            if (cont.isActive) cont.resume(false)
                        }
                    },
                )
                cont.invokeOnCancellation { webSocket.cancel() }
            }
        } ?: false
    }

    private fun applyState(raw: String) {
        try {
            val json = JSONObject(raw)
            if (json.optString("type") != "state") return

            val mediaJson = json.optJSONObject("media")
            val media = if (mediaJson == null || mediaJson.length() == 0) {
                MediaInfo()
            } else {
                MediaInfo(
                    title = mediaJson.optString("title"),
                    artist = mediaJson.optString("artist"),
                    album = mediaJson.optString("album"),
                    source = mediaJson.optString("source"),
                    artId = mediaJson.optString("art_id"),
                    isPlaying = mediaJson.optBoolean("is_playing"),
                )
            }

            val notes = buildList {
                val array = json.optJSONArray("notifications") ?: return@buildList
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    add(
                        PcNotification(
                            id = item.optString("id"),
                            app = item.optString("app"),
                            title = item.optString("title"),
                            body = item.optString("body"),
                            timestamp = item.optLong("timestamp"),
                        ),
                    )
                }
            }

            _state.update {
                it.copy(
                    link = LinkState.ONLINE,
                    activeTransport = if (it.endpoint.startsWith("127.0.0.1")) {
                        ConnectionMode.USB
                    } else {
                        ConnectionMode.WIFI
                    },
                    statusText = if (it.endpoint.startsWith("127.0.0.1")) "ONLINE · USB" else "ONLINE · Wi-Fi",
                    hostname = json.optString("hostname"),
                    deviceId = json.optString("device_id"),
                    cpu = json.optInt("cpu"),
                    ram = json.optInt("ram"),
                    netUpKb = json.optInt("net_up_kb"),
                    netDownKb = json.optInt("net_down_kb"),
                    brightness = if (json.has("brightness") && !json.isNull("brightness")) {
                        json.optInt("brightness", -1)
                    } else {
                        -1
                    },
                    pcSleep = json.optBoolean("pc_sleep", false),
                    media = media,
                    notifications = notes,
                )
            }
        } catch (_: Exception) {
        }
    }

    private suspend fun discoverPc(): Target? = withContext(Dispatchers.IO) {
        val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = wifi?.createMulticastLock("palantir-discovery")?.apply {
            setReferenceCounted(false)
            acquire()
        }
        try {
            withTimeoutOrNull(DISCOVER_MS) {
                DatagramSocket().use { udp ->
                    udp.broadcast = true
                    udp.soTimeout = DISCOVER_MS.toInt()
                    val payload = DISCOVER_MAGIC.toByteArray(Charsets.UTF_8)
                    for (address in broadcastAddresses()) {
                        try {
                            udp.send(DatagramPacket(payload, payload.size, address, DISCOVERY_PORT))
                        } catch (_: Exception) {
                        }
                    }

                    val buf = ByteArray(1024)
                    val packet = DatagramPacket(buf, buf.size)
                    udp.receive(packet)
                    val body = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val json = JSONObject(body)
                    val ip = packet.address.hostAddress ?: return@withTimeoutOrNull null
                    val port = json.optInt("port", WS_PORT)
                    Target(ip, port, ConnectionMode.WIFI)
                }
            }
        } catch (_: Exception) {
            null
        } finally {
            if (lock?.isHeld == true) lock.release()
        }
    }

    private fun broadcastAddresses(): List<InetAddress> {
        val result = linkedSetOf<InetAddress>()
        try {
            result += InetAddress.getByName("255.255.255.255")
        } catch (_: Exception) {
        }
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return result.toList()
            for (nif in interfaces) {
                if (!nif.isUp || nif.isLoopback) continue
                for (address in nif.interfaceAddresses) {
                    val broadcast = address.broadcast ?: continue
                    result += broadcast
                }
            }
        } catch (_: Exception) {
        }
        return result.toList()
    }

    private fun wsUrl(ip: String, port: Int) = "ws://$ip:$port/ws"

    private data class Target(
        val ip: String,
        val port: Int,
        val mode: ConnectionMode,
    )

    companion object {
        private const val WS_PORT = 8765
        private const val DISCOVERY_PORT = 8766
        private const val DISCOVER_MAGIC = "DISCOVER_DESK_MONITOR"
        private const val PROBE_MS = 2_000L
        private const val DISCOVER_MS = 2_000L
        private const val RECONNECT_MS = 1_200L
        private const val USB_PROBE_ATTEMPTS = 3
        private const val USB_RETRY_MS = 12_000L
        const val DATA_TIMEOUT_MS = 5_000L

        private val KEY_MODE = stringPreferencesKey("connection_mode")
        private val KEY_LAST_IP = stringPreferencesKey("last_ip")
        private val KEY_LAST_PORT = intPreferencesKey("last_port")
    }
}
