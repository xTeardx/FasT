package com.fasttouch.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.fasttouch.app.AppController
import com.fasttouch.app.R
import com.fasttouch.app.data.TriggerZone
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ZoneCard(controller: AppController) {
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
