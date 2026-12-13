package com.fasttouch.app.ui.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fasttouch.app.R
import com.fasttouch.app.engine.Point
import com.fasttouch.app.ui.DrawingPad
import com.fasttouch.app.ui.GestureMiniPreview
import com.fasttouch.app.ui.Motion
import com.fasttouch.app.ui.Pill
import com.fasttouch.app.ui.bouncyClickable

@Composable
internal fun GesturePadSection(
    strokes: List<List<Point>>,
    hasSamples: Boolean,
    conflict: String?,
    onStrokesChange: (List<List<Point>>) -> Unit,
    onStrokeStart: () -> Unit,
    onStrokeEnd: () -> Unit,
    onClear: () -> Unit
) {
    Column {
        DrawingPad(
            strokes = strokes,
            onStrokesChange = onStrokesChange,
            onStrokeStart = onStrokeStart,
            onStrokeEnd = onStrokeEnd,
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
        ) {
            if (strokes.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Rounded.Draw,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(
                            if (!hasSamples) R.string.editor_pad_empty
                            else R.string.editor_pad_more
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                FilledTonalIconButton(
                    onClick = onClear,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = stringResource(R.string.action_clear))
                }
            }
        }
        AnimatedVisibility(
            visible = conflict != null && strokes.isNotEmpty(),
            enter = expandVertically(Motion.spatial()) + fadeIn(),
            exit = shrinkVertically(Motion.spatial()) + fadeOut()
        ) {
            Pill(
                text = stringResource(R.string.editor_conflict, conflict ?: ""),
                container = MaterialTheme.colorScheme.secondaryContainer,
                content = MaterialTheme.colorScheme.onSecondaryContainer,
                icon = Icons.Rounded.WarningAmber,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
internal fun SamplesRow(
    samples: List<List<List<Point>>>,
    accent: Color,
    canAdd: Boolean,
    onAdd: () -> Unit,
    onRemove: (Int) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            itemsIndexed(samples) { idx, s ->
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .bouncyClickable(pressedScale = 0.88f) { onRemove(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    GestureMiniPreview(s, accent, Modifier.size(34.dp), strokeWidthDp = 2f)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, null, modifier = Modifier.size(9.dp))
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        AnimatedContent(
            targetState = canAdd,
            transitionSpec = { (fadeIn() + scaleIn(Motion.bouncy())) togetherWith (fadeOut() + scaleOut()) },
            label = "add-sample"
        ) { can ->
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (can) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer
                    )
                    .bouncyClickable(enabled = can, onClick = onAdd)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (samples.isEmpty()) stringResource(R.string.editor_sample)
                    else stringResource(R.string.editor_sample_count, samples.size),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
