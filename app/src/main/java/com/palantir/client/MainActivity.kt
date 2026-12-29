package com.palantir.client

import android.app.KeyguardManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.palantir.client.ui.PalantirScreen
import com.palantir.client.ui.PermissionsScreen
import com.palantir.client.ui.theme.PalantirTheme

class MainActivity : ComponentActivity() {
    private var permissionTick by mutableIntStateOf(0)
    private lateinit var lightBrightness: LightBrightness

    private val runtimePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissionTick++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        unlockOverLockScreen()
        enableEdgeToEdge()
        hideSystemBars()
        PalantirService.start(this)
        lightBrightness = LightBrightness(this)

        setContent {
            PalantirTheme {
                val viewModel: PalantirViewModel = viewModel()
                val state by viewModel.state.collectAsStateWithLifecycle()
                val weather by viewModel.weatherState.collectAsStateWithLifecycle()
                val artwork by viewModel.artwork.collectAsStateWithLifecycle()
                val unreadTelegram by viewModel.unreadTelegram.collectAsStateWithLifecycle()
                val telegramNotifications by viewModel.telegramNotifications.collectAsStateWithLifecycle()
                val holding by ScreenPower.holding.collectAsStateWithLifecycle()
                val brightnessSource by viewModel.brightnessSource.collectAsStateWithLifecycle()
                var showPermissions by remember { mutableStateOf(false) }
                val permissionItems = remember(permissionTick, showPermissions) {
                    PermissionCatalog.items(this) { requested ->
                        runtimePermissionLauncher.launch(requested)
                    }
                }
                LaunchedEffect(holding) {
                    applyScreenPolicy(keepAwake = holding)
                }
                LaunchedEffect(state.link, state.brightness, state.pcSleep, brightnessSource) {
                    if (::lightBrightness.isInitialized) {
                        val useMonitor = !state.pcSleep &&
                            brightnessSource == BrightnessSource.MONITOR &&
                            state.link == LinkState.ONLINE &&
                            state.brightness > 0
                        if (state.pcSleep) {
                            lightBrightness.pauseForSleep()
                        } else if (useMonitor) {
                            lightBrightness.applyPcPercent(state.brightness)
                        } else {
                            lightBrightness.applyPcPercent(-1)
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    if (showPermissions) {
                        PermissionsScreen(
                            items = permissionItems,
                            onBack = { showPermissions = false },
                        )
                    } else {
                        PalantirScreen(
                            state = state.copy(notifications = telegramNotifications),
                            weather = weather,
                            artwork = artwork,
                            unreadTelegram = unreadTelegram,
                            onModeChange = viewModel::setMode,
                            brightnessSource = brightnessSource,
                            onBrightnessSourceChange = viewModel::setBrightnessSource,
                            onTogglePlayback = viewModel::togglePlayback,
                            onNext = viewModel::nextTrack,
                            onPrevious = viewModel::previousTrack,
                            onOpenPermissions = { showPermissions = true },
                            onRefreshWeather = viewModel::refreshWeather,
                            onSaveWeatherLocation = viewModel::saveWeatherLocation,
                            onTelegramOpened = { viewModel.markTelegramRead(telegramNotifications) },
                            onTelegramCleared = { viewModel.clearTelegram() },
                            onTelegramSync = viewModel::syncTelegramUnread,
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        permissionTick++
        ScreenPower.onActivityVisible(true)
        getSystemService(android.app.NotificationManager::class.java).cancel(8766)
        val holding = ScreenPower.isHolding() || PalantirRuntime.connection(this).hasFreshData()
        if (holding) {
            unlockOverLockScreen()
            applyScreenPolicy(true)
        } else {
            applyScreenPolicy(false)
        }
        val sleeping = PalantirRuntime.connection(this).state.value.pcSleep
        if (!sleeping && ::lightBrightness.isInitialized) lightBrightness.start()
    }

    override fun onPause() {
        if (::lightBrightness.isInitialized) {
            if (PalantirRuntime.connection(this).state.value.pcSleep) {
                lightBrightness.pauseForSleep()
            } else {
                lightBrightness.stop()
            }
        }
        ScreenPower.onActivityVisible(false)
        super.onPause()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (ScreenPower.isHolding() || PalantirRuntime.connection(this).hasFreshData()) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            unlockOverLockScreen()
            applyScreenPolicy(true)
        } else {
            applyScreenPolicy(false)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun applyScreenPolicy(keepAwake: Boolean) {
        if (keepAwake) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            setTurnScreenOn(true)
            setShowWhenLocked(true)
            unlockOverLockScreen()
            if (::lightBrightness.isInitialized) {
                lightBrightness.start()
            }
        } else {
            window.clearFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
            )
            setTurnScreenOn(false)
            window.attributes = window.attributes.apply {
                screenBrightness = 0.02f
            }
        }
    }

    private fun unlockOverLockScreen() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
        )
        if (Build.VERSION.SDK_INT >= 26) {
            val keyguard = getSystemService(KeyguardManager::class.java)
            keyguard.requestDismissKeyguard(this, null)
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    companion object {
        const val EXTRA_WAKE = "wake"
    }
}
