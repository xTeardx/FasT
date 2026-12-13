package com.fasttouch.app.ui.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Shortcut
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fasttouch.app.R
import com.fasttouch.app.data.InstalledApp
import com.fasttouch.app.data.ShortcutProvider
import com.fasttouch.app.data.SystemAction
import com.fasttouch.app.ui.AppDrawableIcon
import com.fasttouch.app.ui.ExpressiveCard
import com.fasttouch.app.ui.IconBadge
import com.fasttouch.app.ui.Motion
import com.fasttouch.app.ui.Pill
import com.fasttouch.app.ui.SectionLabel
import com.fasttouch.app.ui.bouncyClickable
import com.fasttouch.app.ui.systemActionIcon
import com.fasttouch.app.ui.systemActionLabelRes

internal enum class EditorTargetTab { APPS, SHORTCUTS, ACTIONS }

internal fun LazyGridScope.fullSpan(
    key: String,
    content: @Composable () -> Unit
) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TargetTypeSelector(
    targetTab: EditorTargetTab,
    maxFolderApps: Int,
    onSelect: (EditorTargetTab) -> Unit
) {
    Column {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = targetTab == EditorTargetTab.APPS,
                onClick = { onSelect(EditorTargetTab.APPS) },
                shape = SegmentedButtonDefaults.itemShape(0, 3),
                icon = { Icon(Icons.Rounded.Apps, null, modifier = Modifier.size(16.dp)) },
                label = { Text(stringResource(R.string.editor_tab_apps), maxLines = 1) }
            )
            SegmentedButton(
                selected = targetTab == EditorTargetTab.SHORTCUTS,
                onClick = { onSelect(EditorTargetTab.SHORTCUTS) },
                shape = SegmentedButtonDefaults.itemShape(1, 3),
                icon = { Icon(Icons.AutoMirrored.Rounded.Shortcut, null, modifier = Modifier.size(16.dp)) },
                label = { Text(stringResource(R.string.editor_tab_shortcuts), maxLines = 1) }
            )
            SegmentedButton(
                selected = targetTab == EditorTargetTab.ACTIONS,
                onClick = { onSelect(EditorTargetTab.ACTIONS) },
                shape = SegmentedButtonDefaults.itemShape(2, 3),
                icon = { Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(16.dp)) },
                label = { Text(stringResource(R.string.editor_tab_actions), maxLines = 1) }
            )
        }
        Spacer(Modifier.height(8.dp))
        AnimatedContent(targetState = targetTab, label = "tab-hint") { t ->
            Text(
                when (t) {
                    EditorTargetTab.APPS -> stringResource(R.string.editor_hint_auto_apps, maxFolderApps)
                    EditorTargetTab.SHORTCUTS -> stringResource(R.string.editor_hint_shortcuts)
                    EditorTargetTab.ACTIONS -> stringResource(R.string.editor_hint_actions)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
    }
}

@Composable
internal fun SelectedFolderAppsStrip(
    visible: Boolean,
    selected: List<String>,
    maxFolderApps: Int,
    appsMap: Map<String, InstalledApp>,
    onToggleApp: (String) -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(Motion.spatial()) + fadeIn(),
        exit = shrinkVertically(Motion.spatial()) + fadeOut()
    ) {
        Column {
            SectionLabel(stringResource(R.string.editor_in_folder, selected.size, maxFolderApps))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
            ) {
                itemsIndexed(selected, key = { _, p -> p }) { _, pkg ->
                    val app = appsMap[pkg] ?: return@itemsIndexed
                    Box(
                        modifier = Modifier
                            .animateItem()
                            .bouncyClickable(pressedScale = 0.85f) { onToggleApp(pkg) }
                    ) {
                        AppDrawableIcon(app.icon, 46, cacheKey = pkg)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 4.dp, y = (-4).dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.inverseSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                null,
                                tint = MaterialTheme.colorScheme.inverseOnSurface,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun LazyGridScope.appsPickerItems(
    query: String,
    onQueryChange: (String) -> Unit,
    filteredApps: List<InstalledApp>,
    selected: List<String>,
    onToggleApp: (String) -> Unit
) {
    fullSpan("search") {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            placeholder = { Text(stringResource(R.string.editor_search_app)) },
            singleLine = true,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
        )
    }
    items(filteredApps, key = { it.packageName }) { app ->
        AppPickerCell(
            app = app,
            selected = app.packageName in selected,
            order = if (selected.size >= 2) selected.indexOf(app.packageName) + 1 else 0,
            onClick = { onToggleApp(app.packageName) }
        )
    }
}

internal fun LazyGridScope.shortcutsPickerItems(
    query: String,
    onQueryChange: (String) -> Unit,
    shortcutUri: String?,
    shortcutLabel: String?,
    shortcutPackage: String?,
    filteredShortcuts: List<ShortcutProvider>,
    onPickProvider: (ShortcutProvider) -> Unit
) {
    if (!shortcutUri.isNullOrBlank()) {
        fullSpan("picked-shortcut") {
            Pill(
                text = stringResource(R.string.editor_shortcut_selected, shortcutLabel ?: ""),
                container = MaterialTheme.colorScheme.primaryContainer,
                content = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = Icons.Rounded.Check
            )
        }
    }
    fullSpan("search-shortcuts") {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            placeholder = { Text(stringResource(R.string.editor_search_app)) },
            singleLine = true,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
        )
    }
    if (filteredShortcuts.isEmpty()) {
        fullSpan("no-shortcuts") {
            Text(
                stringResource(R.string.editor_shortcut_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }
    } else {
        items(
            filteredShortcuts,
            key = { "${it.packageName}/${it.activityName}" },
            span = { GridItemSpan(maxLineSpan) }
        ) { sp ->
            val isPicked = shortcutPackage == sp.packageName && !shortcutUri.isNullOrBlank()
            ExpressiveCard(
                shape = RoundedCornerShape(22.dp),
                color = if (isPicked) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerLow,
                onClick = { onPickProvider(sp) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AppDrawableIcon(sp.icon, 40, cacheKey = "sc_${sp.packageName}_${sp.activityName}")
                    Column(modifier = Modifier.weight(1f)) {
                        Text(sp.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${sp.appLabel} · ${stringResource(R.string.editor_shortcut_tap_hint)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isPicked) {
                        Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

internal fun LazyGridScope.systemActionsPickerItems(
    selectedAction: SystemAction?,
    onSelectAction: (SystemAction) -> Unit
) {
    items(
        SystemAction.entries,
        key = { it.id },
        span = { GridItemSpan(2) }
    ) { action ->
        val isSel = selectedAction == action
        val bg by animateColorAsState(
            if (isSel) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLow,
            Motion.effects(),
            label = "act-bg"
        )
        val fg = if (isSel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
        ExpressiveCard(
            shape = RoundedCornerShape(24.dp),
            color = bg,
            onClick = { onSelectAction(action) }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconBadge(
                    icon = systemActionIcon(action),
                    tint = fg,
                    container = fg.copy(alpha = 0.10f),
                    size = 36.dp,
                    shape = CircleShape
                )
                Text(
                    stringResource(systemActionLabelRes(action)),
                    style = MaterialTheme.typography.titleSmall,
                    color = fg,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AppPickerCell(
    app: InstalledApp,
    selected: Boolean,
    order: Int,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        Motion.effects(),
        label = "cell-bg"
    )
    val iconScale by animateFloatAsState(if (selected) 0.88f else 1f, Motion.bouncy(), label = "cell-icon")
    Box {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(if (selected) 28.dp else 20.dp))
                .bouncyClickable(pressedScale = 0.92f, onClick = onClick)
                .background(bg)
                .padding(vertical = 12.dp, horizontal = 6.dp)
        ) {
            Box(modifier = Modifier.graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            }) {
                AppDrawableIcon(app.icon, 44, cacheKey = app.packageName)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                app.label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            )
        }
        AnimatedVisibility(
            visible = selected,
            enter = scaleIn(Motion.bouncy()) + fadeIn(),
            exit = scaleOut() + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                if (order > 0) {
                    Text("$order", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}
