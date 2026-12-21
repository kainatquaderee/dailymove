# AGENTS.md

Dailymove = a thin native shell around **dailymotion.com** (Kotlin + Jetpack Compose,
GeckoView engine, single universal APK, one long-lived GeckoView, MV2 ad-blocker).
Not affiliated with Dailymotion.

## Commands

```sh
./gradlew :app:assembleDebug            # debug APK
./gradlew :app:testDebugUnitTest        # unit tests
./gradlew lintDebug                     # lint (abortOnError = true)
./gradlew :app:compileDebugKotlin       # fast compile check
```

- Local JDK 17; do **not** override `JAVA_HOME`. SDK path comes from `local.properties`.
- `compileSdk = 36`, AGP 8.13.2, Kotlin 2.4.21, Compose BOM 2026.06.01.
- GeckoView is pinned to `153.0.20260810162159` (newest that builds against SDK 36;
  154+ needs AGP 9 / SDK 37). Do not bump without checking the toolchain ceiling.

## Hard constraints

- **Engine:** GeckoView only. `GeckoRuntime` + `WebEngine` are process-wide singletons
  created in `DailymoveApp` with a main-process guard (`isMainProcess()`); child Gecko
  processes must never create another runtime.
- **Never block Dailymotion first-party infra** in `background.js`: `dailymotion.com`,
  `*.dailymotion.com` (api, graphql.api, search, oauth2, legal, geo player,
  static.neon-ssr), `*.dmcdn.net` (video CDN/thumbnails). Blocking those breaks playback
  or login. Pure telemetry hosts (`webed.dm-event.net`, `webed.dailymotionbus.com`,
  `webed.stg.dm.gg`, `pebed.dm-event.net`, `report.dailymotion.com`) are safe to block.
  `ExtensionBlocklistTest` enforces both sides of this.
- **MV2 extension** lives in `app/src/main/assets/dailymove_ext/` (id `dailymove@local`),
  installed with `ensureBuiltIn("resource://android/assets/dailymove_ext/", ...)`.
  Native port name is `dailymove`. First document loads only after the extension is ready.
- **GeckoView context:** always create `GeckoView(ctx)` with an Activity context (see
  `WebEngine.view`); an Application context breaks its window-insets listener.
- **File prompts:** copy `content://` picks into `cacheDir` and pass `Uri.fromFile(...)`
  to `prompt.confirm`; GeckoView cannot read provider URIs directly.
- **First-run disclaimer** is mandatory (`DisclaimerScreen`); acceptance lives in
  SharedPreferences.
- **Fullscreen:** hide system bars while video is fullscreen; back exits fullscreen first.

## Versioning

Bump in two places together: `app/build.gradle.kts` (`versionCode`/`versionName`) and
`.github/workflows/android.yml` (`DAILYMOVE_VERSION_NAME`/`DAILYMOVE_VERSION_CODE`).

## CI

`.github/workflows/android.yml` runs `lintDebug`, `:app:testDebugUnitTest`,
`:app:assembleDebug` on JDK 21 and uploads the debug APK.
