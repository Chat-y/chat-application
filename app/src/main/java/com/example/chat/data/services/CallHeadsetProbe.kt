package com.example.chat.data.services

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

/**
 * Owner, 2026-12-25: with Bluetooth earphones connected, a call (video above all) started on the loudspeaker, so the
 * sound came out of the phone. A call now starts on the connected Bluetooth or wired headset when there is one, the
 * way phone dialers do; the speaker or earpiece default applies only when nothing is connected.
 */
object CallHeadsetProbe {
    fun connected(context: Context): AudioRouteType? = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val devices = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.availableCommunicationDevices.toList()
            else am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        val types = devices.filter { it.isSink }.map { it.type }.toSet()
        val bluetooth = types.any {
            it == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (it == AudioDeviceInfo.TYPE_BLE_HEADSET || it == AudioDeviceInfo.TYPE_BLE_SPEAKER))
        }
        val wired = types.any {
            it == AudioDeviceInfo.TYPE_WIRED_HEADSET || it == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it == AudioDeviceInfo.TYPE_USB_HEADSET
        }
        when { bluetooth -> AudioRouteType.bluetooth; wired -> AudioRouteType.wiredHeadset; else -> null }
    }.getOrNull()
}
