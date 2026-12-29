package com.palantir.client.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.palantir.client.BrightnessSource
import com.palantir.client.ConnectionMode
import com.palantir.client.LinkState
import com.palantir.client.PalantirUiState
import com.palantir.client.PcNotification
import com.palantir.client.RightPanelMode
import com.palantir.client.WeatherRepository
import com.palantir.client.WeatherSnapshot
import com.palantir.client.ui.theme.PalantirAccent
import com.palantir.client.ui.theme.PalantirBg
import com.palantir.client.ui.theme.PalantirBorder
import com.palantir.client.ui.theme.PalantirCard
import com.palantir.client.ui.theme.PalantirMuted
import com.palantir.client.ui.theme.PalantirOk
import com.palantir.client.ui.theme.PalantirSun
import com.palantir.client.ui.theme.PalantirText
import com.palantir.client.ui.theme.PalantirWarn
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val Ru = Locale.forLanguageTag("ru")
private val CardShape = RoundedCornerShape(16.dp)
private val TelegramBlue = Color(0xFF26A5E4)
private val TabularNums = "tnum"

@Composable
fun PalantirScreen(
    state: PalantirUiState,
    weather: WeatherSnapshot,
    artwork: android.graphics.Bitmap?,
    unreadTelegram: Int,
    onModeChange: (ConnectionMode) -> Unit,
    brightnessSource: BrightnessSource,
    onBrightnessSourceChange: (BrightnessSource) -> Unit,
    onTogglePlayback: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenPermissions: () -> Unit,
    onRefreshWeather: () -> Unit,
    onSaveWeatherLocation: (String, Double, Double) -> Unit,
    onTelegramOpened: () -> Unit,
    onTelegramCleared: () -> Unit,
    onTelegramSync: (List<PcNotification>) -> Unit,
) {
    var showCityDialog by remember { mutableStateOf(false) }
    var rightPanelMode by remember { mutableStateOf(RightPanelMode.SPLIT) }
    var toast by remember { mutableStateOf<PcNotification?>(null) }
    var toastPrimed by remember { mutableStateOf(false) }
    var lastToastKey by remember { mutableStateOf("") }

    LaunchedEffect(state.notifications) {
        onTelegramSync(state.notifications)
        val newest = state.notifications.maxByOrNull { it.timestamp } ?: state.notifications.firstOrNull()
        if (newest == null) return@LaunchedEffect
        if (!toastPrimed) {
            lastToastKey = newest.key
            toastPrimed = true
            return@LaunchedEffect
        }
        if (newest.key != lastToastKey) {
            lastToastKey = newest.key
            toast = newest
        }
    }
    LaunchedEffect(toast?.key) {
        if (toast != null) {
            delay(12_000)
            toast = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PalantirBg)
            .safeDrawingPadding()
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Header(
                state = state,
                unreadTelegram = unreadTelegram,
                brightnessSource = brightnessSource,
                onModeChange = onModeChange,
                onBrightnessSourceChange = onBrightnessSourceChange,
                onOpenPermissions = onOpenPermissions,
                onOpenTelegram = {
                    rightPanelMode = if (rightPanelMode == RightPanelMode.TELEGRAM_EXPANDED) {
                        RightPanelMode.SPLIT
                    } else {
                        RightPanelMode.TELEGRAM_EXPANDED
                    }
                    onTelegramOpened()
                },
            )
            Spacer(Modifier.height(10.dp))
            Box(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.58f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricsRow(state)
                        MediaCard(
                            state = state,
                            artwork = artwork,
                            onTogglePlayback = onTogglePlayback,
                            onNext = onNext,
                            onPrevious = onPrevious,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    RightSplitPanel(
                        mode = rightPanelMode,
                        weather = weather,
                        notifications = state.notifications,
                        unreadTelegram = unreadTelegram,
                        onModeChange = { rightPanelMode = it },
                        onRefreshWeather = onRefreshWeather,
                        onEditCity = { showCityDialog = true },
                        onTelegramCleared = onTelegramCleared,
                        modifier = Modifier
                            .weight(0.42f)
                            .fillMaxHeight(),
                    )
                }

                if (state.link != LinkState.ONLINE) {
                    StandbyOverlay(state)
                }

                TelegramToast(
                    notification = toast,
                    onDismiss = { toast = null },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp),
                )
            }
        }
    }

    if (showCityDialog) {
        CityDialog(
            weather = weather,
            onDismiss = { showCityDialog = false },
            onSave = { city, lat, lon ->
                onSaveWeatherLocation(city, lat, lon)
                showCityDialog = false
            },
        )
    }
}

