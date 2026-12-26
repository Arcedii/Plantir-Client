package com.palantir.client

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class PalantirService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watchJob: Job? = null
    private var screenIsOnForSession = false
    private var everOnline = false
    private val startedAt = System.currentTimeMillis()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startAsForeground()
        PalantirRuntime.connection(this)
        watchJob = scope.launch { watchConnection() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        PalantirRuntime.connection(this)
        return START_STICKY
    }

    override fun onDestroy() {
        watchJob?.cancel()
        super.onDestroy()
    }

    private suspend fun watchConnection() {
        val connection = PalantirRuntime.connection(this)
        connection.state
            .map { it.link == LinkState.ONLINE }
            .distinctUntilChanged()
            .collectLatest { online ->
                if (online) {
                    everOnline = true
                    screenIsOnForSession = true
                    ScreenPower.wake(this)
                    watchLockScreenWhileOnline()
                } else {
                    val setupGrace = !everOnline &&
                        System.currentTimeMillis() - startedAt < SETUP_GRACE_MS
                    if (!setupGrace && !ScreenPower.isActivityVisible()) {
                        screenIsOnForSession = false
                        ScreenPower.sleep(this)
                    }
                }
            }
    }

    private suspend fun watchLockScreenWhileOnline() {
        val connection = PalantirRuntime.connection(this)
        while (connection.state.value.link == LinkState.ONLINE) {
            delay(1_500)
            if (connection.state.value.link == LinkState.ONLINE && ScreenPower.needsWake(this)) {
                ScreenPower.wake(this)
            }
        }
    }

    private fun startAsForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val launch = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.presence_online)
            .setContentTitle("Palantir")
            .setContentText("Мини-монитор следит за связью с ПК")
            .setContentIntent(launch)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Palantir",
            NotificationManager.IMPORTANCE_LOW,
        )
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "palantir_link"
        private const val NOTIFICATION_ID = 8765
        private const val SETUP_GRACE_MS = 8_000L

        fun start(context: Context) {
            val intent = Intent(context, PalantirService::class.java)
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
