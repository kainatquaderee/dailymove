# Dailymove

Dailymotion in a fast, ad-free Android shell.

[![Download APK](https://img.shields.io/badge/download-APK-0066DC)](https://github.com/kainatquaderee/dailymove/releases/latest) [![License: MIT](https://img.shields.io/badge/license-MIT-38E8FF)](https://github.com/kainatquaderee/dailymove/blob/main/LICENSE) [![Website](https://img.shields.io/badge/website-live-8B5CF6)](https://kainatquaderee.github.io/dailymove/)

**[Website](https://kainatquaderee.github.io/dailymove/)** &nbsp;·&nbsp; **[Latest release](https://github.com/kainatquaderee/dailymove/releases/latest)** &nbsp;·&nbsp; **[Build from source](#build)**


Dailymove runs the real **dailymotion.com** inside Mozilla's **GeckoView** engine and
wraps it in a small native Compose layer:

- **Host-level ad & tracker blocking** — a bundled MV2 WebExtension cancels requests to
  third-party ad, bidder and tracker hosts (Google IMA/doubleclick, Prebid SSPs, Dailymotion
  telemetry beacons) before they leave the device.
- **First-party safe** — `dailymotion.com`, its APIs, the player (`geo.dailymotion.com`),
  login (`oauth2.dailymotion.com`) and the video CDN (`*.dmcdn.net`) are never blocked.
- **One clean header** — slim native bar with back, forward, blocked-count badge and menu.
- **Fullscreen video** — hides the header and system bars during playback; back exits.
- **Settings** — ad-block toggle, keep-screen-on while playing, clear site data.
- **Dark only** — one palette, no light theme to maintain.

Not affiliated with or endorsed by Dailymotion. All videos and their rights belong to
their owners.

---

## Install

Android 8.0 (SDK 26) or newer. The APK is universal: GeckoView is bundled, so one
download covers every architecture.

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Build

Requires JDK 17+, the Android SDK (**platform 36**, build-tools 36.0.0), and points at it
through `local.properties` (`sdk.dir=…`).

```sh
./gradlew :app:assembleDebug      # debug APK
./gradlew :app:testDebugUnitTest  # unit tests
./gradlew lintDebug               # lint
```

## How blocking works

`app/src/main/assets/dailymove_ext/` is an MV2 extension installed once at startup
(`resource://android/assets/dailymove_ext/`). Its `background.js` registers a
`webRequest.onBeforeRequest` blocking listener over `<all_urls>`, cancels requests whose
host matches `BLOCKED_HOSTS` (or a subdomain of one), and reports the running count to the
app over a native port named `dailymove`. The app pushes the "Block ads and trackers"
switch back over the same port.

Unit tests (`ExtensionBlocklistTest`) assert that Dailymotion first-party infrastructure is
never in the block list and that the manifest grants the blocking APIs.

## Layout

```
app/src/main/java/dev/dailymove/
    DailymoveApp.kt        Application; owns GeckoRuntime + WebEngine (main process only)
    MainActivity.kt        Activity; edge-to-edge, deep links, file picker, keep-screen-on
    core/Urls.kt           URL predicates (internal vs external), unit-tested
    data/Settings.kt       SharedPreferences + StateFlow store
    ui/App.kt              root composable: disclaimer gate, top bar, GeckoView, fullscreen
    ui/DisclaimerScreen.kt first-run notice
    ui/SettingsSheet.kt    settings bottom sheet
    ui/theme/Theme.kt      dark Material 3 palette
    web/WebEngine.kt       GeckoSession/GeckoView, extension port, delegates
app/src/main/assets/
    dailymove_ext/         MV2 blocker extension (manifest.json, background.js)
    geckoview-config.yaml  Gecko runtime prefs (cache, media, network)
```

## License

MIT — see [LICENSE](LICENSE).
