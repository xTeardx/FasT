package com.fasttouch.app.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fasttouch.app.AppController
import com.fasttouch.app.BuildConfig
import com.fasttouch.app.R
import com.fasttouch.app.data.DelayPresets
import com.fasttouch.app.data.SelectionMode
import com.fasttouch.app.data.TriggerZone
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(controller: AppController) {
    val settings = controller.settings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.tab_settings), style = MaterialTheme.typography.displaySmall)
            Text(
                stringResource(R.string.settings_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SectionLabel(stringResource(R.string.settings_section_trigger))
        DelayCard(
            delayMs = settings.recognitionDelayMs,
            onChange = { controller.updateSettings(controller.settings.copy(recognitionDelayMs = it)) }
        )

        SectionLabel(stringResource(R.string.settings_section_recognition))
        RecognitionCard(controller)

        SectionLabel(stringResource(R.string.settings_section_zone))
        ZoneCard(controller)

        SectionLabel(stringResource(R.string.settings_section_touch))
        ExpressiveCard(shape = RoundedCornerShape(30.dp)) {
            Column {
                SettingRow(
                    icon = Icons.Rounded.TouchApp,
                    title = stringResource(R.string.settings_passthru_title),
                    subtitle = stringResource(
                        if (controller.permissions.accessibility) R.string.settings_passthru_sub_on
                        else R.string.settings_passthru_sub_off
                    )
                ) {
                    if (controller.permissions.accessibility) {
                        ExpressiveSwitch(settings.passThroughTaps) {
                            controller.updateSettings(settings.copy(passThroughTaps = it))
                        }
                    } else {
                        FilledTonalButton(onClick = controller::openAccessibilitySettings) {
                            Text(stringResource(R.string.action_enable))
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.surface, thickness = 2.dp)
                SettingRow(
                    icon = Icons.Rounded.Home,
                    title = stringResource(R.string.settings_home_only_title),
                    subtitle = stringResource(
                        if (controller.permissions.accessibility) R.string.settings_home_only_sub_on
                        else R.string.settings_home_only_sub_off
                    ),
                    onClick = if (controller.permissions.accessibility) {
                        { controller.updateSettings(settings.copy(onlyOnHomeScreen = !settings.onlyOnHomeScreen)) }
                    } else null
                ) {
                    if (controller.permissions.accessibility) {
                        ExpressiveSwitch(settings.onlyOnHomeScreen) {
                            controller.updateSettings(settings.copy(onlyOnHomeScreen = it))
                        }
                    } else {
                        FilledTonalButton(onClick = controller::openAccessibilitySettings) {
                            Text(stringResource(R.string.action_enable))
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.surface, thickness = 2.dp)
                SettingRow(
                    icon = Icons.Rounded.Vibration,
                    title = stringResource(R.string.settings_haptics_title),
                    subtitle = stringResource(R.string.settings_haptics_sub),
                    onClick = { controller.updateSettings(settings.copy(haptics = !settings.haptics)) }
                ) {
                    ExpressiveSwitch(settings.haptics) { controller.updateSettings(settings.copy(haptics = it)) }
                }
            }
        }

        SectionLabel(stringResource(R.string.settings_section_about))
        ExpressiveCard(shape = RoundedCornerShape(30.dp)) {
            SettingRow(
                icon = Icons.Rounded.Info,
                title = stringResource(R.string.settings_about_title, BuildConfig.VERSION_NAME),
                subtitle = stringResource(R.string.settings_about_sub)
            )
        }
    }
}

private data class DelayPreset(@StringRes val labelRes: Int, val ms: Int)

private val delayPresets = listOf(
    DelayPreset(R.string.delay_preset_instant, DelayPresets.INSTANT),
    DelayPreset(R.string.delay_preset_fast, DelayPresets.FAST),
    DelayPreset(R.string.delay_preset_default, DelayPresets.DEFAULT),
    DelayPreset(R.string.delay_preset_relaxed, DelayPresets.RELAXED)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DelayCard(delayMs: Int, onChange: (Int) -> Unit) {
    // Local slider state for buttery dragging; persisted on release.
    var dragging by remember { mutableStateOf(false) }
    var sliderValue by remember { mutableFloatStateOf(delayMs.toFloat()) }
    val shown = if (dragging) sliderValue.roundToInt() else delayMs
    val instant = shown == 0
    val subtitleColor = if (instant) {
        MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.88f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    ExpressiveCard(
        shape = RoundedCornerShape(32.dp),
        color = if (instant) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(
                    if (instant) Icons.Rounded.Bolt else Icons.Rounded.Timer,
                    tint = if (instant) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    container = if (instant) {
                        MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    shape = CircleShape
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.delay_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.delay_sub),
                        style = MaterialTheme.typography.bodyMedium,
                        color = subtitleColor
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            AnimatedContent(
                targetState = shown,
                transitionSpec = {
                    val up = targetState > initialState
                    (slideInVertically(Motion.offsetSpring) { if (up) it / 2 else -it / 2 } + fadeIn()) togetherWith
                        (slideOutVertically(Motion.offsetSpring) { if (up) -it / 2 else it / 2 } + fadeOut())
                },
                label = "delay-value"
            ) { v ->
                Row(verticalAlignment = Alignment.Bottom) {
                    if (v == 0) {
                        Text("0", style = HeroNumberStyle)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.delay_instant_unit),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(bottom = 9.dp)
                        )
                    } else {
                        Text("$v", style = HeroNumberStyle)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.delay_ms_unit),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(bottom = 9.dp)
                        )
                    }
                }
            }

            Slider(
                value = if (dragging) sliderValue else delayMs.toFloat(),
                onValueChange = {
                    dragging = true
                    sliderValue = (it / 50f).roundToInt() * 50f
                },
                onValueChangeFinished = {
                    dragging = false
                    onChange(sliderValue.roundToInt())
                },
                valueRange = 0f..DelayPresets.MAX.toFloat(),
                colors = if (instant) {
                    SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        activeTrackColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        inactiveTrackColor = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.22f)
                    )
                } else {
                    SliderDefaults.colors()
                }
            )

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(
                        if (instant) {
                            MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.10f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        }
                    )
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                delayPresets.forEach { p ->
                    val isSelected = shown == p.ms
                    val pillBg by animateColorAsState(
                        targetValue = when {
                            isSelected && instant -> MaterialTheme.colorScheme.onTertiaryContainer
                            isSelected -> MaterialTheme.colorScheme.primary
                            else -> Color.Transparent
                        },
                        animationSpec = Motion.effects(),
                        label = "delay-pill-bg"
                    )
                    val pillTextColor by animateColorAsState(
                        targetValue = when {
                            isSelected && instant -> MaterialTheme.colorScheme.tertiaryContainer
                            isSelected -> MaterialTheme.colorScheme.onPrimary
                            instant -> MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.82f)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = Motion.effects(),
                        label = "delay-pill-fg"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .bouncyClickable(pressedScale = 0.94f) {
                                sliderValue = p.ms.toFloat()
                                onChange(p.ms)
                            }
                            .background(pillBg)
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(p.labelRes),
                            color = pillTextColor,
                            maxLines = 1,
                            softWrap = false,
                            fontSize = 11.5.sp,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            AnimatedContent(targetState = instant, label = "delay-hint") { inst ->
                Text(
                    stringResource(if (inst) R.string.delay_hint_instant else R.string.delay_hint_delayed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = subtitleColor
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecognitionCard(controller: AppController) {
    val settings = controller.settings
    var sens by remember(settings.sensitivity) { mutableFloatStateOf(settings.sensitivity) }
    var dwell by remember(settings.dwellMs) { mutableFloatStateOf(settings.dwellMs.toFloat()) }

    ExpressiveCard(shape = RoundedCornerShape(32.dp)) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Gesture, shape = CircleShape)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.recog_strictness_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(
                            when {
                                sens < 0.52f -> R.string.recog_lenient
                                sens < 0.66f -> R.string.recog_balanced
                                else -> R.string.recog_strict
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Slider(
                value = sens,
                onValueChange = { sens = it },
                onValueChangeFinished = { controller.updateSettings(controller.settings.copy(sensitivity = sens)) },
                valueRange = 0.4f..0.8f
            )
            Row {
                Text(
                    stringResource(R.string.recog_label_lenient),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    stringResource(R.string.recog_label_strict),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.recog_folder_mode_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = settings.selectionMode == SelectionMode.TAP,
                    onClick = { controller.updateSettings(settings.copy(selectionMode = SelectionMode.TAP)) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    label = { Text(stringResource(R.string.recog_mode_tap)) }
                )
                SegmentedButton(
                    selected = settings.selectionMode == SelectionMode.ONE_STROKE,
                    onClick = { controller.updateSettings(settings.copy(selectionMode = SelectionMode.ONE_STROKE)) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    label = { Text(stringResource(R.string.recog_mode_one_stroke)) }
                )
            }
            AnimatedVisibility(
                visible = settings.selectionMode == SelectionMode.ONE_STROKE,
                enter = expandVertically(Motion.spatial()) + fadeIn(),
                exit = shrinkVertically(Motion.spatial()) + fadeOut()
            ) {
                Column(modifier = Modifier.padding(top = 14.dp)) {
                    Text(
                        stringResource(R.string.recog_dwell_hint, dwell.roundToInt()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = dwell,
                        onValueChange = { dwell = it },
                        onValueChangeFinished = {
                            controller.updateSettings(controller.settings.copy(dwellMs = dwell.roundToInt()))
                        },
                        valueRange = 150f..700f
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZoneCard(controller: AppController) {
    val settings = controller.settings
    val zone = settings.triggerZone
    val presets = listOf(
        R.string.zone_preset_right to TriggerZone(56, 48, 42, 34),
        R.string.zone_preset_left to TriggerZone(2, 48, 42, 34),
        R.string.zone_preset_bottom to TriggerZone(6, 56, 88, 30)
    )
    ExpressiveCard(shape = RoundedCornerShape(32.dp)) {
        Column(modifier = Modifier.padding(20.dp)) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                presets.forEachIndexed { i, (labelRes, target) ->
                    SegmentedButton(
                        selected = zone == target,
                        onClick = { controller.updateSettings(settings.copy(triggerZone = target)) },
                        shape = SegmentedButtonDefaults.itemShape(i, presets.size),
                        label = { Text(stringResource(labelRes)) }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                ZonePreviewEditor(
                    zone = zone,
                    onChange = { controller.updateSettings(controller.settings.copy(triggerZone = it)) }
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.zone_drag_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    ExpressiveCard(shape = RoundedCornerShape(30.dp)) {
        SettingRow(
            icon = Icons.Rounded.Visibility,
            title = stringResource(R.string.zone_show_hint_title),
            subtitle = stringResource(R.string.zone_show_hint_sub),
            onClick = { controller.updateSettings(settings.copy(showZoneHint = !settings.showZoneHint)) }
        ) {
            ExpressiveSwitch(settings.showZoneHint) { controller.updateSettings(settings.copy(showZoneHint = it)) }
        }
    }
}

@Composable
private fun ZonePreviewEditor(zone: TriggerZone, onChange: (TriggerZone) -> Unit) {
    val density = LocalDensity.current
    val previewW = 168.dp
    val previewH = 330.dp
    val inset = 7.dp
    val boundsWPx = with(density) { (previewW - inset * 2).toPx() }
    val boundsHPx = with(density) { (previewH - inset * 2).toPx() }
    val currentZone by rememberUpdatedState(zone)
    var active by remember { mutableStateOf(false) }
    // Float accumulators so slow drags are not lost to per-event rounding.
    var fx by remember { mutableFloatStateOf(0f) }
    var fy by remember { mutableFloatStateOf(0f) }
    var fw by remember { mutableFloatStateOf(0f) }
    var fh by remember { mutableFloatStateOf(0f) }
    val glow by animateFloatAsState(if (active) 0.42f else 0.24f, Motion.effects(), label = "zone-glow")

    Box(
        modifier = Modifier
            .size(previewW, previewH)
            .clip(RoundedCornerShape(34.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(3.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(34.dp))
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp)
                .size(9.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inset)
        ) {
            val safeColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                drawLine(safeColor, Offset(0f, size.height * 0.08f), Offset(size.width, size.height * 0.08f), strokeWidth = 1.5f, pathEffect = dash)
                drawLine(safeColor, Offset(0f, size.height * 0.90f), Offset(size.width, size.height * 0.90f), strokeWidth = 1.5f, pathEffect = dash)
            }
            val leftPx = (boundsWPx * zone.x / 100f).roundToInt()
            val topPx = (boundsHPx * zone.y / 100f).roundToInt()
            val boxW = with(density) { (boundsWPx * zone.width / 100f).toDp() }
            val boxH = with(density) { (boundsHPx * zone.height / 100f).toDp() }

            Box(
                modifier = Modifier
                    .offset { IntOffset(leftPx, topPx) }
                    .size(boxW, boxH)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = glow))
                    .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(24.dp))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = {
                                active = true
                                fx = currentZone.x.toFloat()
                                fy = currentZone.y.toFloat()
                            },
                            onDragEnd = { active = false },
                            onDragCancel = { active = false }
                        ) { change, drag ->
                            change.consume()
                            val cur = currentZone
                            fx = (fx + drag.x / boundsWPx * 100f).coerceIn(0f, (100 - cur.width).toFloat())
                            fy = (fy + drag.y / boundsHPx * 100f).coerceIn(8f, (90 - cur.height).toFloat())
                            val next = cur.copy(x = fx.roundToInt(), y = fy.roundToInt()).clamped()
                            if (next != cur) onChange(next)
                        }
                    }
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .border(3.dp, MaterialTheme.colorScheme.surfaceContainerLowest, CircleShape)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = {
                                    active = true
                                    fw = currentZone.width.toFloat()
                                    fh = currentZone.height.toFloat()
                                },
                                onDragEnd = { active = false },
                                onDragCancel = { active = false }
                            ) { change, drag ->
                                change.consume()
                                val cur = currentZone
                                val maxW = min(88, 100 - cur.x).toFloat()
                                fw = (fw + drag.x / boundsWPx * 100f).coerceIn(18f, maxW)
                                val nextW = max(18, fw.roundToInt())
                                val maxH = min(min(45, 90 - cur.y), 3200 / nextW).toFloat()
                                fh = (fh + drag.y / boundsHPx * 100f).coerceIn(15f, max(15f, maxH))
                                val next = cur.copy(width = nextW, height = max(15, fh.roundToInt())).clamped()
                                if (next != cur) onChange(next)
                            }
                        }
                )
            }
        }
    }
}
