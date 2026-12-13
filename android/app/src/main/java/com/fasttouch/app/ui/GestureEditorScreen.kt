package com.fasttouch.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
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
import com.fasttouch.app.data.GestureAccentPalette
import com.fasttouch.app.data.GestureBinding
import com.fasttouch.app.data.InstalledApp
import com.fasttouch.app.engine.GestureRecognizer
import com.fasttouch.app.engine.GestureTemplate
import com.fasttouch.app.engine.Point

private const val MAX_FOLDER_APPS = 8
private const val MIN_SAMPLE_LENGTH = 40f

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

    var name by remember { mutableStateOf(initial?.name ?: "") }
    var mode by remember { mutableStateOf(initial?.mode ?: BindingMode.APP) }
    var accent by remember {
        mutableStateOf(initial?.accentColor ?: GestureAccentPalette[existing.size % GestureAccentPalette.size])
    }
    var selected by remember { mutableStateOf(initial?.packages ?: emptyList()) }
    var samples by remember { mutableStateOf(initial?.samples ?: emptyList()) }
    var strokes by remember { mutableStateOf<List<List<Point>>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var conflict by remember { mutableStateOf<String?>(null) }

    val appsMap = remember(installedApps) { installedApps.associateBy { it.packageName } }
    val filtered = remember(installedApps, query) {
        if (query.isBlank()) installedApps
        else installedApps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }

    fun checkConflict(candidate: List<List<Point>>) {
        val others = existing.filter { it.id != initial?.id }
        val templates = others.map { GestureTemplate(it.id, it.name, it.samples) }
        val r = GestureRecognizer.recognizeGesture(candidate, templates, sensitivity)
        conflict = r?.let { res -> others.firstOrNull { it.id == res.templateId }?.name }
    }

    fun toggleApp(pkg: String) {
        error = null
        selected = if (mode == BindingMode.APP) {
            listOf(pkg)
        } else if (pkg in selected) {
            selected - pkg
        } else if (selected.size < MAX_FOLDER_APPS) {
            selected + pkg
        } else selected
    }

    fun save() {
        val allSamples = samples.toMutableList()
        if (GestureRecognizer.computeTotalLength(strokes) >= MIN_SAMPLE_LENGTH) allSamples.add(strokes)
        val pkgs = if (mode == BindingMode.APP) selected.take(1) else selected
        val finalName = name.trim().ifEmpty {
            if (mode == BindingMode.APP) pkgs.firstOrNull()?.let { appsMap[it]?.label } ?: "" else ""
        }
        error = when {
            allSamples.isEmpty() -> context.getString(R.string.editor_err_draw)
            pkgs.isEmpty() -> context.getString(
                if (mode == BindingMode.APP) R.string.editor_err_pick_app else R.string.editor_err_pick_folder
            )
            mode == BindingMode.FOLDER && pkgs.size < 2 -> context.getString(R.string.editor_err_folder_min)
            finalName.isEmpty() -> context.getString(R.string.editor_err_folder_name)
            else -> null
        }
        if (error != null) return
        onSave(
            GestureBinding(
                id = initial?.id ?: "gesture-${System.currentTimeMillis()}",
                name = finalName,
                label = finalName.take(2).uppercase(),
                accentColor = accent,
                samples = allSamples,
                packages = pkgs,
                mode = mode
            )
        )
    }

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
        ) {
            // Top bar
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
                                .height(230.dp)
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

                // ---- Action
                fullSpan("action-label") { SectionLabel(stringResource(R.string.editor_section_action)) }
                fullSpan("action") {
                    Column {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = mode == BindingMode.APP,
                                onClick = {
                                    mode = BindingMode.APP
                                    selected = selected.take(1)
                                    error = null
                                },
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                icon = { Icon(Icons.Rounded.Apps, null, modifier = Modifier.size(18.dp)) },
                                label = { Text(stringResource(R.string.editor_mode_app)) }
                            )
                            SegmentedButton(
                                selected = mode == BindingMode.FOLDER,
                                onClick = {
                                    mode = BindingMode.FOLDER
                                    error = null
                                },
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                icon = { Icon(Icons.Rounded.Folder, null, modifier = Modifier.size(18.dp)) },
                                label = { Text(stringResource(R.string.editor_mode_folder)) }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        AnimatedContent(targetState = mode, label = "mode-hint") { m ->
                            Text(
                                if (m == BindingMode.APP) {
                                    stringResource(R.string.editor_hint_app)
                                } else {
                                    stringResource(R.string.editor_hint_folder, MAX_FOLDER_APPS)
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
                                    if (mode == BindingMode.APP) R.string.editor_name_optional
                                    else R.string.editor_name_folder
                                )
                            )
                        },
                        placeholder = {
                            Text(
                                if (mode == BindingMode.APP) {
                                    selected.firstOrNull()?.let { appsMap[it]?.label }
                                        ?: stringResource(R.string.editor_placeholder_app)
                                } else {
                                    stringResource(R.string.editor_placeholder_folder)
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

                // ---- Selected strip (folder)
                fullSpan("selected") {
                    AnimatedVisibility(
                        visible = mode == BindingMode.FOLDER && selected.isNotEmpty(),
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

                items(filtered, key = { it.packageName }) { app ->
                    AppPickerCell(
                        app = app,
                        selected = app.packageName in selected,
                        order = if (mode == BindingMode.FOLDER) selected.indexOf(app.packageName) + 1 else 0,
                        onClick = { toggleApp(app.packageName) }
                    )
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