@Composable
private fun Header(
    state: PalantirUiState,
    unreadTelegram: Int,
    brightnessSource: BrightnessSource,
    onModeChange: (ConnectionMode) -> Unit,
    onBrightnessSourceChange: (BrightnessSource) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenTelegram: () -> Unit,
) {
    val statusColor = when (state.link) {
        LinkState.ONLINE -> Color(0xFF22C55E)
        LinkState.CONNECTING -> Color(0xFFEAB308)
        LinkState.DISCONNECTED -> Color(0xFF38BDF8)
    }
    val shownTransport = state.preferredMode

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .combinedClickable(
                    onClick = {},
                    onLongClick = onOpenPermissions,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(statusColor),
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = "PALANTIR",
                    color = PalantirText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = state.hostname.ifBlank { "DESKTOP-PTTA0BF" },
                    color = PalantirMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HudClock()
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            SegmentedPillToggle(
                leftLabel = "USB",
                rightLabel = "Wi-Fi",
                leftSelected = shownTransport == ConnectionMode.USB,
                onLeftClick = { onModeChange(ConnectionMode.USB) },
                onRightClick = { onModeChange(ConnectionMode.WIFI) },
            )
            SegmentedPillToggle(
                leftLabel = "Авто",
                rightLabel = "Монитор",
                leftSelected = brightnessSource == BrightnessSource.SENSOR,
                onLeftClick = { onBrightnessSourceChange(BrightnessSource.SENSOR) },
                onRightClick = { onBrightnessSourceChange(BrightnessSource.MONITOR) },
            )
            TelegramBadge(unread = unreadTelegram, onClick = onOpenTelegram)
        }
    }
}

