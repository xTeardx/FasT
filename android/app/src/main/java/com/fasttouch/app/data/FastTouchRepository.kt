package com.fasttouch.app.data

import android.content.Context
import android.content.Intent
import com.fasttouch.app.R
import com.fasttouch.app.engine.Point
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.sin

object FastTouchRepository {
    private const val PREFS_NAME = "fast_touch_prefs_v1"
    private const val KEY_SETTINGS = "settings"
    private const val KEY_GESTURES = "gestures"

    private val listeners = mutableSetOf<() -> Unit>()

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyListeners() {
        listeners.toList().forEach { it() }
    }

    @Volatile
    private var appsCache: List<InstalledApp>? = null

    @Volatile
    private var settingsCache: FastTouchSettings? = null

    @Volatile
    private var gesturesCache: List<GestureBinding>? = null

    fun peekCachedApps(): List<InstalledApp>? = appsCache

    /** Cached list of launchable apps. Pass [forceRefresh] after installs/uninstalls. */
    fun loadInstalledApps(context: Context, forceRefresh: Boolean = false): List<InstalledApp> {
        val cached = appsCache
        if (cached != null && !forceRefresh) return cached
        val fresh = queryInstalledApps(context)
        appsCache = fresh
        return fresh
    }

    private fun queryInstalledApps(context: Context): List<InstalledApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = pm.queryIntentActivities(intent, 0)
        return resolved
            .asSequence()
            .distinctBy { it.activityInfo.packageName }
            .map { info ->
                InstalledApp(
                    packageName = info.activityInfo.packageName,
                    label = info.loadLabel(pm).toString(),
                    icon = info.loadIcon(pm)
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    fun loadShortcutProviders(context: Context): List<ShortcutProvider> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_CREATE_SHORTCUT)
        val resolved = pm.queryIntentActivities(intent, 0)
        return resolved
            .asSequence()
            .filter { it.activityInfo.exported }
            .map { info ->
                val appLabel = info.activityInfo.applicationInfo.loadLabel(pm).toString()
                val label = info.loadLabel(pm).toString()
                ShortcutProvider(
                    packageName = info.activityInfo.packageName,
                    activityName = info.activityInfo.name,
                    label = label,
                    appLabel = appLabel,
                    icon = info.loadIcon(pm)
                )
            }
            .sortedWith(compareBy({ it.appLabel.lowercase() }, { it.label.lowercase() }))
            .toList()
    }

    fun loadSettings(context: Context): FastTouchSettings {
        settingsCache?.let { return it }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return FastTouchSettings().also { settingsCache = it }
        return try {
            val obj = JSONObject(raw)
            val zObj = obj.optJSONObject("triggerZone")
            val zone = if (zObj != null) {
                TriggerZone(
                    x = zObj.optInt("x", 56),
                    y = zObj.optInt("y", 48),
                    width = zObj.optInt("width", 42),
                    height = zObj.optInt("height", 34)
                ).clamped()
            } else {
                TriggerZone()
            }
            FastTouchSettings(
                enabled = obj.optBoolean("enabled", false),
                selectionMode = if (obj.optString("selectionMode") == "ONE_STROKE") {
                    SelectionMode.ONE_STROKE
                } else {
                    SelectionMode.TAP
                },
                dwellMs = obj.optInt("dwellMs", 320),
                recognitionDelayMs = obj.optInt("recognitionDelayMs", DelayPresets.DEFAULT)
                    .coerceIn(0, DelayPresets.MAX),
                sensitivity = obj.optDouble("sensitivity", 0.58).toFloat().coerceIn(0.4f, 0.8f),
                haptics = obj.optBoolean("haptics", true),
                showZoneHint = obj.optBoolean("showZoneHint", false),
                passThroughTaps = obj.optBoolean("passThroughTaps", true),
                onlyOnHomeScreen = obj.optBoolean("onlyOnHomeScreen", true),
                triggerZone = zone
            )
        } catch (_: Exception) {
            FastTouchSettings()
        }.also { settingsCache = it }
    }

