package dev.dailymove

import android.app.Application
import android.os.Build
import dev.dailymove.data.SettingsStore
import dev.dailymove.web.WebEngine
import java.io.File
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings

/**
 * Holds the process-wide singletons. The [GeckoRuntime] and the [WebEngine]'s
 * GeckoView are created here, once, and live as long as the process —
 * recreating them on every rotation is the main source of jank on a page as
 * heavy as Dailymotion's.
 */
class DailymoveApp : Application() {

    lateinit var settings: SettingsStore
        private set

    lateinit var runtime: GeckoRuntime
        private set

    lateinit var engine: WebEngine
        private set

    override fun onCreate() {
        super.onCreate()

        // GeckoView runs its content processes (:tab, :gpu, :crashhelper, …)
        // inside this same app, and Android calls Application.onCreate in every
        // one of them. Creating the GeckoRuntime there would spawn a nested
        // runtime, which spawns more child processes — a fork storm that gets
        // the whole app SIGKILLed. Only the main process owns the runtime.
        if (!isMainProcess()) return

        settings = SettingsStore(this)

        val runtimeSettings = GeckoRuntimeSettings.Builder()
            .consoleOutput(BuildConfig.DEBUG)
            .remoteDebuggingEnabled(BuildConfig.DEBUG)
            .webManifest(false)
            .aboutConfigEnabled(false)
            // The shell is dark-only; tell Gecko the same so pages that honour
            // prefers-color-scheme match the native app.
            .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_DARK)
            .configFilePath(syncConfig())
            .build()
        runtime = GeckoRuntime.create(this, runtimeSettings)

        engine = WebEngine(this, runtime, settings)
        engine.installExtension()
    }

    /**
     * GeckoView reads prefs only from a real file path, not an APK asset, so
     * mirror the bundled config into filesDir and rewrite it whenever the
     * asset changes (app update).
     */
    private fun syncConfig(): String {
        val out = File(filesDir, "geckoview-config.yaml")
        runCatching {
            val bytes = assets.open("geckoview-config.yaml").use { it.readBytes() }
            if (!out.exists() || !out.readBytes().contentEquals(bytes)) out.writeBytes(bytes)
        }
        return out.absolutePath
    }

    private fun isMainProcess(): Boolean {
        val name = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            runCatching { File("/proc/self/cmdline").readText().trimEnd('\u0000') }.getOrNull()
        }
        return name == null || name == packageName
    }
}
