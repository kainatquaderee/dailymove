package dev.dailymove.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dailymove.data.SettingsStore
import dev.dailymove.ui.theme.DMPalette
import dev.dailymove.web.WebEngine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailymoveRoot(engine: WebEngine, settings: SettingsStore) {
    val state by settings.state.collectAsStateWithLifecycle()
    val progress by engine.progress.collectAsStateWithLifecycle()
    val loading by engine.loading.collectAsStateWithLifecycle()
    val canGoBack by engine.canGoBack.collectAsStateWithLifecycle()
    val canGoForward by engine.canGoForward.collectAsStateWithLifecycle()
    val blocked by engine.blocked.collectAsStateWithLifecycle()
    val fullscreen by engine.fullscreen.collectAsStateWithLifecycle()

    var showSettings by remember { mutableStateOf(false) }

    if (!state.disclaimerAccepted) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DMPalette.Background),
        ) {
            DisclaimerScreen(
                onAccept = { settings.update { it.copy(disclaimerAccepted = true) } },
            )
        }
        return
    }

    BackHandler(enabled = fullscreen || canGoBack) {
        when {
            fullscreen -> engine.closeFullscreen()
            else -> engine.back()
        }
    }

    val activity = LocalActivity.current
    DisposableEffect(activity, fullscreen) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (fullscreen) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (fullscreen && window != null) {
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DMPalette.Background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!fullscreen) {
                TopAppBar(
                    title = { Text("Dailymove") },
                    navigationIcon = {
                        IconButton(onClick = { engine.back() }, enabled = canGoBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        if (state.adBlockEnabled && blocked > 0) {
                            Icon(
                                Icons.Rounded.Shield,
                                contentDescription = "Blocked: $blocked",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                "$blocked",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(
                            onClick = { engine.forward() },
                            enabled = canGoForward,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Forward")
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Options")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = DMPalette.Surface,
                        titleContentColor = DMPalette.Text,
                    ),
                )
                if (loading) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0, 100) / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = DMPalette.Accent,
                        trackColor = Color.Transparent,
                    )
                }
            }

            AndroidView(
                factory = { ctx -> engine.view(ctx) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        }

        if (showSettings) {
            SettingsSheet(
                settings = settings,
                blockedCount = blocked,
                onDismiss = { showSettings = false },
                onClearData = { engine.clearSiteData() },
            )
        }
    }
}
