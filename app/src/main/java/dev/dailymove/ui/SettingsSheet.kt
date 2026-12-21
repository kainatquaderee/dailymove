package dev.dailymove.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dailymove.data.SettingsStore
import dev.dailymove.ui.theme.DMPalette

private const val VERSION = "0.1.0"

/**
 * Bottom sheet with everything adjustable: the ad-block switch, a
 * keep-awake toggle for long sessions, a nuclear "clear site data" and an
 * about blurb.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: SettingsStore,
    blockedCount: Int,
    onDismiss: () -> Unit,
    onClearData: () -> Unit,
) {
    val state by settings.state.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text("Settings", style = MaterialTheme.typography.titleLarge)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Block ads and trackers")
                    Text(
                        if (state.adBlockEnabled) {
                            if (blockedCount > 0) "$blockedCount blocked this session"
                            else "On — nothing blocked yet"
                        } else {
                            "Off"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = DMPalette.Muted,
                    )
                }
                androidx.compose.material3.Switch(
                    checked = state.adBlockEnabled,
                    onCheckedChange = { checked ->
                        settings.update { it.copy(adBlockEnabled = checked) }
                    },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Keep screen on")
                    Text(
                        "While videos are playing",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DMPalette.Muted,
                    )
                }
                androidx.compose.material3.Switch(
                    checked = state.keepScreenOn,
                    onCheckedChange = { checked ->
                        settings.update { it.copy(keepScreenOn = checked) }
                    },
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Clear site data")
                    Text(
                        "Logs out and resets the site",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DMPalette.Muted,
                    )
                }
                Button(onClick = { confirmClear = true }) { Text("Clear") }
            }

            HorizontalDivider(Modifier.padding(vertical = 10.dp))

            Text(
                "Dailymove $VERSION — an unofficial, ad-free shell around " +
                    "dailymotion.com, not affiliated with Dailymotion. MIT licensed.",
                style = MaterialTheme.typography.bodyMedium,
                color = DMPalette.Muted,
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all site data?") },
            text = { Text("Cookies, cache, storage and your Dailymotion login are wiped.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClearData() }) {
                    Text("Clear", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text("Cancel", color = DMPalette.Muted)
                }
            },
        )
    }
}
