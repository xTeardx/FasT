package com.fasttouch.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.fasttouch.app.data.FastTouchRepository
import com.fasttouch.app.data.FastTouchSettings
import com.fasttouch.app.data.GestureBinding
import com.fasttouch.app.data.InstalledApp
import com.fasttouch.app.overlay.FastTouchAccessibilityService
import com.fasttouch.app.overlay.FastTouchOverlayService
import com.fasttouch.app.overlay.FastTouchTileService
import com.fasttouch.app.ui.DashboardScreen
import com.fasttouch.app.ui.FastTouchTheme
import com.fasttouch.app.ui.GesturesScreen
import com.fasttouch.app.ui.Motion
import com.fasttouch.app.ui.SettingsScreen
import com.fasttouch.app.ui.bouncyClickable
import com.fasttouch.app.ui.editor.GestureEditorScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FastTouchTheme {
                FastTouchRoot()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        FastTouchOverlayService.setAppInForeground(this, true)
    }

    override fun onPause() {
        FastTouchOverlayService.setAppInForeground(this, false)
        super.onPause()
    }
}

enum class MainTab(@StringRes val titleRes: Int, val icon: ImageVector) {
    DASHBOARD(R.string.tab_dashboard, Icons.Rounded.Home),
    GESTURES(R.string.tab_gestures, Icons.Rounded.AutoAwesome),
    SETTINGS(R.string.tab_settings, Icons.Rounded.Tune)
}

data class PermissionState(
    val overlay: Boolean,
    val accessibility: Boolean,
    val notifications: Boolean
)

@Stable
class AppController(private val context: Context) {
    private val initialApps = FastTouchRepository.peekCachedApps()
    var installedApps by mutableStateOf(initialApps ?: emptyList())
        private set
    var appsMap by mutableStateOf(initialApps?.associateBy { it.packageName } ?: emptyMap())
        private set
    var settings by mutableStateOf(FastTouchRepository.loadSettings(context))
        private set
    var gestures by mutableStateOf(
        if (initialApps != null) FastTouchRepository.loadGestures(context, initialApps) else emptyList()
    )
        private set
    var loaded by mutableStateOf(initialApps != null)
        private set
    var permissions by mutableStateOf(readPermissions())
        private set

    suspend fun load() {
        val apps = withContext(Dispatchers.IO) { FastTouchRepository.loadInstalledApps(context, forceRefresh = true) }
        installedApps = apps
        appsMap = apps.associateBy { it.packageName }
        gestures = FastTouchRepository.loadGestures(context, apps)
        loaded = true
    }

    fun readPermissions(): PermissionState = PermissionState(
        overlay = Settings.canDrawOverlays(context),
        accessibility = FastTouchAccessibilityService.isEnabled(context),
        notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    )

    fun refreshPermissions() {
        permissions = readPermissions()
        FastTouchOverlayService.syncServiceState(context)
    }

    fun updateSettings(next: FastTouchSettings) {
        settings = next
        FastTouchRepository.saveSettings(context, next)
        FastTouchOverlayService.syncServiceState(context)
        FastTouchTileService.requestUpdate(context)
    }

    fun updateGestures(next: List<GestureBinding>) {
        gestures = next
        FastTouchRepository.saveGestures(context, next)
    }

    fun upsertGesture(g: GestureBinding) {
        val exists = gestures.any { it.id == g.id }
        updateGestures(if (exists) gestures.map { if (it.id == g.id) g else it } else gestures + g)
    }

    fun resetGestures() = updateGestures(FastTouchRepository.createDefaultGestures(context, installedApps))

    fun openOverlaySettings() {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun openAppSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun openAccessibilitySettings() {
        context.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

@Composable
fun FastTouchRoot() {
    val context = LocalContext.current
    val controller = remember { AppController(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var tab by remember { mutableStateOf(MainTab.DASHBOARD) }
    var editing by remember { mutableStateOf<GestureBinding?>(null) }
    var creating by remember { mutableStateOf(false) }
    val editorOpen = creating || editing != null

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { controller.refreshPermissions() }

    LaunchedEffect(Unit) {
        controller.load()
        if (!controller.permissions.notifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        controller.refreshPermissions()
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) controller.refreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = !editorOpen && tab != MainTab.DASHBOARD) { tab = MainTab.DASHBOARD }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
        if (!controller.loaded) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        } else {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (fadeIn(tween(220, delayMillis = 60)) +
                        slideInHorizontally(Motion.offsetSpring) { it / 10 * dir } +
                        scaleIn(Motion.spatial(), initialScale = 0.97f)) togetherWith
                        (fadeOut(tween(120)) + slideOutHorizontally(Motion.offsetSpring) { -it / 14 * dir })
                },
                label = "tabs",
                modifier = Modifier.fillMaxSize()
            ) { current ->
                when (current) {
                    MainTab.DASHBOARD -> DashboardScreen(
                        controller = controller,
                        onOpenGestures = { tab = MainTab.GESTURES },
                        onOpenSettings = { tab = MainTab.SETTINGS },
                        onEditGesture = { editing = it }
                    )

                    MainTab.GESTURES -> GesturesScreen(
                        controller = controller,
                        onCreate = { creating = true },
                        onEdit = { editing = it },
                        onDelete = { g ->
                            val before = controller.gestures
                            controller.updateGestures(before.filterNot { it.id == g.id })
                            scope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                val res = snackbar.showSnackbar(
                                    message = context.getString(R.string.snack_deleted, g.name),
                                    actionLabel = context.getString(R.string.snack_undo),
                                    withDismissAction = false,
                                    duration = SnackbarDuration.Short
                                )
                                if (res == SnackbarResult.ActionPerformed) controller.updateGestures(before)
                            }
                        }
                    )

                    MainTab.SETTINGS -> SettingsScreen(controller = controller)
                }
            }

            FloatingNavBar(
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp)
            )
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 92.dp)
        )

        AnimatedVisibility(
            visible = editorOpen,
            enter = slideInVertically(Motion.offsetSpring) { it / 3 } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(220)) { it / 4 } + fadeOut(tween(180))
        ) {
            // Keep the last edited target during the exit animation.
            val target = remember { mutableStateOf<GestureBinding?>(null) }
            if (editorOpen) target.value = editing
            GestureEditorScreen(
                initial = target.value,
                installedApps = controller.installedApps,
                existing = controller.gestures,
                sensitivity = controller.settings.sensitivity,
                onSave = { saved ->
                    controller.upsertGesture(saved)
                    creating = false
                    editing = null
                    scope.launch { snackbar.showSnackbar(context.getString(R.string.snack_saved, saved.name)) }
                },
                onCancel = {
                    creating = false
                    editing = null
                }
            )
        }
    }
    }
}

@Composable
private fun FloatingNavBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp
    ) {
        Row(
            modifier = Modifier.padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MainTab.entries.forEach { t ->
                val isSel = t == selected
                val bg by animateColorAsState(
                    if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                    animationSpec = Motion.effects(),
                    label = "nav-bg"
                )
                val fg by animateColorAsState(
                    if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = Motion.effects(),
                    label = "nav-fg"
                )
                val title = stringResource(t.titleRes)
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .bouncyClickable(pressedScale = 0.9f) { onSelect(t) }
                        .background(bg)
                        .animateContentSize(Motion.spatial())
                        .height(52.dp)
                        .padding(horizontal = if (isSel) 20.dp else 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(t.icon, contentDescription = title, tint = fg, modifier = Modifier.size(22.dp))
                    if (isSel) {
                        Spacer(Modifier.width(8.dp))
                        Text(title, color = fg, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