    fun saveSettings(context: Context, settings: FastTouchSettings) {
        val safeZone = settings.triggerZone.clamped()
        val normalized = settings.copy(triggerZone = safeZone)
        settingsCache = normalized
        val obj = JSONObject().apply {
            put("enabled", normalized.enabled)
            put("selectionMode", normalized.selectionMode.name)
            put("dwellMs", normalized.dwellMs)
            put("recognitionDelayMs", normalized.recognitionDelayMs)
            put("sensitivity", normalized.sensitivity.toDouble())
            put("haptics", normalized.haptics)
            put("showZoneHint", normalized.showZoneHint)
            put("passThroughTaps", normalized.passThroughTaps)
            put("onlyOnHomeScreen", normalized.onlyOnHomeScreen)
            put(
                "triggerZone",
                JSONObject().apply {
                    put("x", safeZone.x)
                    put("y", safeZone.y)
                    put("width", safeZone.width)
                    put("height", safeZone.height)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SETTINGS, obj.toString())
            .apply()
        notifyListeners()
    }

    fun loadGestures(context: Context, installedApps: List<InstalledApp>): List<GestureBinding> {
        gesturesCache?.let { return it }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_GESTURES, null)
        if (!raw.isNullOrEmpty()) {
            try {
                val arr = JSONArray(raw)
                val list = mutableListOf<GestureBinding>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val samplesArr = obj.getJSONArray("samples")
                    val samples = mutableListOf<List<List<Point>>>()
                    for (sIdx in 0 until samplesArr.length()) {
                        val strokesArr = samplesArr.getJSONArray(sIdx)
                        val strokes = mutableListOf<List<Point>>()
                        for (stIdx in 0 until strokesArr.length()) {
                            val ptsArr = strokesArr.getJSONArray(stIdx)
                            val pts = mutableListOf<Point>()
                            for (pIdx in 0 until ptsArr.length()) {
                                val pObj = ptsArr.getJSONObject(pIdx)
                                pts.add(
                                    Point(
                                        x = pObj.getDouble("x").toFloat(),
                                        y = pObj.getDouble("y").toFloat(),
                                        strokeId = pObj.optInt("strokeId", stIdx)
                                    )
                                )
                            }
                            strokes.add(pts)
                        }
                        samples.add(strokes)
                    }
                    val pkgsArr = obj.getJSONArray("packages")
                    val pkgs = List(pkgsArr.length()) { idx -> pkgsArr.getString(idx) }
                    list.add(
                        GestureBinding(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            label = obj.optString("label", "★"),
                            accentColor = obj.optLong("accentColor", 0xFF38BDF8),
                            samples = samples,
                            packages = pkgs,
                            mode = if (obj.optString("mode") == "APP") BindingMode.APP else BindingMode.FOLDER,
                            systemAction = SystemAction.fromId(obj.optString("systemAction", "")),
                            shortcutUri = obj.optString("shortcutUri", "").ifEmpty { null },
                            shortcutLabel = obj.optString("shortcutLabel", "").ifEmpty { null },
                            shortcutPackage = obj.optString("shortcutPackage", "").ifEmpty { null }
                        )
                    )
                }
                if (list.isNotEmpty()) {
                    gesturesCache = list
                    return list
                }
            } catch (_: Exception) {
                // fallback to defaults
            }
        }
        val defaults = createDefaultGestures(context, installedApps)
        saveGestures(context, defaults)
        return defaults
    }

