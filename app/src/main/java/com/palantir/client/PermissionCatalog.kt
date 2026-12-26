package com.palantir.client

import android.Manifest
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

data class PermissionItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val granted: Boolean,
    val open: () -> Unit,
)

object PermissionCatalog {
    fun items(context: Context, requestRuntime: (Array<String>) -> Unit): List<PermissionItem> {
        val pkg = context.packageName
        return listOf(
            PermissionItem(
                id = "notifications",
                title = "Уведомления",
                subtitle = "Нужны, чтобы Palantir жил в фоне",
                granted = notificationsGranted(context),
                open = {
                    if (Build.VERSION.SDK_INT >= 33 && !notificationsGranted(context)) {
                        requestRuntime(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                    } else {
                        openAppNotificationSettings(context)
                    }
                },
            ),
            PermissionItem(
                id = "location",
                title = "Геолокация и Wi-Fi рядом",
                subtitle = "Помогает искать ПК в локальной сети",
                granted = locationGranted(context),
                open = {
                    requestRuntime(
                        buildList {
                            add(Manifest.permission.ACCESS_FINE_LOCATION)
                            add(Manifest.permission.ACCESS_COARSE_LOCATION)
                            if (Build.VERSION.SDK_INT >= 33) {
                                add(Manifest.permission.NEARBY_WIFI_DEVICES)
                            }
                        }.toTypedArray(),
                    )
                },
            ),
            PermissionItem(
                id = "overlay",
                title = "Поверх других окон",
                subtitle = "Чтобы монитор мог открыться поверх блокировки",
                granted = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(context),
                open = {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$pkg"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
            ),
            PermissionItem(
                id = "battery",
                title = "Без оптимизации батареи",
                subtitle = "MIUI не должен убивать связь с ПК",
                granted = batteryUnrestricted(context),
                open = {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:$pkg")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (!safeStart(context, intent)) {
                        openAppDetails(context)
                    }
                },
            ),
            PermissionItem(
                id = "fullscreen",
                title = "Полноэкранные уведомления",
                subtitle = "Будит экран, когда ПК снова в сети",
                granted = fullScreenGranted(context),
                open = {
                    if (Build.VERSION.SDK_INT >= 34) {
                        val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                            data = Uri.parse("package:$pkg")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        if (!safeStart(context, intent)) openAppDetails(context)
                    } else {
                        openAppDetails(context)
                    }
                },
            ),
            PermissionItem(
                id = "admin",
                title = "Администратор устройства",
                subtitle = "Надёжно гасит экран при обрыве связи",
                granted = adminGranted(context),
                open = {
                    val admin = ComponentName(context, PalantirAdminReceiver::class.java)
                    context.startActivity(
                        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                            putExtra(
                                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                "Palantir выключает экран мини-монитора, когда пропадает связь с ПК.",
                            )
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        },
                    )
                },
            ),
            PermissionItem(
                id = "autostart",
                title = "Автозапуск MIUI",
                subtitle = "Чтобы после перезагрузки телефон сам ждал ПК",
                granted = false,
                open = { openMiuiAutostart(context) },
            ),
            PermissionItem(
                id = "lockscreen",
                title = "Показ на экране блокировки",
                subtitle = "MIUI: открывать Palantir поверх заставки",
                granted = false,
                open = { openMiuiPermissions(context) },
            ),
            PermissionItem(
                id = "background_popup",
                title = "Запуск из фона / всплывающие окна",
                subtitle = "MIUI: разрешить открытие приложения, пока телефон спит",
                granted = false,
                open = { openMiuiPermissions(context) },
            ),
            PermissionItem(
                id = "app",
                title = "Все настройки приложения",
                subtitle = "Системная страница Palantir",
                granted = true,
                open = { openAppDetails(context) },
            ),
        )
    }

    private fun notificationsGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun locationGranted(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val nearby = if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return fine && nearby
    }

    private fun batteryUnrestricted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 23) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    private fun fullScreenGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= 34) {
            context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        } else {
            true
        }
    }

    private fun adminGranted(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(ComponentName(context, PalantirAdminReceiver::class.java))
    }

    private fun openAppNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!safeStart(context, intent)) openAppDetails(context)
    }

    private fun openMiuiPermissions(context: Context) {
        val editor = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
            setClassName(
                "com.miui.securitycenter",
                "com.miui.permcenter.permissions.PermissionsEditorActivity",
            )
            putExtra("extra_pkgname", context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!safeStart(context, editor)) openAppDetails(context)
    }

    private fun openMiuiAutostart(context: Context) {
        val miui = Intent().apply {
            setClassName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity",
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!safeStart(context, miui)) openAppDetails(context)
    }

    private fun openAppDetails(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
    }

    private fun safeStart(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
