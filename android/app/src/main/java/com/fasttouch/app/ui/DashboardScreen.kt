package com.fasttouch.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CenterFocusWeak
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.Shortcut
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fasttouch.app.AppController
import com.fasttouch.app.R
import com.fasttouch.app.data.BindingMode
import com.fasttouch.app.data.GestureBinding
import com.fasttouch.app.data.SelectionMode
import com.fasttouch.app.data.SystemAction
import com.fasttouch.app.data.describeDelay
import com.fasttouch.app.data.describeTriggerZone
import com.fasttouch.app.data.pluralGestures
import com.fasttouch.app.engine.GestureRecognizer
import com.fasttouch.app.engine.GestureTemplate
import com.fasttouch.app.engine.Point
import kotlinx.coroutines.delay

@Composable
fun DashboardScreen(
    controller: AppController,
    onOpenGestures: () -> Unit,
    onOpenSettings: () -> Unit,
    onEditGesture: (GestureBinding) -> Unit
) {
    val context = LocalContext.current
    val settings = controller.settings
    val perms = controller.permissions
    val gestures = controller.gestures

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
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(R.string.dash_tagline),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AnimatedVisibility(
            visible = !perms.overlay || !perms.accessibility,
            enter = expandVertically(Motion.spatial()) + fadeIn(),
            exit = shrinkVertically(Motion.spatial()) + fadeOut()
        ) {
            SetupCard(controller)
        }

        HeroCard(
            enabled = settings.enabled,
            canEnable = perms.overlay,
            subtitle = "${pluralGestures(context, gestures.size)} · ${describeTriggerZone(context, settings.triggerZone)} · ${describeDelay(context, settings.recognitionDelayMs).substringBefore(" ·")}",
            onToggle = { want ->
                if (want && !perms.overlay) controller.openOverlaySettings()
                else controller.updateSettings(settings.copy(enabled = want))
            }
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BentoTile(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.AutoAwesome,
                title = stringResource(R.string.dash_tile_gestures),
                value = pluralGestures(context, gestures.size),
                container = MaterialTheme.colorScheme.primaryContainer,
                content = MaterialTheme.colorScheme.onPrimaryContainer,
                onClick = onOpenGestures
            )
            BentoTile(
                modifier = Modifier.weight(1f),
                icon = if (settings.recognitionDelayMs == 0) Icons.Rounded.Bolt else Icons.Rounded.Timer,
                title = stringResource(R.string.dash_tile_delay),
                value = describeDelay(context, settings.recognitionDelayMs),
                container = MaterialTheme.colorScheme.tertiaryContainer,
                content = MaterialTheme.colorScheme.onTertiaryContainer,
                onClick = onOpenSettings
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BentoTile(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.CenterFocusWeak,
                title = stringResource(R.string.dash_tile_zone),
                value = describeTriggerZone(context, settings.triggerZone),
                onClick = onOpenSettings
            )
            BentoTile(
                modifier = Modifier.weight(1f),
                icon = if (settings.selectionMode == SelectionMode.TAP) Icons.Rounded.TouchApp else Icons.Rounded.Swipe,
                title = stringResource(R.string.dash_tile_folder_mode),
                value = stringResource(
                    if (settings.selectionMode == SelectionMode.TAP) R.string.dash_mode_tap else R.string.dash_mode_one_stroke
                ),
                onClick = {
                    controller.updateSettings(
                        settings.copy(
                            selectionMode = if (settings.selectionMode == SelectionMode.TAP) {
                                SelectionMode.ONE_STROKE
                            } else SelectionMode.TAP
                        )
                    )
                }
            )
        }

        SectionLabel(stringResource(R.string.dash_section_practice))
        PracticeCard(controller)

        if (gestures.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel(stringResource(R.string.dash_section_your_gestures), modifier = Modifier.weight(1f))
                Text(
                    stringResource(R.string.dash_all),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .bouncyClickable(onClick = onOpenGestures)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            gestures.take(4).forEach { g ->
                GestureCard(g, controller, onClick = { onEditGesture(g) })
            }
        }
    }
}

@Composable
private fun SetupCard(controller: AppController) {
    val perms = controller.permissions
    ExpressiveCard(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(32.dp)) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(
                stringResource(R.string.setup_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 20.dp, top = 12.dp, end = 20.dp)
            )
            Text(
                stringResource(R.string.setup_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp)
            )
            if (!perms.overlay) {
                SetupStep(
                    icon = Icons.Rounded.Layers,
                    title = stringResource(R.string.setup_overlay_title),
                    subtitle = stringResource(R.string.setup_overlay_sub),
                    done = false,
                    onClick = controller::openOverlaySettings
                )
            }
            if (!perms.accessibility) {
                SetupStep(
                    icon = Icons.Rounded.TouchApp,
                    title = stringResource(R.string.setup_a11y_title),
                    subtitle = stringResource(R.string.setup_a11y_sub),
                    done = false,
                    onClick = controller::openAccessibilitySettings
                )
            }
            if (!perms.notifications) {
                SetupStep(
                    icon = Icons.Rounded.Notifications,
                    title = stringResource(R.string.setup_notif_title),
                    subtitle = stringResource(R.string.setup_notif_sub),
                    done = false,
                    onClick = controller::openAppSettings
                )
            }
        }
    }
}

