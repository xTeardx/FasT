package com.fasttouch.app.data

import android.content.Context
import android.graphics.drawable.Drawable
import com.fasttouch.app.R
import com.fasttouch.app.engine.Point

enum class SelectionMode {
    TAP,
    ONE_STROKE
}

/** What happens after a gesture is recognized. */
enum class BindingMode {
    /** Launch the single bound app immediately. */
    APP,
    /** Show a folder (pill cloud) with several apps to pick from. */
    FOLDER
}

enum class SystemAction(val id: String) {
    FLASHLIGHT("flashlight"),
    WIFI_PANEL("wifi_panel"),
    BLUETOOTH("bluetooth"),
    VPN_SETTINGS("vpn_settings"),
    SCREENSHOT("screenshot"),
    LOCK_SCREEN("lock_screen"),
    QUICK_SETTINGS("quick_settings"),
    MEDIA_PLAY_PAUSE("media_play_pause");

    companion object {
        fun fromId(id: String?): SystemAction? = entries.firstOrNull { it.id == id }
    }
}

data class ShortcutProvider(
    val packageName: String,
    val activityName: String,
    val label: String,
    val appLabel: String,
    val icon: Drawable
)

data class TriggerZone(
    val x: Int = 56,
    val y: Int = 48,
    val width: Int = 42,
    val height: Int = 34
) {
    /** Keeps top 8% (shade), bottom 10% (nav/unlock) and >=68% of screen area free. */
    fun clamped(): TriggerZone {
        val w = width.coerceIn(18, 88)
        val maxHForArea = (3200 / w).coerceIn(15, 45)
        val h = height.coerceIn(15, minOf(45, maxHForArea))
        val cx = x.coerceIn(0, 100 - w)
        val cy = y.coerceIn(8, 90 - h)
        return TriggerZone(cx, cy, w, h)
    }
}

object DelayPresets {
    const val INSTANT = 0
    const val FAST = 250
    const val DEFAULT = 520
    const val RELAXED = 900
    const val MAX = 1500
}

data class FastTouchSettings(
    val enabled: Boolean = false,
    val selectionMode: SelectionMode = SelectionMode.TAP,
    val dwellMs: Int = 320,
    /** Pause after the finger is lifted before the gesture is recognized (0 = instant). */
    val recognitionDelayMs: Int = DelayPresets.DEFAULT,
    /** Minimum recognizer score, 0.40 (lenient) .. 0.80 (strict). */
    val sensitivity: Float = 0.58f,
    val haptics: Boolean = true,
    val showZoneHint: Boolean = false,
    val passThroughTaps: Boolean = true,
    val onlyOnHomeScreen: Boolean = true,
    val triggerZone: TriggerZone = TriggerZone()
)

data class GestureBinding(
    val id: String,
    val name: String,
    val label: String,
    val accentColor: Long,
    val samples: List<List<List<Point>>>,
    val packages: List<String>,
    val mode: BindingMode = BindingMode.FOLDER,
    val systemAction: SystemAction? = null,
    val shortcutUri: String? = null,
    val shortcutLabel: String? = null,
    val shortcutPackage: String? = null
)

data class InstalledApp(
    val packageName: String,
    val label: String,
    val icon: Drawable
)

val GestureAccentPalette = listOf(
    0xFF38BDF8,
    0xFFA855F7,
    0xFF34D399,
    0xFFF472B6,
    0xFFFBBF24,
    0xFFF87171,
    0xFF818CF8,
    0xFF2DD4BF
)

fun describeTriggerZone(context: Context, zone: TriggerZone): String {
    if (zone.x == 56 && zone.y == 48 && zone.width == 42 && zone.height == 34) {
        return context.getString(R.string.zone_right)
    }
    if (zone.x == 2 && zone.y == 48 && zone.width == 42 && zone.height == 34) {
        return context.getString(R.string.zone_left)
    }
    if (zone.x == 6 && zone.y == 56 && zone.width == 88 && zone.height == 30) {
        return context.getString(R.string.zone_bottom)
    }
    return context.getString(R.string.zone_custom)
}

fun describeDelay(context: Context, ms: Int): String = when {
    ms <= 0 -> context.getString(R.string.delay_instant)
    ms <= 300 -> context.getString(R.string.delay_fast_fmt, ms)
    ms <= 650 -> context.getString(R.string.delay_default_fmt, ms)
    else -> context.getString(R.string.delay_relaxed_fmt, ms)
}

fun pluralGestures(context: Context, n: Int): String =
    context.resources.getQuantityString(R.plurals.gesture_count, n, n)
