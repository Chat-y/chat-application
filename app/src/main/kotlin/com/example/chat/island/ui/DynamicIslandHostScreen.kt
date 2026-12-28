package com.example.chat.island.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.chat.island.core.IslandControl
import com.example.chat.island.core.IslandSettings
import com.example.chat.island.core.Perms
import com.example.chat.island.engine.IslandController
import com.example.chat.island.ui.theme.IslandLocale
import com.example.chat.ui.kit.ChatyPredictiveBackHandler
import com.example.chat.ui.kit.ChatyPredictiveBackSurface
import com.example.chat.ui.settings.developer.DeveloperMode
import com.example.chat.ui.theme.LocalAppColors

private enum class IslandPage { Setup, Settings, Apps, Advanced }

/** What Android allows right now. Read again every time the person comes back from its settings. */
internal data class IslandAccess(
    val overlay: Boolean, val accessibility: Boolean, val notifications: Boolean,
    val bluetooth: Boolean, val battery: Boolean,
) {
    val canDraw: Boolean get() = overlay || accessibility
}

/** Dynamic Island in Settings: setup the first time, the options after that. */
@Composable
fun DynamicIslandHostScreen(onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    remember(context) {
        IslandSettings.init(context)
        IslandControl.loadNotice(context)
        IslandController.attach(context)
        DeveloperMode.load(context)
        true
    }
    var visit by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) visit++ }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val access = remember(visit) {
        IslandAccess(Perms.overlay(context), Perms.accessibility(context), Perms.listener(context),
            Perms.bluetooth(context), Perms.battery(context))
    }
    // Asked from here and not from a page: a page may run in another language, whose context cannot start a request.
    val askBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { visit++ }
    val requestBluetooth: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 31) askBluetooth.launch(Manifest.permission.BLUETOOTH_CONNECT)
    }

    val enabled by IslandSettings.enabled.collectAsState()
    val first = if (IslandSettings.onboarded.value || enabled) IslandPage.Settings else IslandPage.Setup
    var pageName by rememberSaveable { mutableStateOf(first.name) }
    val saved = IslandPage.valueOf(pageName)
    // Leaving developer mode also closes the page that belongs to it.
    val page = if (saved == IslandPage.Advanced && !DeveloperMode.enabled) IslandPage.Settings else saved

    val back: () -> Unit = {
        if (page == IslandPage.Settings || (page == IslandPage.Setup && !IslandSettings.onboarded.value)) onBack()
        else pageName = IslandPage.Settings.name
    }
    Box(Modifier.fillMaxSize().background(LocalAppColors.current.background)) {
        ChatyPredictiveBackSurface(resetKey = page) {
            ChatyPredictiveBackHandler(onBack = back)
            IslandLocale {
                when (page) {
                    IslandPage.Setup -> IslandSetupPage(access, requestBluetooth, back) {
                        IslandSettings.onboarded.value = true
                        IslandControl.start(context)
                        pageName = IslandPage.Settings.name
                    }
                    IslandPage.Settings -> IslandSettingsPage(
                        access, requestBluetooth, back,
                        onSetup = { pageName = IslandPage.Setup.name },
                        onApps = { pageName = IslandPage.Apps.name },
                        onAdvanced = { pageName = IslandPage.Advanced.name },
                    )
                    IslandPage.Apps -> IslandAppsPage(back)
                    IslandPage.Advanced -> IslandAdvancedPage(back)
                }
            }
        }
    }
}
