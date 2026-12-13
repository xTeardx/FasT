package com.fasttouch.app.ui.editor

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.fasttouch.app.R
import com.fasttouch.app.data.BindingMode
import com.fasttouch.app.data.FastTouchRepository
import com.fasttouch.app.data.GestureAccentPalette
import com.fasttouch.app.data.GestureBinding
import com.fasttouch.app.data.InstalledApp
import com.fasttouch.app.data.ShortcutProvider
import com.fasttouch.app.engine.GestureRecognizer
import com.fasttouch.app.engine.GestureTemplate
import com.fasttouch.app.engine.Point
import com.fasttouch.app.ui.Motion
import com.fasttouch.app.ui.Pill
import com.fasttouch.app.ui.SectionLabel
import com.fasttouch.app.ui.systemActionLabelRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_FOLDER_APPS = 8
private const val MIN_SAMPLE_LENGTH = 40f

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
    val placeholderText = when {
        isFolderSelection -> stringResource(R.string.editor_placeholder_folder)
        targetTab == EditorTargetTab.ACTIONS && selectedAction != null ->
            stringResource(systemActionLabelRes(selectedAction!!))
        targetTab == EditorTargetTab.SHORTCUTS && !shortcutLabel.isNullOrBlank() ->
            shortcutLabel!!
        targetTab == EditorTargetTab.APPS && selected.size == 1 ->
            appsMap[selected.first()]?.label ?: stringResource(R.string.editor_placeholder_app)
        else -> stringResource(R.string.editor_placeholder_app)
    }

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

                fullSpan("pad") {
                    GesturePadSection(
                        strokes = strokes,
                        hasSamples = samples.isNotEmpty(),
                        conflict = conflict,
                        onStrokesChange = { strokes = it },
                        onStrokeStart = { error = null },
                        onStrokeEnd = { checkConflict(strokes) },
                        onClear = {
                            strokes = emptyList()
                            conflict = null
                        }
                    )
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

                fullSpan("action-label") { SectionLabel(stringResource(R.string.editor_section_action)) }
                fullSpan("action") {
                    TargetTypeSelector(
                        targetTab = targetTab,
                        maxFolderApps = MAX_FOLDER_APPS,
                        onSelect = {
                            targetTab = it
                            error = null
                        }
                    )
                }

                fullSpan("name") {
                    GestureNameField(
                        name = name,
                        isFolderSelection = isFolderSelection,
                        placeholderText = placeholderText,
                        onNameChange = {
                            name = it
                            error = null
                        }
                    )
                }
                fullSpan("colors") {
                    AccentColorRow(accent = accent, onSelect = { accent = it })
                }

                fullSpan("selected") {
                    SelectedFolderAppsStrip(
                        visible = isFolderSelection,
                        selected = selected,
                        maxFolderApps = MAX_FOLDER_APPS,
                        appsMap = appsMap,
                        onToggleApp = ::toggleApp
                    )
                }

                when (targetTab) {
                    EditorTargetTab.APPS -> appsPickerItems(
                        query = query,
                        onQueryChange = { query = it },
                        filteredApps = filteredApps,
                        selected = selected,
                        onToggleApp = ::toggleApp
                    )

                    EditorTargetTab.SHORTCUTS -> shortcutsPickerItems(
                        query = query,
                        onQueryChange = { query = it },
                        shortcutUri = shortcutUri,
                        shortcutLabel = shortcutLabel,
                        shortcutPackage = shortcutPackage,
                        filteredShortcuts = filteredShortcuts,
                        onPickProvider = { sp ->
                            pendingShortcutProvider = sp
                            val intent = Intent(Intent.ACTION_CREATE_SHORTCUT).apply {
                                component = ComponentName(sp.packageName, sp.activityName)
                            }
                            shortcutLauncher.launch(intent)
                        }
                    )

                    EditorTargetTab.ACTIONS -> systemActionsPickerItems(
                        selectedAction = selectedAction,
                        onSelectAction = {
                            selectedAction = it
                            error = null
                        }
                    )
                }

                fullSpan("bottom") { Spacer(Modifier.navigationBarsPadding()) }
            }
        }
    }
}
