package com.example.chat

import android.content.Context
import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.chat.ui.island.ChatyIslandNativeBridge
import com.example.chat.ui.island.DynamicIslandPayload
import com.example.chat.ui.island.IslandPayloadType
import com.example.chat.island.core.IslandControl
import com.example.chat.island.core.IslandSettings
import com.example.chat.island.engine.IslandController
import com.example.chat.island.engine.IslandPhase
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Island native bridge contracts on a real Android runtime (Context, SharedPreferences).
 */
@RunWith(AndroidJUnit4::class)
class IslandBridgeInstrumentedTest {
    private val target: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun nothingShowsWhileTheIslandIsOff() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            IslandSettings.init(target)
            if (IslandControl.isOn(target)) return@runOnMainSync
            val bridge = ChatyIslandNativeBridge(target)
            bridge.show(DynamicIslandPayload("m1", IslandPayloadType.chatMessage, "Fixture", "Local only", Instant.now()))
            bridge.withdraw("m1")
            bridge.clearAll()
        }
        instrumentation.waitForIdleSync()
        if (!IslandControl.isOn(target)) assertEquals(IslandPhase.Hidden, IslandController.state.value.phase)
    }

    @Test
    fun listenerIsDiscoverableAndSystemBoundOnly() {
        val component = ComponentName(target, DynamicIslandNotificationListener::class.java)
        @Suppress("DEPRECATION")
        val info = target.packageManager.getServiceInfo(component, PackageManager.GET_META_DATA)
        assertEquals("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE", info.permission)
        assertTrue(info.exported)
        val services = target.packageManager.queryIntentServices(
            Intent("android.service.notification.NotificationListenerService").setPackage(target.packageName), 0,
        )
        assertTrue(services.any { it.serviceInfo.name == component.className })
        @Suppress("DEPRECATION")
        val requested = target.packageManager.getPackageInfo(target.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions
        assertTrue(requested?.contains("android.permission.SYSTEM_ALERT_WINDOW") == true)
    }
}