    fun saveGestures(context: Context, gestures: List<GestureBinding>) {
        gesturesCache = gestures
        val arr = JSONArray()
        for (g in gestures) {
            val samplesArr = JSONArray()
            for (sample in g.samples) {
                val strokesArr = JSONArray()
                for (stroke in sample) {
                    val ptsArr = JSONArray()
                    for (pt in stroke) {
                        ptsArr.put(
                            JSONObject().apply {
                                put("x", pt.x.toDouble())
                                put("y", pt.y.toDouble())
                                put("strokeId", pt.strokeId)
                            }
                        )
                    }
                    strokesArr.put(ptsArr)
                }
                samplesArr.put(strokesArr)
            }
            val pkgsArr = JSONArray()
            g.packages.forEach { pkgsArr.put(it) }

            arr.put(
                JSONObject().apply {
                    put("id", g.id)
                    put("name", g.name)
                    put("label", g.label)
                    put("accentColor", g.accentColor)
                    put("samples", samplesArr)
                    put("packages", pkgsArr)
                    put("mode", g.mode.name)
                    g.systemAction?.let { put("systemAction", it.id) }
                    g.shortcutUri?.let { put("shortcutUri", it) }
                    g.shortcutLabel?.let { put("shortcutLabel", it) }
                    g.shortcutPackage?.let { put("shortcutPackage", it) }
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GESTURES, arr.toString())
            .apply()
        notifyListeners()
    }

    private fun pickPackages(
        installedApps: List<InstalledApp>,
        preferredKeywords: List<String>,
        offset: Int
    ): List<String> {
        val available = installedApps.map { it.packageName }
        if (available.isEmpty()) return emptyList()

        val matched = mutableListOf<String>()
        for (kw in preferredKeywords) {
            val found = installedApps.firstOrNull {
                it.packageName.contains(kw, ignoreCase = true) ||
                    it.label.contains(kw, ignoreCase = true)
            }
            if (found != null && found.packageName !in matched) {
                matched.add(found.packageName)
            }
            if (matched.size >= 4) break
        }
        var idx = offset
        while (matched.size < minOf(4, available.size)) {
            val candidate = available[idx % available.size]
            if (candidate !in matched) matched.add(candidate)
            idx++
            if (idx > offset + available.size * 2) break
        }
        return matched
    }

    fun createDefaultGestures(context: Context, installedApps: List<InstalledApp>): List<GestureBinding> {
        return listOf(
            GestureBinding(
                id = "gesture-t",
                name = context.getString(R.string.default_gesture_messages),
                label = "T",
                accentColor = 0xFF38BDF8,
                samples = listOf(
                    listOf(line(10f, 10f, 90f, 10f, 0), line(50f, 10f, 50f, 95f, 1)),
                    listOf(
                        line(10f, 10f, 90f, 10f, 0, 10) +
                            line(90f, 10f, 50f, 10f, 0, 6) +
                            line(50f, 10f, 50f, 95f, 0, 12)
                    )
                ),
                packages = pickPackages(
                    installedApps,
                    listOf("telegram", "whatsapp", "discord", "dialer", "messaging", "messages"),
                    0
                )
            ),
            GestureBinding(
                id = "gesture-down-left",
                name = context.getString(R.string.default_gesture_media),
                label = "↓←",
                accentColor = 0xFFA855F7,
                samples = listOf(
                    listOf(line(82f, 12f, 82f, 86f, 0), line(82f, 86f, 14f, 86f, 1)),
                    listOf(line(50f, 14f, 50f, 86f, 0), line(84f, 50f, 16f, 50f, 1))
                ),
                packages = pickPackages(
                    installedApps,
                    listOf("youtube", "music", "spotify", "camera", "photos", "gallery"),
                    4
                )
            ),
            GestureBinding(
                id = "gesture-down-right",
                name = context.getString(R.string.default_gesture_work),
                label = "↓→",
                accentColor = 0xFF34D399,
                samples = listOf(
                    listOf(line(18f, 12f, 18f, 86f, 0), line(18f, 86f, 86f, 86f, 1)),
                    listOf(line(50f, 14f, 50f, 86f, 0), line(16f, 50f, 84f, 50f, 1))
                ),
                packages = pickPackages(
                    installedApps,
                    listOf("gmail", "calendar", "keep", "notes", "calculator", "docs"),
                    8
                )
            ),
            GestureBinding(
                id = "gesture-o",
                name = context.getString(R.string.default_gesture_explore),
                label = "O",
                accentColor = 0xFFF472B6,
                samples = listOf(
                    listOf(circle(50f, 50f, 40f, true, 0)),
                    listOf(circle(50f, 50f, 40f, false, 0))
                ),
                packages = pickPackages(
                    installedApps,
                    listOf("chrome", "maps", "wallet", "settings", "ozon", "sber"),
                    12
                )
            )
        )
    }

    private fun line(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        strokeId: Int,
        steps: Int = 14
    ): List<Point> = List(steps + 1) { i ->
        val t = i.toFloat() / steps
        Point(x1 + (x2 - x1) * t, y1 + (y2 - y1) * t, strokeId)
    }

    private fun circle(
        cx: Float,
        cy: Float,
        r: Float,
        clockwise: Boolean,
        strokeId: Int,
        steps: Int = 32
    ): List<Point> {
        val startAngle = -Math.PI / 2.0
        return List(steps + 1) { i ->
            val t = i.toDouble() / steps
            val angle = if (clockwise) startAngle + t * Math.PI * 2 else startAngle - t * Math.PI * 2
            Point(
                (cx + cos(angle) * r).toFloat(),
                (cy + sin(angle) * r).toFloat(),
                strokeId
            )
        }
    }
}
