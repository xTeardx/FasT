package com.fasttouch.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fasttouch.app.engine.Point
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Press-to-squish spring feedback used across all tappable expressive surfaces. */
fun Modifier.bouncyClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.95f,
    onClick: () -> Unit
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = Motion.bouncy(),
        label = "press"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = androidx.compose.material3.ripple(),
            enabled = enabled,
            onClick = onClick
        )
}

@Composable
fun ExpressiveCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val m = if (onClick != null) {
        modifier
            .clip(shape)
            .bouncyClickable(pressedScale = 0.97f, onClick = onClick)
    } else modifier
    Surface(shape = shape, color = color, modifier = m) { content() }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 8.dp, top = 10.dp, bottom = 2.dp)
    )
}

@Composable
fun IconBadge(
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    size: Dp = 40.dp,
    shape: Shape = RoundedCornerShape(14.dp)
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(container),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
fun ExpressiveSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        thumbContent = if (checked) {
            {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else null
    )
}

/** Row with icon, title, subtitle and a trailing slot — the settings list primitive. */
@Composable
fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val rowMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier = rowMod
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        IconBadge(icon)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke()
    }
}

/** Slowly drifting Google-colored blobs, the Circle to Search / Gemini aurora. */
@Composable
fun AuroraBackdrop(modifier: Modifier = Modifier, intensity: Float = 1f) {
    val transition = rememberInfiniteTransition(label = "aurora")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
        label = "aurora-t"
    )
    val colors = listOf(Aurora.Blue, Aurora.Red, Aurora.Yellow, Aurora.Green)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val r = max(w, h) * 0.62f
        colors.forEachIndexed { i, c ->
            val phase = t + i * 1.57f
            val cx = w * (0.5f + 0.42f * cos(phase * (if (i % 2 == 0) 1f else -1f)))
            val cy = h * (0.5f + 0.48f * sin(phase * 0.8f + i))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(c.copy(alpha = 0.42f * intensity), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = r
                ),
                radius = r,
                center = Offset(cx, cy)
            )
        }
    }
}

/** Soft pulsing status dot. */
@Composable
fun PulseDot(color: Color, active: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val p by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing)),
        label = "pulse-p"
    )
    Canvas(modifier = modifier.size(14.dp)) {
        val base = size.minDimension / 2f
        if (active) {
            drawCircle(color.copy(alpha = 0.35f * (1f - p)), radius = base * (0.5f + p * 0.9f))
        }
        drawCircle(color, radius = base * 0.5f)
    }
}

@Composable
fun GestureMiniPreview(
    strokes: List<List<Point>>,
    color: Color,
    modifier: Modifier = Modifier,
    strokeWidthDp: Float = 2.4f
) {
    val density = LocalDensity.current
    val sw = with(density) { strokeWidthDp.dp.toPx() }
    Canvas(modifier = modifier) {
        val valid = strokes.filter { it.isNotEmpty() }
        if (valid.isEmpty()) return@Canvas

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (s in valid) for (p in s) {
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }
        val w = maxX - minX
        val h = maxY - minY
        val maxDim = max(max(w, h), 1f)
        val pad = sw
        val drawSize = min(size.width, size.height) - pad * 2f
        val scale = drawSize / maxDim
        val ox = (size.width - w * scale) / 2f
        val oy = (size.height - h * scale) / 2f

        for (s in valid) {
            val mapped = s.map { Point(ox + (it.x - minX) * scale, oy + (it.y - minY) * scale, it.strokeId) }
            if (mapped.size < 2) continue
            drawPath(
                buildComposeSpline(mapped),
                color = color,
                style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        // Start dot shows the drawing direction.
        valid.firstOrNull()?.firstOrNull()?.let { p ->
            drawCircle(color, radius = sw * 1.1f, center = Offset(ox + (p.x - minX) * scale, oy + (p.y - minY) * scale))
        }
    }
}

fun buildComposeSpline(stroke: List<Point>): Path {
    val path = Path()
    path.moveTo(stroke[0].x, stroke[0].y)
    if (stroke.size == 2) {
        path.lineTo(stroke[1].x, stroke[1].y)
        return path
    }
    for (i in 1 until stroke.size - 1) {
        val midX = (stroke[i].x + stroke[i + 1].x) / 2f
        val midY = (stroke[i].y + stroke[i + 1].y) / 2f
        path.quadraticTo(stroke[i].x, stroke[i].y, midX, midY)
    }
    path.lineTo(stroke.last().x, stroke.last().y)
    return path
}

private val iconBitmapCache = HashMap<String, Bitmap>()

@Composable
fun AppDrawableIcon(drawable: Drawable, sizeDp: Int, modifier: Modifier = Modifier, cacheKey: String? = null) {
    val density = LocalDensity.current
    val sizePx = with(density) { sizeDp.dp.roundToPx() }
    val bmp = remember(drawable, sizePx) {
        val key = cacheKey?.let { "$it@$sizePx" }
        key?.let { iconBitmapCache[it] } ?: run {
            val b = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
            } else {
                val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val c = AndroidCanvas(out)
                val old = drawable.bounds
                drawable.setBounds(0, 0, sizePx, sizePx)
                drawable.draw(c)
                drawable.bounds = old
                out
            }
            if (key != null) iconBitmapCache[key] = b
            b
        }
    }
    Image(
        bitmap = bmp.asImageBitmap(),
        contentDescription = null,
        modifier = modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
    )
}

/** Overlapping stack of app icons, like a Material avatar group. */
@Composable
fun AppIconStack(
    icons: List<Pair<String, Drawable>>,
    sizeDp: Int = 26,
    max: Int = 5,
    ringColor: Color = MaterialTheme.colorScheme.surfaceContainer
) {
    val shown = icons.take(max)
    val overlap = (sizeDp * 0.32f).dp
    Row(verticalAlignment = Alignment.CenterVertically) {
        shown.forEachIndexed { i, (pkg, d) ->
            Box(
                modifier = Modifier
                    .offset(x = -overlap * i)
                    .clip(CircleShape)
                    .background(ringColor)
                    .padding(2.dp)
            ) {
                AppDrawableIcon(d, sizeDp, cacheKey = pkg)
            }
        }
        val extra = icons.size - shown.size
        if (extra > 0) {
            Spacer(Modifier.width(2.dp))
            Text(
                "+$extra",
                modifier = Modifier.offset(x = -overlap * shown.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun Pill(
    text: String,
    container: Color,
    content: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(container)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) Icon(icon, null, tint = content, modifier = Modifier.size(14.dp))
        Text(
            text,
            color = content,
            fontSize = 12.sp,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))
