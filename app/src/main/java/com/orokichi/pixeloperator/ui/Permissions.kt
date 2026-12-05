package com.orokichi.pixeloperator.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.orokichi.pixeloperator.agent.OperatorAccessibilityService

object Permissions {
    fun notificationsGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Live Updates exist from Android 16 (API 36). Older versions show a normal ongoing notification. */
    val liveUpdatesSupported: Boolean get() = Build.VERSION.SDK_INT >= 36

    /** Whether the user allows this app's Live Updates (promoted notifications). True where not applicable. */
    fun promotedGranted(context: Context): Boolean =
        !liveUpdatesSupported || runCatching { NotificationManagerCompat.from(context).canPostPromotedNotifications() }.getOrDefault(false)

    fun accessibilityGranted(context: Context): Boolean = OperatorAccessibilityService.isEnabled(context)

    fun allGranted(context: Context) =
        notificationsGranted(context) && accessibilityGranted(context)

    /** Opens the per-app "Live Updates" (promoted notifications) toggle, else the app's notification settings. */
    fun openPromotionSettings(context: Context) {
        val i = Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS")
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(i) }.onFailure { openNotificationSettings(context) }
    }

    /** Opens this service's page in accessibility settings when possible, else the main list. */
    fun openAccessibilitySettings(context: Context) {
        val component = ComponentName(context, OperatorAccessibilityService::class.java).flattenToString()
        val details = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            .putExtra(Intent.EXTRA_COMPONENT_NAME, component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(details) }.onFailure {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** App info page, where "制限付き設定を許可" lives for sideloaded apps. */
    fun openAppDetails(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun openNotificationSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

object Device {
    val isPixel: Boolean
        get() = Build.MANUFACTURER.equals("Google", ignoreCase = true) && Build.MODEL.contains("Pixel", ignoreCase = true)

    val modelName: String get() = Build.MODEL ?: "不明"
    val manufacturer: String get() = Build.MANUFACTURER ?: "不明"
}