@Composable
private fun SetupStep(
    icon: ImageVector,
    title: String,
    subtitle: String,
    done: Boolean,
    onClick: () -> Unit
) {
    SettingRow(
        icon = if (done) Icons.Rounded.CheckCircle else icon,
        title = title,
        subtitle = subtitle,
        onClick = if (done) null else onClick
    ) {
        AnimatedContent(targetState = done, label = "step") { d ->
            if (d) {
                Pill(
                    stringResource(R.string.action_done),
                    MaterialTheme.colorScheme.tertiaryContainer,
                    MaterialTheme.colorScheme.onTertiaryContainer
                )
            } else {
                FilledTonalButton(onClick = onClick) { Text(stringResource(R.string.action_grant)) }
            }
        }
    }
}

@Composable
private fun HeroCard(
    enabled: Boolean,
    canEnable: Boolean,
    subtitle: String,
    onToggle: (Boolean) -> Unit
) {
    val corner by animateDpAsState(if (enabled) 44.dp else 32.dp, Motion.bouncy(), label = "hero-corner")
    val aurora by animateFloatAsState(if (enabled) 1f else 0f, tween(700), label = "hero-aurora")
    val container by animateColorAsState(
        if (enabled) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainer,
        tween(400),
        label = "hero-bg"
    )
    val shape = RoundedCornerShape(corner)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(212.dp)
            .clip(shape)
            .bouncyClickable(pressedScale = 0.98f) { onToggle(!enabled) }
            .background(container)
    ) {
        if (aurora > 0.01f) {
            AuroraBackdrop(modifier = Modifier.fillMaxSize(), intensity = aurora)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(22.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (!canEnable) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.hero_need_permission),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Spacer(Modifier.height(1.dp))
            }

            Column {
                AnimatedContent(
                    targetState = enabled,
                    transitionSpec = {
                        (fadeIn(tween(220)) + scaleIn(Motion.spatial(), initialScale = 0.92f)) togetherWith
                            (fadeOut(tween(120)) + scaleOut(targetScale = 1.04f))
                    },
                    label = "hero-title"
                ) { on ->
                    Text(
                        stringResource(if (on) R.string.hero_enabled else R.string.hero_disabled),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(12.dp))
                    ExpressiveSwitch(checked = enabled, onCheckedChange = onToggle)
                }
            }
        }
    }
}

