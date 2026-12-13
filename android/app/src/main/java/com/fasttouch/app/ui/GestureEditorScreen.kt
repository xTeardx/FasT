package com.fasttouch.app.ui

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shortcut
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fasttouch.app.R
import com.fasttouch.app.data.BindingMode
import com.fasttouch.app.data.FastTouchRepository
import com.fasttouch.app.data.GestureAccentPalette
import com.fasttouch.app.data.GestureBinding
import com.fasttouch.app.data.InstalledApp
import com.fasttouch.app.data.ShortcutProvider
import com.fasttouch.app.data.SystemAction
import com.fasttouch.app.engine.GestureRecognizer
import com.fasttouch.app.engine.GestureTemplate
import com.fasttouch.app.engine.Point
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_FOLDER_APPS = 8
private const val MIN_SAMPLE_LENGTH = 40f

private enum class EditorTargetTab { APPS, SHORTCUTS, ACTIONS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GestureEditorScreen(
    initial: GestureBinding?,
    installedApps: List<InstalledApp>,
    existing: List<GestureBinding>,
    sensitivity: Float,
    onSave: (GestureBinding) -> Unit,
    onCancel: () -> Unit
) {
    BackHandler(onBack = onCancel)
    val context = LocalContext.current

    var targetTab by remember {
        mutableStateOf(
            when {
                initial?.systemAction != null -> EditorTargetTab.ACTIONS
                !initial?.shortcutUri.isNullOrBlank() -> EditorTargetTab.SHORTCUTS
                else -> EditorTargetTab.APPS
            }
        )
    }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var accent by remember {
        mutableStateOf(initial?.accentColor ?: GestureAccentPalette[existing.size % GestureAccentPalette.size])
    }
    var selected by remember { mutableStateOf(initial?.packages ?: emptyList()) }
    var selectedAction by remember { mutableStateOf(initial?.systemAction) }
    var shortcutUri by remember { mutableStateOf(initial?.shortcutUri) }
    var shortcutLabel by remember { mutableStateOf(initial?.shortcutLabel) }
    var shortcutPackage by remember { mutableStateOf(initial?.shortcutPackage) }

    var samples by remember { mutableStateOf(initial?.samples ?: emptyList()) }
    var strokes by remember { mutableStateOf<List<List<Point>>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var conflict by remember { mutableStateOf<String?>(null) }
    var pendingShortcutProvider by remember { mutableStateOf<ShortcutProvider?>(null) }

    var shortcutProviders by remember { mutableStateOf<List<ShortcutProvider>>(emptyList()) }
    LaunchedEffect(Unit) {
        shortcutProviders = withContext(Dispatchers.IO) {
            FastTouchRepository.loadShortcutProviders(context)
        }
    }

    @Suppress("DEPRECATION")
    val shortcutLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val provider = pendingShortcutProvider
        pendingShortcutProvider = null
        if (res.resultCode == Activity.RESULT_OK) {
            val data = res.data
            val launchIntent: Intent? = data?.getParcelableExtra(Intent.EXTRA_SHORTCUT_INTENT)
            val label = data?.getStringExtra(Intent.EXTRA_SHORTCUT_NAME)?.takeIf { it.isNotBlank() }
                ?: provider?.label
            if (launchIntent != null) {
                shortcutUri = launchIntent.toUri(Intent.URI_INTENT_SCHEME)
                shortcutLabel = label
                shortcutPackage = provider?.packageName
                if (name.isBlank() && !label.isNullOrBlank()) {
                    name = label
                }
                error = null
            }
        }
    }

    val appsMap = remember(installedApps) { installedApps.associateBy { it.packageName } }
    val filteredApps = remember(installedApps, query) {
        if (query.isBlank()) installedApps
        else installedApps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }
    val filteredShortcuts = remember(shortcutProviders, query) {
        val q = query.trim()
        if (q.isEmpty()) shortcutProviders
        else shortcutProviders.filter {
            it.label.contains(q, ignoreCase = true) || it.appLabel.contains(q, ignoreCase = true)
        }
    }

    fun checkConflict(candidate: List<List<Point>>) {
        val others = existing.filter { it.id != initial?.id }
        val templates = others.map { GestureTemplate(it.id, it.name, it.samples) }
        val r = GestureRecognizer.recognizeGesture(candidate, templates, sensitivity)
        conflict = r?.let { res -> others.firstOrNull { it.id == res.templateId }?.name }
    }

    fun toggleApp(pkg: String) {
        error = null
        selected = if (pkg in selected) {
            selected - pkg
        } else if (selected.size < MAX_FOLDER_APPS) {
            selected + pkg
        } else selected
    }

    fun save() {
        val allSamples = samples.toMutableList()
        if (GestureRecognizer.computeTotalLength(strokes) >= MIN_SAMPLE_LENGTH) allSamples.add(strokes)
        if (allSamples.isEmpty()) {
            error = context.getString(R.string.editor_err_draw)
            return
        }

        when (targetTab) {
            EditorTargetTab.APPS -> {
                if (selected.isEmpty()) {
                    error = context.getString(R.string.editor_err_pick_app)
                    return
                }
                val autoMode = if (selected.size == 1) BindingMode.APP else BindingMode.FOLDER
                val finalName = name.trim().ifEmpty {
                    if (autoMode == BindingMode.APP) appsMap[selected.first()]?.label ?: "" else ""
                }
                if (finalName.isEmpty()) {
                    error = context.getString(R.string.editor_err_folder_name)
                    return
                }
                onSave(
                    GestureBinding(
                        id = initial?.id ?: "gesture-${System.currentTimeMillis()}",
                        name = finalName,
                        label = finalName.take(2).uppercase(),
                        accentColor = accent,
                        samples = allSamples,
                        packages = selected,
                        mode = autoMode
                    )
                )
            }

            EditorTargetTab.SHORTCUTS -> {
                val uri = shortcutUri
                if (uri.isNullOrBlank()) {
                    error = context.getString(R.string.editor_err_pick_shortcut)
                    return
                }
                val finalName = name.trim().ifEmpty { shortcutLabel ?: "" }
                if (finalName.isEmpty()) {
                    error = context.getString(R.string.editor_err_pick_shortcut)
                    return
                }
                onSave(
                    GestureBinding(
                        id = initial?.id ?: "gesture-${System.currentTimeMillis()}",
                        name = finalName,
                        label = finalName.take(2).uppercase(),
                        accentColor = accent,
                        samples = allSamples,
                        packages = emptyList(),
                        mode = BindingMode.APP,
                        shortcutUri = uri,
                        shortcutLabel = shortcutLabel ?: finalName,
                        shortcutPackage = shortcutPackage
                    )
                )
            }

            EditorTargetTab.ACTIONS -> {
                val action = selectedAction
                if (action == null) {
                    error = context.getString(R.string.editor_err_pick_action)
                    return
                }
                val finalName = name.trim().ifEmpty { context.getString(systemActionLabelRes(action)) }
                onSave(
                    GestureBinding(
                        id = initial?.id ?: "gesture-${System.currentTimeMillis()}",
                        name = finalName,
                        label = finalName.take(2).uppercase(),
                        accentColor = accent,
                        samples = allSamples,
                        packages = emptyList(),
                        mode = BindingMode.APP,
                        systemAction = action
                    )
                )
            }
        }
    }

    val isFolderSelection = targetTab == EditorTargetTab.APPS && selected.size >= 2

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCancel) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
                Text(
                    stringResource(if (initial == null) R.string.editor_title_new else R.string.editor_title_edit),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp)
                )
                Button(onClick = ::save, shape = CircleShape, modifier = Modifier.padding(end = 8.dp)) {
                    Icon(Icons.Rounded.Check, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_save))
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                fullSpan("error") {
                    AnimatedVisibility(
                        visible = error != null,
                        enter = expandVertically(Motion.spatial()) + fadeIn(),
                        exit = shrinkVertically(Motion.spatial()) + fadeOut()
                    ) {
                        Pill(
                            text = error ?: "",
                            container = MaterialTheme.colorScheme.errorContainer,
                            content = MaterialTheme.colorScheme.onErrorContainer,
                            icon = Icons.Rounded.ErrorOutline,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }

                // ---- Drawing
                fullSpan("pad") {
                    Column {
                        DrawingPad(
                            strokes = strokes,
                            onStrokesChange = { strokes = it },
                            onStrokeStart = { error = null },
                            onStrokeEnd = { checkConflict(strokes) },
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
                                        Icons.Rounded.Draw, null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        stringResource(
                                            if (samples.isEmpty()) R.string.editor_pad_empty
                                            else R.string.editor_pad_more
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                FilledTonalIconButton(
                                    onClick = {
                                        strokes = emptyList()
                                        conflict = null
                                    },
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

                fullSpan("samples") {
                    SamplesRow(
                        samples = samples,
                        accent = Color(accent),
                        canAdd = GestureRecognizer.computeTotalLength(strokes) >= MIN_SAMPLE_LENGTH,
                        onAdd = {
                            samples = samples + listOf(strokes)
                            strokes = emptyList()
                            conflict = null
                        },
                        onRemove = { idx -> samples = samples.filterIndexed { i, _ -> i != idx } }
                    )
                }

                // ---- Target type (Apps / Shortcuts / Actions)
                fullSpan("action-label") { SectionLabel(stringResource(R.string.editor_section_action)) }
                fullSpan("action") {
                    Column {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = targetTab == EditorTargetTab.APPS,
                                onClick = {
                                    targetTab = EditorTargetTab.APPS
                                    error = null
                                },
                                shape = SegmentedButtonDefaults.itemShape(0, 3),
                                icon = { Icon(Icons.Rounded.Apps, null, modifier = Modifier.size(16.dp)) },
                                label = { Text(stringResource(R.string.editor_tab_apps), maxLines = 1) }
                            )
                            SegmentedButton(
                                selected = targetTab == EditorTargetTab.SHORTCUTS,
                                onClick = {
                                    targetTab = EditorTargetTab.SHORTCUTS
                                    error = null
                                },
                                shape = SegmentedButtonDefaults.itemShape(1, 3),
                                icon = { Icon(Icons.Rounded.Shortcut, null, modifier = Modifier.size(16.dp)) },
                                label = { Text(stringResource(R.string.editor_tab_shortcuts), maxLines = 1) }
                            )
                            SegmentedButton(
                                selected = targetTab == EditorTargetTab.ACTIONS,
                                onClick = {
                                    targetTab = EditorTargetTab.ACTIONS
                                    error = null
                                },
                                shape = SegmentedButtonDefaults.itemShape(2, 3),
                                icon = { Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(16.dp)) },
                                label = { Text(stringResource(R.string.editor_tab_actions), maxLines = 1) }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        AnimatedContent(targetState = targetTab, label = "tab-hint") { t ->
                            Text(
                                when (t) {
                                    EditorTargetTab.APPS -> stringResource(R.string.editor_hint_auto_apps, MAX_FOLDER_APPS)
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

                // ---- Name + color
                fullSpan("name") {
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            error = null
                        },
                        label = {
                            Text(
                                stringResource(
                                    if (isFolderSelection) R.string.editor_name_folder
                                    else R.string.editor_name_optional
                                )
                            )
                        },
                        placeholder = {
                            Text(
                                when {
                                    isFolderSelection -> stringResource(R.string.editor_placeholder_folder)
                                    targetTab == EditorTargetTab.ACTIONS && selectedAction != null ->
                                        stringResource(systemActionLabelRes(selectedAction!!))
                                    targetTab == EditorTargetTab.SHORTCUTS && !shortcutLabel.isNullOrBlank() ->
                                        shortcutLabel!!
                                    targetTab == EditorTargetTab.APPS && selected.size == 1 ->
                                        appsMap[selected.first()]?.label ?: stringResource(R.string.editor_placeholder_app)
                                    else -> stringResource(R.string.editor_placeholder_app)
                                }
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    )
                }
                fullSpan("colors") {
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
                                    .bouncyClickable(pressedScale = 0.85f) { accent = c },
                                contentAlignment = Alignment.Center
                            ) {
                                if (sel) Icon(Icons.Rounded.Check, null, tint = Color.Black.copy(alpha = 0.75f), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // ---- Selected strip (auto folder when 2+ apps picked)
                fullSpan("selected") {
                    AnimatedVisibility(
                        visible = isFolderSelection,
                        enter = expandVertically(Motion.spatial()) + fadeIn(),
                        exit = shrinkVertically(Motion.spatial()) + fadeOut()
                    ) {
                        Column {
                            SectionLabel(stringResource(R.string.editor_in_folder, selected.size, MAX_FOLDER_APPS))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                            ) {
                                itemsIndexed(selected, key = { _, p -> p }) { _, pkg ->
                                    val app = appsMap[pkg] ?: return@itemsIndexed
                                    Box(
                                        modifier = Modifier
                                            .animateItem()
                                            .bouncyClickable(pressedScale = 0.85f) { toggleApp(pkg) }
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
                                            Icon(Icons.Rounded.Close, null, tint = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.size(12.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                when (targetTab) {
                    EditorTargetTab.APPS -> {
                        fullSpan("search") {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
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
                                onClick = { toggleApp(app.packageName) }
                            )
                        }
                    }

                    EditorTargetTab.SHORTCUTS -> {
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
                                onValueChange = { query = it },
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
                                    onClick = {
                                        pendingShortcutProvider = sp
                                        val intent = Intent(Intent.ACTION_CREATE_SHORTCUT).apply {
                                            component = ComponentName(sp.packageName, sp.activityName)
                                        }
                                        shortcutLauncher.launch(intent)
                                    }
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

                    EditorTargetTab.ACTIONS -> {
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
                                onClick = {
                                    selectedAction = action
                                    error = null
                                }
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
                }

                fullSpan("bottom") { Spacer(Modifier.navigationBarsPadding()) }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.fullSpan(
    key: String,
    content: @Composable () -> Unit
) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
}

@Composable
private fun SamplesRow(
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
