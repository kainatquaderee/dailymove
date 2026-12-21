package dev.dailymove.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.dailymove.ui.theme.DMPalette

/**
 * First-run gate: explains what the app is (a shell around the real
 * dailymotion.com), that it is unofficial, and that ads and trackers are
 * blocked. Shown once; the acceptance flag lives in SharedPreferences.
 */
@Composable
fun DisclaimerScreen(onAccept: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Rounded.Shield,
            contentDescription = null,
            tint = DMPalette.Accent,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Dailymove",
            style = MaterialTheme.typography.titleLarge,
            color = DMPalette.Text,
        )
        Spacer(Modifier.height(20.dp))
        Text(
            "Unofficial viewer for dailymotion.com. This app is an independent " +
                "shell around the Dailymotion website and is not affiliated with " +
                "or endorsed by Dailymotion. All videos and their rights belong " +
                "to their owners.\n\n" +
                "Ads and trackers are blocked before they reach your device.",
            style = MaterialTheme.typography.bodyMedium,
            color = DMPalette.Muted,
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(28.dp))
        Button(onClick = onAccept) {
            Text("Got it")
        }
    }
}