@Composable
private fun BentoTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    value: String,
    container: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    ExpressiveCard(
        modifier = modifier.height(128.dp),
        shape = RoundedCornerShape(30.dp),
        color = container,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            IconBadge(
                icon = icon,
                tint = content,
                container = content.copy(alpha = 0.10f),
                shape = CircleShape
            )
            Spacer(Modifier.weight(1f))
            Text(title, style = MaterialTheme.typography.titleMedium, color = content)
            AnimatedContent(targetState = value, label = "bento-value") { v ->
                Text(
                    v,
                    style = MaterialTheme.typography.bodyMedium,
                    color = content.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private sealed interface PracticeResult {
    data class Match(val binding: GestureBinding, val score: Float) : PracticeResult
    data object NoMatch : PracticeResult
}

@Composable
private fun PracticeCard(controller: AppController) {
    var strokes by remember { mutableStateOf<List<List<Point>>>(emptyList()) }
    var result by remember { mutableStateOf<PracticeResult?>(null) }
    var drawing by remember { mutableStateOf(false) }
    var endTick by remember { mutableIntStateOf(0) }
    val delayMs = controller.settings.recognitionDelayMs

    // Same timing as the real overlay: wait for the recognition delay after the finger lifts.
    LaunchedEffect(endTick) {
        if (endTick == 0) return@LaunchedEffect
        delay(delayMs.toLong())
        if (drawing) return@LaunchedEffect
        val templates = controller.gestures.map { GestureTemplate(it.id, it.name, it.samples) }
        val r = GestureRecognizer.recognizeGesture(strokes, templates, controller.settings.sensitivity)
        result = if (r != null) {
            controller.gestures.firstOrNull { it.id == r.templateId }?.let { PracticeResult.Match(it, r.score) }
                ?: PracticeResult.NoMatch
        } else PracticeResult.NoMatch
        strokes = emptyList()
        delay(1800)
        result = null
    }

    ExpressiveCard(shape = RoundedCornerShape(32.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            DrawingPad(
                strokes = strokes,
                onStrokesChange = { strokes = it },
                onStrokeStart = {
                    drawing = true
                    result = null
                },
                onStrokeEnd = {
                    drawing = false
                    endTick++
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            ) {
                if (strokes.isEmpty() && result == null) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Rounded.Draw,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.practice_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                AnimatedContent(
                    targetState = result,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(Motion.bouncy(), initialScale = 0.8f)) togetherWith
                            (fadeOut(tween(160)) + scaleOut(targetScale = 0.9f))
                    },
                    modifier = Modifier.align(Alignment.Center),
                    label = "practice-result"
                ) { r ->
                    when (r) {
                        is PracticeResult.Match -> PracticeMatchChip(r, controller)
                        PracticeResult.NoMatch -> Pill(
                            stringResource(R.string.practice_no_match),
                            MaterialTheme.colorScheme.errorContainer,
                            MaterialTheme.colorScheme.onErrorContainer,
                            icon = Icons.Rounded.SearchOff
                        )
                        null -> Spacer(Modifier.size(1.dp))
                    }
                }
            }
        }
    }
}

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
private fun PracticeMatchChip(r: PracticeResult.Match, controller: AppController) {
    val b = r.binding
    val apps = b.packages.mapNotNull { controller.appsMap[it] }
    val direct = b.mode == BindingMode.APP || apps.size == 1
    val accent = Color(b.accentColor)
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.inverseSurface)
            .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when {
            b.systemAction != null -> IconBadge(
                systemActionIcon(b.systemAction),
                container = accent.copy(alpha = 0.25f),
                tint = accent,
                size = 32.dp,
                shape = CircleShape
            )
            !b.shortcutUri.isNullOrBlank() -> {
                val shortcutApp = b.shortcutPackage?.let { controller.appsMap[it] }
                if (shortcutApp != null) {
                    AppDrawableIcon(shortcutApp.icon, 32, cacheKey = shortcutApp.packageName)
                } else {
                    IconBadge(Icons.Rounded.Shortcut, container = accent.copy(alpha = 0.25f), tint = accent, size = 32.dp, shape = CircleShape)
                }
            }
            direct && apps.isNotEmpty() -> AppDrawableIcon(apps.first().icon, 32, cacheKey = apps.first().packageName)
            else -> IconBadge(Icons.Rounded.Folder, container = accent.copy(alpha = 0.25f), tint = accent, size = 32.dp, shape = CircleShape)
        }
        Column {
            Text(
                when {
                    b.systemAction != null -> stringResource(systemActionLabelRes(b.systemAction))
                    !b.shortcutUri.isNullOrBlank() -> b.shortcutLabel ?: b.name
                    direct -> stringResource(
                        R.string.practice_opens_app,
                        apps.firstOrNull()?.label ?: stringResource(R.string.practice_fallback_app)
                    )
                    else -> stringResource(R.string.practice_opens_folder, b.name)
                },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                stringResource(R.string.practice_accuracy, (r.score * 100).toInt()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.7f)
            )
        }
    }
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
                                icon = Icons.Rounded.Shortcut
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