@Composable
private fun HudClock() {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }
    val time = remember(now) {
        LocalDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault())
    }
    val pulse = rememberInfiniteTransition(label = "colon")
    val colonAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "colonAlpha",
    )
    val date = remember(time.dayOfYear) {
        time.format(DateTimeFormatter.ofPattern("EEE, d MMM", Ru))
            .replace(".", "")
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Ru) else it.toString() }
    }

    Row(
        modifier = Modifier
            .wrapContentWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(PalantirCard)
            .border(1.dp, PalantirBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = time.format(DateTimeFormatter.ofPattern("HH")),
            color = PalantirText,
            fontSize = 30.sp,
            fontWeight = FontWeight.Light,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TabularNums),
        )
        Text(
            text = ":",
            color = PalantirAccent,
            fontSize = 28.sp,
            fontWeight = FontWeight.Light,
            modifier = Modifier
                .padding(horizontal = 1.dp)
                .alpha(colonAlpha),
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TabularNums),
        )
        Text(
            text = time.format(DateTimeFormatter.ofPattern("mm")),
            color = PalantirText,
            fontSize = 30.sp,
            fontWeight = FontWeight.Light,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TabularNums),
        )
        Spacer(Modifier.width(6.dp))
        Column {
            Text(
                text = time.format(DateTimeFormatter.ofPattern("ss")),
                color = PalantirAccent.copy(alpha = 0.7f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = TabularNums),
            )
            Text(
                text = date,
                color = PalantirMuted,
                fontSize = 11.sp,
                letterSpacing = 0.5.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TelegramBadge(unread: Int, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(PalantirCard)
            .border(1.dp, PalantirBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Send,
            contentDescription = "Telegram",
            tint = TelegramBlue,
            modifier = Modifier.size(16.dp),
        )
        if (unread > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 2.dp)
                    .clip(CircleShape)
                    .background(TelegramBlue)
                    .padding(horizontal = 3.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (unread > 9) "9+" else unread.toString(),
                    color = PalantirText,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TelegramToast(
    notification: PcNotification?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var shown by remember { mutableStateOf(notification) }
    if (notification != null) shown = notification
    AnimatedVisibility(
        visible = notification != null,
        modifier = modifier,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        val item = shown ?: return@AnimatedVisibility
        Row(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .shadow(10.dp, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF121C29))
                .border(1.dp, TelegramBlue.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(TelegramBlue),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Send,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title.ifBlank { item.app.ifBlank { "Telegram" } },
                    color = PalantirText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.body.ifBlank { item.title },
                    color = PalantirMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Закрыть",
                tint = PalantirMuted,
                modifier = Modifier
                    .size(20.dp)
                    .clickable(onClick = onDismiss),
            )
        }
    }
}

@Composable
private fun TelegramNotificationsDialog(
    notifications: List<PcNotification>,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Telegram") },
        text = {
            if (notifications.isEmpty()) {
                Text("Пока нет сообщений", color = PalantirMuted)
            } else {
                LazyColumn(
                    modifier = Modifier.height(240.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(notifications, key = { it.key }) { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(PalantirBg)
                                .padding(10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = item.title.ifBlank { "Telegram" },
                                    color = PalantirText,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = formatNoteTime(item.timestamp),
                                    color = PalantirMuted,
                                    fontSize = 11.sp,
                                )
                            }
                            if (item.body.isNotBlank()) {
                                Text(
                                    text = item.body,
                                    color = PalantirMuted,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        },
        dismissButton = {
            TextButton(onClick = onClear) { Text("Очистить") }
        },
    )
}

@Composable
private fun MetricsRow(state: PalantirUiState) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        MetricCard("CPU", "${state.cpu}%", state.cpu / 100f, Modifier.weight(1f))
        MetricCard("RAM", "${state.ram}%", state.ram / 100f, Modifier.weight(1f))
        MetricCard("UP", "${state.netUpKb} KB/s", null, Modifier.weight(1f))
        MetricCard("DOWN", "${state.netDownKb} KB/s", null, Modifier.weight(1f))
    }
}

@Composable
private fun MetricCard(
    label: String,
    value: String,
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(PalantirCard)
            .border(1.dp, PalantirBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(label, color = PalantirMuted, fontSize = 11.sp)
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            color = PalantirText,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (progress != null) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(8.dp)),
                color = PalantirAccent,
                trackColor = PalantirBorder,
            )
        } else {
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun MediaCard(
    state: PalantirUiState,
    artwork: android.graphics.Bitmap?,
    onTogglePlayback: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playing = state.media.isPlaying
    val borderColor = if (playing) PalantirAccent.copy(alpha = 0.35f) else PalantirBorder
    val cover = artwork?.takeIf { state.media.hasTrack }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(PalantirCard)
            .border(1.dp, borderColor, CardShape),
    ) {
        if (cover != null) {
            Image(
                bitmap = cover.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(26.dp)
                    .alpha(0.42f),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC0D1117)),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                PalantirAccent.copy(alpha = 0.14f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.media.hasTrack) {
                    Equalizer(playing = playing)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (playing) "СЕЙЧАС ИГРАЕТ" else "ПАУЗА",
                        color = if (playing) PalantirAccent else PalantirMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                } else {
                    Text("ПЛЕЕР", color = PalantirMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (state.media.hasTrack) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF123044), Color(0xFF0D1B2A)),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (cover != null) {
                            Image(
                                bitmap = cover.asImageBitmap(),
                                contentDescription = state.media.album.ifBlank { state.media.title },
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = PalantirAccent,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.media.title.ifBlank { "Без названия" },
                            color = PalantirText,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = state.media.artist.ifBlank { "Неизвестный исполнитель" },
                            color = PalantirMuted,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Text(
                    text = "Ничего не играет",
                    color = PalantirMuted,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundControl(onClick = onPrevious) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Назад",
                        tint = PalantirText,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(PalantirAccent)
                        .clickable(onClick = onTogglePlayback),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Пауза",
                        tint = PalantirBg,
                        modifier = Modifier.size(34.dp),
                    )
                }
                RoundControl(onClick = onNext) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Дальше",
                        tint = PalantirText,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RoundControl(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(PalantirBg.copy(alpha = 0.6f))
            .border(1.dp, PalantirBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun Equalizer(playing: Boolean) {
    val transition = rememberInfiniteTransition(label = "eq")
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(14.dp),
    ) {
        repeat(3) { index ->
            val pulse by transition.animateFloat(
                initialValue = 0.35f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(420 + index * 90, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "bar$index",
            )
            val fraction = if (playing) pulse else 0.35f
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(fraction)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (playing) PalantirAccent else PalantirMuted),
            )
        }
    }
}

@Composable
private fun RightSplitPanel(
    mode: RightPanelMode,
    weather: WeatherSnapshot,
    notifications: List<PcNotification>,
    unreadTelegram: Int,
    onModeChange: (RightPanelMode) -> Unit,
    onRefreshWeather: () -> Unit,
    onEditCity: () -> Unit,
    onTelegramCleared: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val weatherWeight by animateFloatAsState(
        targetValue = when (mode) {
            RightPanelMode.SPLIT -> 1.08f
            RightPanelMode.WEATHER_EXPANDED -> 1f
            RightPanelMode.TELEGRAM_EXPANDED -> 0.001f
        },
        animationSpec = tween(320),
        label = "weatherWeight",
    )
    val telegramWeight by animateFloatAsState(
        targetValue = when (mode) {
            RightPanelMode.SPLIT -> 0.92f
            RightPanelMode.WEATHER_EXPANDED -> 0.001f
            RightPanelMode.TELEGRAM_EXPANDED -> 1f
        },
        animationSpec = tween(320),
        label = "telegramWeight",
    )

    Column(
        modifier = modifier.animateContentSize(animationSpec = tween(320)),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AnimatedVisibility(
            visible = mode != RightPanelMode.TELEGRAM_EXPANDED,
            modifier = Modifier.weight(weatherWeight.coerceAtLeast(0.001f)),
            enter = expandVertically(animationSpec = tween(320)) + fadeIn(tween(220)),
            exit = shrinkVertically(animationSpec = tween(280)) + fadeOut(tween(180)),
        ) {
            WeatherCard(
                weather = weather,
                compact = mode == RightPanelMode.SPLIT,
                onRefresh = onRefreshWeather,
                onEditCity = onEditCity,
                onToggleExpand = {
                    onModeChange(
                        if (mode == RightPanelMode.WEATHER_EXPANDED) {
                            RightPanelMode.SPLIT
                        } else {
                            RightPanelMode.WEATHER_EXPANDED
                        },
                    )
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        AnimatedVisibility(
            visible = mode != RightPanelMode.WEATHER_EXPANDED,
            modifier = Modifier.weight(telegramWeight.coerceAtLeast(0.001f)),
            enter = expandVertically(animationSpec = tween(320)) + fadeIn(tween(220)),
            exit = shrinkVertically(animationSpec = tween(280)) + fadeOut(tween(180)),
        ) {
            TelegramPanel(
                notifications = notifications,
                unread = unreadTelegram,
                expanded = mode == RightPanelMode.TELEGRAM_EXPANDED,
                onToggleExpand = {
                    onModeChange(
                        if (mode == RightPanelMode.TELEGRAM_EXPANDED) {
                            RightPanelMode.SPLIT
                        } else {
                            RightPanelMode.TELEGRAM_EXPANDED
                        },
                    )
                },
                onClear = onTelegramCleared,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun WeatherCard(
    weather: WeatherSnapshot,
    compact: Boolean,
    onRefresh: () -> Unit,
    onEditCity: () -> Unit,
    onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visual = weatherVisual(weather.weatherCode)
    Column(
        modifier = modifier
            .clip(CardShape)
            .background(PalantirCard)
            .border(1.dp, PalantirBorder, CardShape)
            .combinedClickable(onClick = onToggleExpand, onLongClick = onEditCity)
            .padding(if (compact) 10.dp else 14.dp),
        verticalArrangement = if (compact) Arrangement.spacedBy(6.dp) else Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = weather.city,
                    color = PalantirText,
                    fontSize = if (compact) 15.sp else 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = weatherUpdatedLabel(weather),
                    color = PalantirMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(PalantirBg)
                    .border(1.dp, PalantirBorder, CircleShape)
                    .clickable(onClick = onRefresh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Обновить",
                    tint = PalantirAccent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = WeatherRepository.formatTemp(weather.temperatureC),
                color = PalantirText,
                fontSize = if (compact) 30.sp else 52.sp,
                fontWeight = FontWeight.Light,
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Icon(
                    imageVector = visual.icon,
                    contentDescription = visual.label,
                    tint = visual.tint,
                    modifier = Modifier.size(if (compact) 26.dp else 36.dp),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (weather.hasData) visual.label else (weather.error ?: "Загрузка…"),
                    color = PalantirMuted,
                    fontSize = if (compact) 12.sp else 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (compact) {
            Spacer(Modifier.weight(1f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
            ) {
                WeatherMetric("Ощущ.", WeatherRepository.formatTemp(weather.apparentC), Modifier.weight(1f).fillMaxHeight(), compact = true)
                WeatherMetric("Влажн.", weather.humidity?.let { "$it%" } ?: "—", Modifier.weight(1f).fillMaxHeight(), compact = true)
                WeatherMetric(
                    "Ветер",
                    weather.windKmh?.takeIf { !it.isNaN() }?.let { "${it.roundToInt()} км/ч" } ?: "—",
                    Modifier.weight(1f).fillMaxHeight(),
                    compact = true,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    WeatherMetric("Ощущается", WeatherRepository.formatTemp(weather.apparentC), Modifier.weight(1f))
                    WeatherMetric(
                        "Влажность",
                        weather.humidity?.let { "$it%" } ?: "—",
                        Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    WeatherMetric(
                        "Ветер",
                        weather.windKmh?.takeIf { !it.isNaN() }?.let { "${it.roundToInt()} км/ч" } ?: "—",
                        Modifier.weight(1f),
                    )
                    WeatherMetric(
                        "Мин / Макс",
                        "${WeatherRepository.formatTemp(weather.minC)} / ${WeatherRepository.formatTemp(weather.maxC)}",
                        Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun TelegramPanel(
    notifications: List<PcNotification>,
    unread: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(CardShape)
            .background(PalantirCard)
            .border(1.dp, PalantirBorder, CardShape)
            .clickable(onClick = onToggleExpand)
            .padding(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(TelegramBlue),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Send,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Telegram",
                color = PalantirText,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f),
            )
            if (unread > 0) {
                Text(
                    text = if (unread > 9) "9+" else unread.toString(),
                    color = TelegramBlue,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = "Очистить",
                color = PalantirMuted,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onClear)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        if (notifications.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onToggleExpand),
                contentAlignment = Alignment.Center,
            ) {
                Text("Пока нет сообщений", color = PalantirMuted, fontSize = 13.sp)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(notifications, key = { it.key }) { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PalantirBg)
                            .clickable(onClick = onToggleExpand)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.title.ifBlank { "Telegram" },
                                color = PalantirText,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = formatNoteTime(item.timestamp),
                                color = PalantirMuted,
                                fontSize = 11.sp,
                            )
                        }
                        if (item.body.isNotBlank()) {
                            Text(
                                text = item.body,
                                color = PalantirMuted,
                                fontSize = 12.sp,
                                maxLines = if (expanded) 3 else 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(PalantirBg)
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 5.dp else 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            label,
            color = PalantirMuted,
            fontSize = if (compact) 10.sp else 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            color = PalantirText,
            fontSize = if (compact) 13.sp else 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
        )
    }
}

@Composable
private fun CityDialog(
    weather: WeatherSnapshot,
    onDismiss: () -> Unit,
    onSave: (String, Double, Double) -> Unit,
) {
    var city by remember { mutableStateOf(weather.city) }
    var lat by remember { mutableStateOf(weather.latitude.toString()) }
    var lon by remember { mutableStateOf(weather.longitude.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Город для погоды") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("Город") }, singleLine = true)
                OutlinedTextField(
                    value = lat,
                    onValueChange = { lat = it },
                    label = { Text("Широта") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = lon,
                    onValueChange = { lon = it },
                    label = { Text("Долгота") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val latitude = lat.replace(',', '.').toDoubleOrNull() ?: return@TextButton
                    val longitude = lon.replace(',', '.').toDoubleOrNull() ?: return@TextButton
                    onSave(city.trim().ifBlank { WeatherRepository.DEFAULT_CITY }, latitude, longitude)
                },
            ) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}

@Composable
private fun StandbyOverlay(state: PalantirUiState) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val clock = remember(now) {
        LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE60D1117)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(clock, color = PalantirText, fontSize = 72.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (state.endpoint.isNotBlank()) {
                    state.endpoint
                } else {
                    "USB и Wi-Fi · автопоиск ПК"
                },
                color = PalantirMuted,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(state.statusText, color = PalantirWarn, fontSize = 16.sp)
        }
    }
}

private data class WeatherVisual(
    val icon: ImageVector,
    val tint: Color,
    val label: String,
)

private fun weatherVisual(code: Int?): WeatherVisual {
    val label = WeatherRepository.conditionLabel(code)
    return when (code) {
        0, 1 -> WeatherVisual(Icons.Rounded.WbSunny, PalantirSun, label)
        2 -> WeatherVisual(Icons.Rounded.Cloud, PalantirAccent, label)
        3 -> WeatherVisual(Icons.Rounded.Cloud, PalantirAccent, label)
        45, 48 -> WeatherVisual(Icons.Rounded.BlurOn, PalantirMuted, label)
        in 51..57 -> WeatherVisual(Icons.Rounded.Grain, PalantirAccent, label)
        in 61..67, in 80..82 -> WeatherVisual(Icons.Rounded.WaterDrop, PalantirAccent, label)
        in 71..77, in 85..86 -> WeatherVisual(Icons.Rounded.AcUnit, PalantirAccent, label)
        in 95..99 -> WeatherVisual(Icons.Rounded.Thunderstorm, PalantirWarn, label)
        else -> WeatherVisual(Icons.Rounded.Cloud, PalantirAccent, label)
    }
}

private fun formatNoteTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    val millis = if (timestamp < 10_000_000_000L) timestamp * 1000 else timestamp
    return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm"))
}

private fun weatherUpdatedLabel(weather: WeatherSnapshot): String {
    if (weather.loading && !weather.hasData) return "Обновление…"
    if (weather.updatedAtMs <= 0L) return if (weather.loading) "Обновление…" else "Нажмите, чтобы обновить"
    val time = LocalDateTime.ofInstant(Instant.ofEpochMilli(weather.updatedAtMs), ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm"))
    return if (weather.fromCache) "Кэш · $time" else "Обновлено · $time"
}
