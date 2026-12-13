package com.fasttouch.app.ui.editor

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.fasttouch.app.R
import com.fasttouch.app.data.GestureAccentPalette
import com.fasttouch.app.ui.Motion
import com.fasttouch.app.ui.bouncyClickable

@Composable
internal fun GestureNameField(
    name: String,
    isFolderSelection: Boolean,
    placeholderText: String,
    onNameChange: (String) -> Unit
) {
    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        label = {
            Text(
                stringResource(
                    if (isFolderSelection) R.string.editor_name_folder
                    else R.string.editor_name_optional
                )
            )
        },
        placeholder = { Text(placeholderText) },
        singleLine = true,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    )
}

@Composable
internal fun AccentColorRow(
    accent: Long,
    onSelect: (Long) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
    ) {
        items(GestureAccentPalette) { c ->
            val sel = c == accent
            val scale by animateFloatAsState(if (sel) 1.12f else 1f, Motion.bouncy(), label = "swatch")
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(CircleShape)
                    .background(Color(c))
                    .border(
                        3.dp,
                        if (sel) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                        CircleShape
                    )
                    .bouncyClickable(pressedScale = 0.85f) { onSelect(c) },
                contentAlignment = Alignment.Center
            ) {
                if (sel) {
                    Icon(
                        Icons.Rounded.Check,
                        null,
                        tint = Color.Black.copy(alpha = 0.75f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
