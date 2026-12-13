package com.fasttouch.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Shortcut
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fasttouch.app.AppController
import com.fasttouch.app.R
import com.fasttouch.app.data.BindingMode
import com.fasttouch.app.data.GestureBinding
import com.fasttouch.app.data.SystemAction

fun systemActionIcon(action: SystemAction): ImageVector = when (action) {
    SystemAction.FLASHLIGHT -> Icons.Rounded.FlashlightOn
    SystemAction.WIFI_PANEL -> Icons.Rounded.Wifi
    SystemAction.BLUETOOTH -> Icons.Rounded.Bluetooth
    SystemAction.VPN_SETTINGS -> Icons.Rounded.VpnKey
    SystemAction.SCREENSHOT -> Icons.Rounded.Screenshot
    SystemAction.LOCK_SCREEN -> Icons.Rounded.Lock
    SystemAction.QUICK_SETTINGS -> Icons.Rounded.Tune
    SystemAction.MEDIA_PLAY_PAUSE -> Icons.Rounded.PlayArrow
}

fun systemActionLabelRes(action: SystemAction): Int = when (action) {
    SystemAction.FLASHLIGHT -> R.string.sys_action_flashlight
    SystemAction.WIFI_PANEL -> R.string.sys_action_wifi
    SystemAction.BLUETOOTH -> R.string.sys_action_bluetooth
    SystemAction.VPN_SETTINGS -> R.string.sys_action_vpn
    SystemAction.SCREENSHOT -> R.string.sys_action_screenshot
    SystemAction.LOCK_SCREEN -> R.string.sys_action_lock
    SystemAction.QUICK_SETTINGS -> R.string.sys_action_qs
    SystemAction.MEDIA_PLAY_PAUSE -> R.string.sys_action_media
}

@Composable
fun GestureCard(
    g: GestureBinding,
    controller: AppController,
    onClick: () -> Unit,
    trailing: @Composable (() -> Unit)? = null
) {
    val accent = Color(g.accentColor)
    val apps = g.packages.mapNotNull { pkg -> controller.appsMap[pkg]?.let { pkg to it.icon } }
    val direct = g.mode == BindingMode.APP || apps.size == 1
    ExpressiveCard(shape = RoundedCornerShape(28.dp), onClick = onClick) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                GestureMiniPreview(
                    strokes = g.samples.firstOrNull().orEmpty(),
                    color = accent,
                    modifier = Modifier.size(38.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    g.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        g.systemAction != null -> {
                            Pill(
                                text = stringResource(R.string.badge_action),
                                container = accent.copy(alpha = 0.16f),
                                content = MaterialTheme.colorScheme.onSurface,
                                icon = systemActionIcon(g.systemAction)
                            )
                        }
                        !g.shortcutUri.isNullOrBlank() -> {
                            Pill(
                                text = stringResource(R.string.badge_shortcut),
                                container = accent.copy(alpha = 0.16f),
                                content = MaterialTheme.colorScheme.onSurface,
                                icon = Icons.AutoMirrored.Rounded.Shortcut
                            )
                            val shortcutApp = g.shortcutPackage?.let { pkg -> controller.appsMap[pkg]?.let { pkg to it.icon } }
                            if (shortcutApp != null) {
                                Spacer(Modifier.width(10.dp))
                                AppDrawableIcon(shortcutApp.second, 22, cacheKey = shortcutApp.first)
                            }
                        }
                        else -> {
                            Pill(
                                text = stringResource(if (direct) R.string.badge_app else R.string.badge_folder),
                                container = accent.copy(alpha = 0.16f),
                                content = MaterialTheme.colorScheme.onSurface,
                                icon = if (direct) Icons.AutoMirrored.Rounded.ArrowForward else Icons.Rounded.Folder
                            )
                            Spacer(Modifier.width(10.dp))
                            AppIconStack(apps, sizeDp = 22, max = 4)
                        }
                    }
                }
            }
            trailing?.invoke()
        }
    }
}
