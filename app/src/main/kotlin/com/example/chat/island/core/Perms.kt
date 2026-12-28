package com.example.chat.island.core

import com.example.chat.island.engine.IslandController
import android.Manifest
import android.app.Activity
import android.app.Application
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.chat.island.engine.IslandA11yService
import com.example.chat.island.engine.IslandService
import kotlinx.coroutines.flow.MutableStateFlow

object Perms {
    private enum class Destination(val action: String, val scoped: Boolean = false) {
        Overlay(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, true),
        Accessibility(Settings.ACTION_ACCESSIBILITY_SETTINGS),
        Notifications(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
        BatteryList(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        App(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, true)
    }

    private fun open(context: Context, destination: Destination): Boolean {
        val request = Intent(destination.action).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            if (destination.scoped) data = Uri.fromParts("package", context.packageName, null)
        }
        return try {
            context.startActivity(request)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun grantedSince(context: Context, minimumApi: Int, permission: String): Boolean =
        if (Build.VERSION.SDK_INT < minimumApi) true
        else ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** The window type for this came with Android 8. */
    fun overlay(c: Context): Boolean = Build.VERSION.SDK_INT >= 26 && Settings.canDrawOverlays(c)

    fun listener(c: Context): Boolean = c.packageName in NotificationManagerCompat.getEnabledListenerPackages(c)

    fun accessibility(c: Context): Boolean {
        val expected = ComponentName(c, IslandA11yService::class.java)
        return try {
            val manager = c.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            manager?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .orEmpty().any { service ->
                    val info = service.resolveInfo.serviceInfo
                    ComponentName(info.packageName, info.name) == expected
                }
        } catch (_: Exception) {
            false
        }
    }

    fun post(c: Context): Boolean = grantedSince(c, 33, Manifest.permission.POST_NOTIFICATIONS)
    fun bluetooth(c: Context): Boolean = grantedSince(c, 31, Manifest.permission.BLUETOOTH_CONNECT)

    fun battery(c: Context): Boolean = try {
        (c.getSystemService(Context.POWER_SERVICE) as? PowerManager)
            ?.isIgnoringBatteryOptimizations(c.packageName) == true
    } catch (_: Exception) {
        false
    }

    /** The only thing the island cannot do without: a place to be drawn. */
    fun coreOk(c: Context): Boolean = overlay(c) || accessibility(c)

    fun openOverlaySettings(c: Context): Boolean = open(c, Destination.Overlay)
    fun openAccessibilitySettings(c: Context): Boolean = open(c, Destination.Accessibility)
    fun openListenerSettings(c: Context): Boolean = open(c, Destination.Notifications)
    fun openAppInfo(c: Context): Boolean = open(c, Destination.App)
    fun openBatterySettings(c: Context): Boolean = open(c, Destination.BatteryList)
}

/** Turns the island on and off. Everything else reads the result from [IslandSettings.enabled]. */
object IslandControl {
    private const val MASTER = "chaty_dynamic_island"
    private const val REVOKED = "turned_off_by_permission"
    /** Chaty's own banner reads this preference and stays away while the island shows the same message. */
    private const val BANNER_PREFERENCE = "dynamic_island_notifications"

    /** True after Android took away the permission the island was using, until it is turned on again. */
    val turnedOffByPermission = MutableStateFlow(false)

    fun loadNotice(c: Context) {
        turnedOffByPermission.value = c.getSharedPreferences(MASTER, Context.MODE_PRIVATE).getBoolean(REVOKED, false)
    }

    fun isOn(c: Context): Boolean =
        IslandSettings.enabled.value && com.example.chat.DynamicIslandNotificationListener.isEnabled(c)

    private fun record(context: Context, enabled: Boolean, revoked: Boolean) {
        context.getSharedPreferences(MASTER, Context.MODE_PRIVATE).edit().run {
            putBoolean("enabled", enabled)
            putBoolean(REVOKED, revoked)
            apply()
        }
        turnedOffByPermission.value = revoked
        // Hosts must see the new master value before the settings flow emits.
        IslandSettings.enabled.value = enabled
        IslandSettings.save()
        syncBanner(enabled)
    }

    private var followingPreferences = false

    /**
     * The preference belongs to the account, the island to this phone. Loading or syncing an account
     * can bring a value from another phone, so it is put right whenever preferences change.
     * Nothing is written before the account's own preferences have loaded.
     */
    private fun syncBanner(enabled: Boolean) {
        runCatching {
            val locator = com.example.chat.ServiceLocator
            val preferences = locator.preferencesController
            if (!followingPreferences) {
                followingPreferences = true
                preferences.addListener { syncBanner(IslandSettings.enabled.value) }
            }
            // With messages switched off on the island, the banner is the only place left for them.
            val wanted = enabled && IslandSettings.isOn(Trigger.Notifications)
            if (preferences.isReadyForUser(locator.apiBackend.authSnapshot().userId) &&
                preferences.gbBool(BANNER_PREFERENCE, false) != wanted) {
                preferences.updateGbFeature(BANNER_PREFERENCE, wanted, "Dynamic Island")
            }
        }
    }

    /** The choice of what to show changed. */
    internal fun triggersChanged() = syncBanner(IslandSettings.enabled.value)

    /** Refuses, and leaves the island off, until Android lets Chaty draw it. */
    fun start(c: Context): Boolean {
        if (!Perms.coreOk(c)) {
            if (isOn(c) || com.example.chat.DynamicIslandNotificationListener.isEnabled(c)) stop(c)
            else syncBanner(false)
            return false
        }
        record(c, enabled = true, revoked = false)
        ensureHost(c)
        // The listener stops itself while the island is off (owner, 2026-12-28); ask Android to start it again.
        if (Build.VERSION.SDK_INT >= 24 && Perms.listener(c)) runCatching {
            android.service.notification.NotificationListenerService.requestRebind(
                ComponentName(c, com.example.chat.DynamicIslandNotificationListener::class.java))
        }
        return true
    }

    /** Accessibility already hosts the overlay. Keep a foreground service only for the fallback host. */
    fun ensureHost(c: Context) {
        if (!isOn(c)) return
        if (IslandA11yService.connected.value) {
            c.stopService(Intent(c, IslandService::class.java))
            return
        }
        if (!Perms.overlay(c) || IslandService.running.value) return
        try {
            ContextCompat.startForegroundService(c, Intent(c, IslandService::class.java))
        } catch (_: Exception) {
            // Android refused a start from the background. The next time Chaty opens, it is tried again.
        }
    }

    /** Called when a permission may have changed. An island that can no longer be drawn is turned off. */
    fun reconcile(c: Context) {
        when {
            !isOn(c) -> syncBanner(false)
            Perms.coreOk(c) -> { syncBanner(true); ensureHost(c) }
            else -> shutDown(c, revoked = true)
        }
    }

    fun stop(c: Context) = shutDown(c, revoked = false)

    private fun shutDown(c: Context, revoked: Boolean) {
        record(c, enabled = false, revoked = revoked)
        IslandController.reset()
        c.stopService(Intent(c, IslandService::class.java))
    }
}

/** Android sends no message when a permission is taken away, so it is checked when Chaty comes forward. */
internal object IslandAccessWatch : Application.ActivityLifecycleCallbacks {
    override fun onActivityResumed(activity: Activity) = IslandControl.reconcile(activity.applicationContext)
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    private var started = 0
    /** True while any Chaty screen is visible. */
    val foreground: Boolean get() = started > 0
    override fun onActivityStarted(activity: Activity) { started++ }
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) { started = (started - 1).coerceAtLeast(0) }
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
