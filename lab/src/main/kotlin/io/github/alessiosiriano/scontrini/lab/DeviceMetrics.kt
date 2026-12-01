package io.github.alessiosiriano.scontrini.lab

import android.content.Context
import android.os.BatteryManager
import android.os.Debug

private const val KB_PER_MB = 1024L
private const val FULL_BATTERY = 100

/** Memory the app uses now (proportional set size), in MB: the model's memory included. */
fun memoryUsedMb(): Int = (Debug.getPss() / KB_PER_MB).toInt()

/** Battery level in percent, or null when the phone does not say. */
fun batteryLevel(context: Context): Int? =
    context
        .getSystemService(BatteryManager::class.java)
        ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        ?.takeIf { it in 0..FULL_BATTERY }
