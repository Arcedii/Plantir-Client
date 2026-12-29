package com.palantir.client

import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ScreenPower {
    private val _holding = MutableStateFlow(false)
    val holding: StateFlow<Boolean> = _holding.asStateFlow()

    @Volatile
    private var activityVisible = false

    private var wakeLock: PowerManager.WakeLock? = null

    fun onActivityVisible(visible: Boolean) {
        activityVisible = visible
    }

    fun isActivityVisible(): Boolean = activityVisible

    fun isHolding(): Boolean = _holding.value

    fun needsWake(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val kg = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!pm.isInteractive) return true
        return kg.isKeyguardLocked && !activityVisible
    }

    fun hold(context: Context) {
        val app = context.applicationContext
        val alreadyHolding = _holding.value
        _holding.value = true
        acquireHoldLock(app)
        if (!alreadyHolding || needsWake(app)) {
            wakeScreen(app)
        }
    }

    fun release(context: Context) {
        _holding.value = false
        releaseWakeLock()
        cancelWakeNotification(context.applicationContext)
    }

    fun launchIntent(context: Context): Intent {
        return Intent(context, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
            putExtra(MainActivity.EXTRA_WAKE, true)
        }
    }

    private fun wakeScreen(app: Context) {
        val launch = launchIntent(app)
        fireFullScreenWake(app, launch)
        try {
            app.startActivity(launch)
        } catch (_: Exception) {
        }
    }

    private fun acquireHoldLock(app: Context) {
        val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (wakeLock?.isHeld == true) return
        @Suppress("DEPRECATION")
        wakeLock = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                PowerManager.ACQUIRE_CAUSES_WAKEUP or
                PowerManager.ON_AFTER_RELEASE,
            "palantir:hold",
        ).also {
            it.setReferenceCounted(false)
            it.acquire()
        }
    }

    private fun fireFullScreenWake(context: Context, launch: Intent) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                WAKE_CHANNEL,
                "Palantir wake",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Будит телефон и открывает монитор поверх блокировки"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
            manager.createNotificationChannel(channel)
        }

        val pending = PendingIntent.getActivity(
            context,
            42,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, WAKE_CHANNEL)
            .setSmallIcon(android.R.drawable.presence_online)
            .setContentTitle("Palantir")
            .setContentText("ПК в сети — открываю монитор")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(pending, true)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOngoing(false)
            .build()
        manager.notify(WAKE_NOTIFICATION_ID, notification)
    }

    private fun cancelWakeNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(WAKE_NOTIFICATION_ID)
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    private const val WAKE_CHANNEL = "palantir_wake"
    private const val WAKE_NOTIFICATION_ID = 8766
}
