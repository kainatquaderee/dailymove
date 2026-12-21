package dev.dailymove.web

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.webkit.MimeTypeMap
import dev.dailymove.core.Urls
import dev.dailymove.data.SettingsStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebExtension

/**
 * The browser half of the app: one [GeckoSession], one GeckoView, one bundled
 * WebExtension doing the ad/tracker blocking, and the handful of delegates a
 * site like Dailymotion needs to behave like a native app (fullscreen video,
 * autoplay, file picks, external links).
 */
class WebEngine(
    private val context: Context,
    private val runtime: GeckoRuntime,
    private val settings: SettingsStore,
) {

    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _url = MutableStateFlow(Urls.HOME)
    private val _progress = MutableStateFlow(0)
    private val _loading = MutableStateFlow(false)
    private val _canGoBack = MutableStateFlow(false)
    private val _canGoForward = MutableStateFlow(false)
    private val _blocked = MutableStateFlow(0)
    private val _fullscreen = MutableStateFlow(false)
    private val _mediaPlaying = MutableStateFlow(false)

    val url: StateFlow<String> = _url.asStateFlow()
    val progress: StateFlow<Int> = _progress.asStateFlow()
    val loading: StateFlow<Boolean> = _loading.asStateFlow()
    val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()
    val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()
    val blocked: StateFlow<Int> = _blocked.asStateFlow()
    val fullscreen: StateFlow<Boolean> = _fullscreen.asStateFlow()
    val mediaPlaying: StateFlow<Boolean> = _mediaPlaying.asStateFlow()

    private var extension: WebExtension? = null

    /** False until the bundled extension is installed and its scripts will run. */
    private var extensionReady = false

    /** Native port to the extension's background page (block counter + switch). */
    private var blockPort: WebExtension.Port? = null

    private var session: GeckoSession? = null

    /**
     * GeckoView's `onAttachedToWindow` casts its context to `Activity` to
     * install a window-insets (IME) listener; with an Application context that
     * cast is null and the listener is silently dropped. Always hand [view]
     * an Activity context.
     */
    private var _view: GeckoView? = null

    /** URL waiting for the session/extension to be ready. */
    private var pendingUrl: String? = Urls.HOME

    /** Injected by MainActivity: opens an external URL in the system browser. */
    var openExternal: (String) -> Unit = {}

    /** Injected by MainActivity: starts the system file picker for page uploads. */
    var filePicker: (Intent) -> Unit = {}

    private var pendingFilePrompt: GeckoSession.PromptDelegate.FilePrompt? = null
    private var pendingFileResult: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? = null

    init {
        scope.launch {
            settings.state.collect { pushBlockingConfig() }
        }
    }

    // -------------------------------------------------------------- view/session

    /** Returns the one GeckoView, created against [ctx] (an Activity) once. */
    fun view(ctx: Context): GeckoView {
        _view?.let { return it }
        ensureSession()
        val v = GeckoView(ctx).apply {
            setBackgroundColor(BACKGROUND)
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        _view = v
        session?.let { v.setSession(it) }
        return v
    }

    private fun ensureSession() {
        if (session != null) return
        val s = GeckoSession(
            GeckoSessionSettings.Builder()
                .contextId(CONTEXT_ID)
                .usePrivateMode(false)
                .displayMode(GeckoSessionSettings.DISPLAY_MODE_MINIMAL_UI)
                .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
                .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
                .build(),
        )
        s.contentDelegate = EngineContent()
        s.progressDelegate = EngineProgress()
        s.navigationDelegate = EngineNavigation()
        s.permissionDelegate = EnginePermissions()
        s.promptDelegate = EnginePrompt()
        s.open(runtime)
        session = s
        if (extensionReady) {
            val pending = pendingUrl
            pendingUrl = null
            if (pending != null) s.loadUri(pending)
        }
    }

    // -------------------------------------------------------------- extension

    /**
     * Installs the bundled WebExtension and wires its background page to
     * [ExtensionMessages]. Nothing is loaded until this resolves, so the first
     * document already has the blocker's `webRequest` listener in place.
     */
    fun installExtension() {
        runtime.webExtensionController.ensureBuiltIn(EXTENSION_URI, EXTENSION_ID).accept(
            { ext ->
                if (ext == null) return@accept
                main.post {
                    extension = ext
                    ext.setMessageDelegate(ExtensionMessages(), NATIVE_APP)
                    extensionReady = true
                    val s = session
                    if (s != null) {
                        val pending = pendingUrl
                        pendingUrl = null
                        if (pending != null) s.loadUri(pending)
                    }
                }
            },
            { e -> Log.e(TAG, "extension register failed", e) },
        )
    }

    private fun pushBlockingConfig() {
        val enabled = settings.current.adBlockEnabled
        main.post {
            val p = blockPort ?: return@post
            runCatching {
                p.postMessage(
                    JSONObject().apply {
                        put("cmd", "blocking")
                        put("arg", JSONObject().put("enabled", enabled))
                    },
                )
            }.onFailure { Log.w(TAG, "blocking config post failed", it) }
        }
    }

    private inner class ExtensionMessages : WebExtension.MessageDelegate {
        override fun onConnect(port: WebExtension.Port) {
            if (port.sender.environmentType != WebExtension.MessageSender.ENV_TYPE_EXTENSION) return
            main.post {
                runCatching { blockPort?.disconnect() }
                blockPort = port
                port.setDelegate(BlockPortDelegate())
                pushBlockingConfig()
            }
        }
    }

    private inner class BlockPortDelegate : WebExtension.PortDelegate {
        override fun onPortMessage(message: Any, port: WebExtension.Port) {
            val obj = when (message) {
                is JSONObject -> message
                is String -> runCatching { JSONObject(message) }.getOrNull()
                else -> null
            } ?: return
            main.post {
                if (obj.optString("type") == "blocked") {
                    _blocked.value = obj.optInt("count", _blocked.value)
                }
            }
        }

        override fun onDisconnect(port: WebExtension.Port) {
            main.post { if (blockPort === port) blockPort = null }
        }
    }

    // -------------------------------------------------------------- navigation

    fun load(uri: String) {
        main.post {
            val s = session
            if (!extensionReady || s == null) {
                pendingUrl = uri
                return@post
            }
            s.loadUri(uri)
        }
    }

    fun goHome() = load(Urls.HOME)

    fun back() = main.post { if (_canGoBack.value) session?.goBack() }

    fun forward() = main.post { if (_canGoForward.value) session?.goForward() }

    fun reload() = main.post { session?.reload() }

    fun stop() = main.post { session?.stop() }

    /** Leave the page's full-screen element. */
    fun closeFullscreen() = main.post { runCatching { session?.exitFullScreen() } }

    /** Wipes cookies/cache/storage and returns to the home page. */
    fun clearSiteData() {
        main.post {
            runtime.storageController.clearData(StorageController.ClearFlags.ALL).accept {
                main.post {
                    _blocked.value = 0
                    _fullscreen.value = false
                    _mediaPlaying.value = false
                    session?.purgeHistory()
                    goHome()
                }
            }
        }
    }

    fun shutdown() {
        scope.cancel()
        main.post {
            runCatching { blockPort?.disconnect() }
            blockPort = null
            runCatching { session?.close() }
            session = null
            extension = null
        }
    }

    // -------------------------------------------------------------- file prompts

    /** Result from the system document picker started by [filePicker]. */
    fun onFilePromptResult(ok: Boolean, data: Intent?) {
        val prompt = pendingFilePrompt ?: return
        val result = pendingFileResult ?: return
        pendingFilePrompt = null
        pendingFileResult = null
        if (!ok || data == null) {
            result.complete(prompt.dismiss())
            return
        }
        val uris = ArrayList<Uri>()
        data.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) clip.getItemAt(i)?.uri?.let(uris::add)
        }
        if (uris.isEmpty()) data.data?.let(uris::add)
        val local = uris.mapNotNull { u ->
            if (u.scheme == "file") u else copyToPickCache(u)?.let(Uri::fromFile)
        }
        if (local.isEmpty()) {
            result.complete(prompt.dismiss())
        } else {
            result.complete(prompt.confirm(context, local.toTypedArray()))
        }
    }

    /**
     * GeckoView's file-prompt resolver cannot read content:// URIs, so copy the
     * picked stream into app cache and hand it a real file path.
     */
    private fun copyToPickCache(uri: Uri): File? {
        if (uri.scheme == "file") return File(uri.path ?: return null)
        return runCatching {
            val resolver = context.contentResolver
            val types = MimeTypeMap.getSingleton()
            val mime = resolver.getType(uri)?.substringBefore(';')
                ?: types.getMimeTypeFromExtension(
                    uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase().orEmpty(),
                )
                ?: "application/octet-stream"
            val ext = types.getExtensionFromMimeType(mime) ?: "bin"
            val out = File(context.cacheDir, "pick_${System.currentTimeMillis()}.$ext")
            val stream = resolver.openInputStream(uri) ?: return@runCatching null
            stream.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            }
            if (out.length() == 0L) return@runCatching null
            out
        }.getOrNull()
    }

    // -------------------------------------------------------------- delegates

    private inner class EngineNavigation : GeckoSession.NavigationDelegate {

        override fun onLocationChange(
            session: GeckoSession,
            url: String?,
            perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
            hasUserGesture: Boolean,
        ) {
            _url.value = url.orEmpty()
        }

        override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
            _canGoBack.value = canGoBack
        }

        override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
            _canGoForward.value = canGoForward
        }

        override fun onLoadRequest(
            session: GeckoSession,
            request: GeckoSession.NavigationDelegate.LoadRequest,
        ): GeckoResult<AllowOrDeny>? {
            val uri = request.uri
            val scheme = uri.substringBefore(':').lowercase()

            // Schemes GeckoView resolves itself, never hand to the OS.
            if (scheme in SKIP_SCHEMES) return null

            if (Urls.isExternal(uri)) {
                // External http(s): hand to the system browser instead of
                // navigating the single session away from the site.
                main.post { openExternal(uri) }
                return GeckoResult.deny()
            }

            // Non-web schemes the OS may know (mailto:, tel:, intent:, …).
            if (scheme != "http" && scheme != "https") {
                main.post { openExternal(uri) }
                return GeckoResult.deny()
            }

            // Popups cannot get their own view here, so keep internal links in
            // this session and route external ones to the browser.
            if (request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW) {
                main.post { session.loadUri(uri) }
                return GeckoResult.deny()
            }

            // Ad/tracker hosts are cancelled by the extension's webRequest
            // listener, which also sees subresources this delegate never does.
            return null
        }

        override fun onSubframeLoadRequest(
            session: GeckoSession,
            request: GeckoSession.NavigationDelegate.LoadRequest,
        ): GeckoResult<AllowOrDeny>? {
            val scheme = request.uri.substringBefore(':').lowercase()
            if (scheme == "http" || scheme == "https") return null
            if (scheme in SKIP_SCHEMES) return null
            return GeckoResult.deny()
        }
    }

    private inner class EngineContent : GeckoSession.ContentDelegate {

        override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
            _fullscreen.value = fullScreen
            // Fullscreen is Dailymotion's video player; treat it as playback
            // so the keep-screen-on option works without a page script.
            _mediaPlaying.value = fullScreen
        }

        override fun onFirstContentfulPaint(session: GeckoSession) {
            if (DEBUGGABLE) Log.d(TAG, "first paint")
        }

        override fun onCrash(session: GeckoSession) {
            Log.w(TAG, "content crashed")
            _loading.value = false
            _fullscreen.value = false
            _mediaPlaying.value = false
        }

        override fun onKill(session: GeckoSession) {
            Log.w(TAG, "content killed")
        }

        override fun onTitleChange(session: GeckoSession, title: String?) {
            // The shell shows the wordmark, not the page title.
        }
    }

    private inner class EngineProgress : GeckoSession.ProgressDelegate {

        override fun onPageStart(session: GeckoSession, url: String) {
            _url.value = url
            _loading.value = true
            _mediaPlaying.value = false
        }

        override fun onPageStop(session: GeckoSession, success: Boolean) {
            _loading.value = false
            if (success) _progress.value = 100
        }

        override fun onProgressChange(session: GeckoSession, progress: Int) {
            _progress.value = progress
            _loading.value = progress < 100
        }

        override fun onSecurityChange(
            session: GeckoSession,
            securityInfo: GeckoSession.ProgressDelegate.SecurityInformation,
        ) {
            // No UI for security info in v0.1.
        }
    }

    private inner class EnginePermissions : GeckoSession.PermissionDelegate {

        override fun onContentPermissionRequest(
            session: GeckoSession,
            perm: GeckoSession.PermissionDelegate.ContentPermission,
        ): GeckoResult<Int> {
            if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION) {
                return GeckoResult.fromValue(
                    if (Urls.isInternal(perm.uri)) {
                        GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                    } else {
                        GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                    },
                )
            }
            // Autoplay keeps the feed alive; persistent storage keeps the login
            // session; we have no UI for geolocation, so deny the rest.
            val value = when (perm.permission) {
                GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE,
                GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE,
                -> GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                else -> GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
            }
            return GeckoResult.fromValue(value)
        }

        override fun onAndroidPermissionsRequest(
            session: GeckoSession,
            permissions: Array<out String>?,
            callback: GeckoSession.PermissionDelegate.Callback,
        ) {
            // No runtime permissions are wired up in v0.1; deny requests.
            callback.reject()
        }

        override fun onMediaPermissionRequest(
            session: GeckoSession,
            uri: String,
            video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
            audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
            callback: GeckoSession.PermissionDelegate.MediaCallback,
        ) {
            // The site is a viewer; no camera/microphone flows are wired up.
            callback.reject()
        }
    }

    private inner class EnginePrompt : GeckoSession.PromptDelegate {

        override fun onFilePrompt(
            session: GeckoSession,
            prompt: GeckoSession.PromptDelegate.FilePrompt,
        ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
            val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            if (prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.FOLDER) {
                result.complete(prompt.dismiss())
                return result
            }
            main.post {
                if (pendingFilePrompt != null) {
                    result.complete(prompt.dismiss())
                    return@post
                }
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    val types: Array<out String> = prompt.mimeTypes ?: emptyArray()
                    type = if (types.size == 1) types[0] else "*/*"
                    if (types.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, types)
                    if (prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE) {
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                }
                pendingFilePrompt = prompt
                pendingFileResult = result
                runCatching { filePicker(intent) }.onFailure {
                    pendingFilePrompt = null
                    pendingFileResult = null
                    result.complete(prompt.dismiss())
                }
            }
            return result
        }
    }

    companion object {
        private const val TAG = "dailymove"
        private const val BACKGROUND = 0xFF0A0A12.toInt()
        private val DEBUGGABLE = dev.dailymove.BuildConfig.DEBUG

        /** Native app name the extension's background port connects to. */
        const val NATIVE_APP = "dailymove"

        private const val CONTEXT_ID = "dailymove"

        /** Bundled extension: a `resource://android/assets/…` directory. */
        private const val EXTENSION_URI = "resource://android/assets/dailymove_ext/"
        private const val EXTENSION_ID = "dailymove@local"

        /** Schemes GeckoView should resolve itself, never hand to the OS. */
        private val SKIP_SCHEMES = setOf("about", "data", "blob", "javascript", "file", "resource")
    }
}
