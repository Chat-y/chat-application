package com.example.chat.ui.kit

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.chat.ui.theme.LocalAppColors

/**
 * Owner, 2026-12-25: with Chaty open or in recents, messages and calls arrived; after swiping it away from recents on a
 * vivo phone, nothing arrived. Root cause on the phone side: vivo, iQOO, OPPO, realme, Xiaomi, Huawei and similar phones
 * treat an app swiped out of recents as stopped unless it may start on its own ("Auto-start" / "Background startup")
 * and its battery use is unrestricted, and the system then throws away its push messages. Stock Android does not do
 * this. WhatsApp and Telegram ask for the same two permissions. This helper finds the phone's own pages for them.
 */
object BackgroundDelivery {
    fun batteryUnrestricted(context: Context): Boolean = runCatching {
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(true)

    /** True on phone makers known to stop push for apps swiped from recents. */
    fun strictMaker(): Boolean = Build.MANUFACTURER.lowercase() in setOf(
        "vivo", "iqoo", "oppo", "realme", "oneplus", "xiaomi", "redmi", "poco", "huawei", "honor", "meizu", "asus", "letv", "tecno", "infinix", "itel",
    )

    private fun autostartIntents(): List<Intent> = listOf(
        // vivo / iQOO
        ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
        ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
        ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
        ComponentName("com.vivo.abe", "com.vivo.applicationbehaviorengine.ui.ExcessivePowerManagerActivity"),
        // Xiaomi
        ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        // OPPO / realme / OnePlus
        ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
        ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
        ComponentName("com.oplus.safecenter", "com.oplus.safecenter.startupapp.StartupAppListActivity"),
        ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
        // Huawei / Honor
        ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
        ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
        // ASUS
        ComponentName("com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity"),
        // Transsion (Tecno, Infinix, itel)
        ComponentName("com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity"),
    ).map { Intent().setComponent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

    /** Opens the phone's auto-start page, or the app's own settings when the phone has none we know. */
    fun openAutostart(context: Context): Boolean {
        val pm = context.packageManager
        autostartIntents().forEach { intent ->
            if (intent.resolveActivity(pm) != null && runCatching { context.startActivity(intent) }.isSuccess) return true
        }
        return runCatching {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
    }

    /** Asks Android to let Chaty run unrestricted (the standard prompt), falling back to the list page. */
    @android.annotation.SuppressLint("BatteryLife")
    fun requestBatteryUnrestricted(context: Context) {
        val ok = runCatching {
            context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!ok) runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private const val PREFS = "chaty_background_delivery"
    // Owner, 2026-12-28: messages still did not arrive on a phone where this was set aside once. "Not now" now hides it
    // for three days instead of for good, while the phone still blocks Chaty in the background.
    // Previous: getBoolean("dismissed", false) / putBoolean("dismissed", true)
    fun dismissed(context: Context): Boolean {
        val at = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("dismissed_at", 0L)
        return at > 0L && System.currentTimeMillis() - at < 3L * 24 * 60 * 60 * 1000
    }
    fun setDismissed(context: Context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("dismissed_at", System.currentTimeMillis()).apply() }
    fun autostartOpened(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("autostart", false)
    fun setAutostartOpened(context: Context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("autostart", true).apply() }
}

/**
 * Shown once after sign-in when calls and messages may not arrive with Chaty closed: two steps, each opening the
 * phone's own page, with a tick once done. "Not now" hides it; Settings > Permissions keeps both rows.
 */
@Composable
fun BackgroundDeliveryPrompt() {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.addObserver(LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ })
    }
    @Suppress("UNUSED_EXPRESSION") tick
    val battery = BackgroundDelivery.batteryUnrestricted(context)
    val autostartNeeded = BackgroundDelivery.strictMaker()
    val autostartDone = BackgroundDelivery.autostartOpened(context)
    var hidden by remember { mutableStateOf(BackgroundDelivery.dismissed(context)) }
    if (hidden || (battery && (!autostartNeeded || autostartDone))) return
    val colors = LocalAppColors.current
    AlertDialog(
        onDismissRequest = {},
        shape = ChatyModalShape,
        title = { Text("Get calls and messages when Chaty is closed") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Your phone stops apps that are swiped away unless you allow them. Allow these so calls ring and messages arrive like they do in other chat apps.",
                    color = colors.foregroundSecondary, fontSize = 14.sp, lineHeight = 19.sp)
                @Composable fun step(n: Int, title: String, body: String, done: Boolean, onTap: () -> Unit) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.foreground.copy(alpha = 0.05f)).clickable(enabled = !done, onClick = onTap).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(if (done) colors.success else colors.primary), contentAlignment = Alignment.Center) {
                            Text(if (done) "✓" else "$n", color = androidx.compose.ui.graphics.Color.White, fontSize = 14.sp, fontWeight = FontWeight.W700)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title, color = colors.foreground, fontSize = 15.sp, fontWeight = FontWeight.W600)
                            Text(body, color = colors.foregroundSecondary, fontSize = 12.5.sp, lineHeight = 17.sp)
                        }
                    }
                }
                step(1, "Battery: Unrestricted", if (battery) "Done" else "Lets Chaty receive calls in the background", battery) {
                    BackgroundDelivery.requestBatteryUnrestricted(context)
                }
                if (autostartNeeded) step(2, "Auto-start", if (autostartDone) "Opened. Make sure Chaty is turned on there." else "Turn Chaty on in your phone's auto-start or background startup list", autostartDone) {
                    BackgroundDelivery.setAutostartOpened(context); BackgroundDelivery.openAutostart(context); tick++
                }
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = { ChatyTextButton(label = "Done", onClick = { BackgroundDelivery.setDismissed(context); hidden = true }) },
        dismissButton = { ChatyTextButton(label = "Not now", onClick = { BackgroundDelivery.setDismissed(context); hidden = true }) },
    )
}
