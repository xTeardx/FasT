package com.fasttouch.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.fasttouch.app.engine.Point
import kotlin.math.hypot

/**
 * Finger drawing surface with the same luminous Google-gradient trail as the system overlay.
 * Strokes are hoisted so callers can record samples or run live recognition.
 */
@Composable
fun DrawingPad(
    strokes: List<List<Point>>,
    onStrokesChange: (List<List<Point>>) -> Unit,
    modifier: Modifier = Modifier,
    onStrokeStart: () -> Unit = {},
    onStrokeEnd: () -> Unit = {},
    dimmed: Boolean = false,
    overlay: @Composable BoxScope.() -> Unit = {}
) {
    val currentStrokes by rememberUpdatedState(strokes)
    val change by rememberUpdatedState(onStrokesChange)
    val start by rememberUpdatedState(onStrokeStart)
    val end by rememberUpdatedState(onStrokeEnd)
    val density = LocalDensity.current
    val minStep = with(density) { 2.dp.toPx() }
    val glowW = with(density) { 12.dp.toPx() }
    val midW = with(density) { 5.dp.toPx() }
    val coreW = with(density) { 2.6.dp.toPx() }
    val dotGap = with(density) { 22.dp.toPx() }
    val dotR = with(density) { 1.2.dp.toPx() }

    val alpha by animateFloatAsState(if (dimmed) 0.25f else 1f, tween(260), label = "pad-alpha")
    val dotColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val gradient = listOf(Aurora.Blue, Aurora.Red, Aurora.Yellow, Aurora.Green)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    start()
                    val strokeId = currentStrokes.size
                    change(currentStrokes + listOf(listOf(Point(down.position.x, down.position.y, strokeId))))
                    while (true) {
                        val event = awaitPointerEvent()
                        val c = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) {
                            c.consume()
                            break
                        }
                        val pos = c.position
                        val list = currentStrokes
                        val last = list.lastOrNull().orEmpty()
                        val lp = last.lastOrNull()
                        if (lp == null || hypot(pos.x - lp.x, pos.y - lp.y) >= minStep) {
                            change(list.dropLast(1) + listOf(last + Point(pos.x, pos.y, strokeId)))
                        }
                        c.consume()
                    }
                    end()
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle dot grid
            var y = dotGap / 2f
            while (y < size.height) {
                var x = dotGap / 2f
                while (x < size.width) {
                    drawCircle(dotColor, radius = dotR, center = Offset(x, y))
                    x += dotGap
                }
                y += dotGap
            }
            val brush = Brush.linearGradient(gradient, Offset.Zero, Offset(size.width, size.height))
            for (stroke in strokes) {
                if (stroke.size < 2) {
                    stroke.firstOrNull()?.let {
                        drawCircle(Color.White.copy(alpha = alpha), radius = coreW, center = Offset(it.x, it.y))
                    }
                    continue
                }
                val p = buildComposeSpline(stroke)
                drawPath(p, brush, alpha = 0.35f * alpha, style = Stroke(glowW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(p, brush, alpha = alpha, style = Stroke(midW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(p, Color.White, alpha = alpha, style = Stroke(coreW, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        overlay()
    }
}
