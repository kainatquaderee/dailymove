package dev.dailymove

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import dev.dailymove.core.Urls
import dev.dailymove.ui.DailymoveRoot
import dev.dailymove.ui.theme.DailymoveTheme
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val app: DailymoveApp get() = application as DailymoveApp

    /** System document picker for file inputs on the page (video uploads, …). */
    private val fileLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        app.engine.onFilePromptResult(result.resultCode == RESULT_OK, result.data)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        app.engine.openExternal = { url ->
            runCatching {
                startActivity(
                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
        app.engine.filePicker = { intent -> fileLauncher.launch(intent) }

        handleIntent(intent)
        keepScreenOn()

        setContent {
            DailymoveTheme {
                DailymoveRoot(
                    engine = app.engine,
                    settings = app.settings,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Dailymotion https links opened from elsewhere land here. */
    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.toString()?.let { url ->
                if (Urls.isInternal(url)) app.engine.load(url)
            }
        }
    }

    private fun keepScreenOn() {
        lifecycleScope.launch {
            combine(
                app.settings.state,
                app.engine.mediaPlaying,
            ) { s, playing -> s.keepScreenOn || playing }.collect { on ->
                if (on) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }
}
