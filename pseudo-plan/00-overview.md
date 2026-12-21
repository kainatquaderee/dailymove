# Dailymove — plan / pseudo-notes

Scratch space for design and decisions. Not user documentation.

## What this is

Dailymove wraps **dailymotion.com** in GeckoView with a minimal native Compose shell:
dark theme, top bar (back / forward / blocked count / menu), first-run disclaimer,
settings bottom sheet, fullscreen video handling. Modeled on Intendgram.

## Architecture

```
DailymoveApp (Application, main process only)
  ├─ SettingsStore (SharedPreferences + StateFlow<AppSettings>)
  ├─ GeckoRuntime (dark scheme, configFilePath from assets)
  └─ WebEngine
       ├─ GeckoView + single GeckoSession
       ├─ delegates: Navigation, Content, Progress, Permissions, Prompt
       └─ bundled MV2 extension (dailymove@local)
            └─ native port "dailymove" ↔ block count / ad-block switch
MainActivity
  └─ DailymoveRoot: disclaimer gate → Scaffold-less Column(top bar, progress, GeckoView)
```

## Key decisions

- **One GeckoView, one session**: heavy video SPA; singleton avoids teardown jank on
  rotation. `MainActivity` declares `configChanges` so it is not recreated anyway.
- **Extension first, then load**: `installExtension()` resolves `ensureBuiltIn(...)`
  before the first `loadUri`, so the blocker's `webRequest` listener exists before
  Dailymotion's player runs its Prebid/IMA ad requests.
- **Native port protocol**:
  - extension → app: `{ type: "blocked", count: N }`
  - app → extension: `{ cmd: "blocking", arg: { enabled: bool } }`
- **Host list, not cosmetic filters**: Dailymotion serves ads through third-party
  Prebid/IMA hosts; cancelling those makes the player fall through to content. First-party
  and `dmcdn.net` must stay untouched (playback, player, login).
- **Internal vs external URLs**: `dailymotion.com` + `*.dmcdn.net` stay in-app; other
  http(s) links open in the system browser. Non-web schemes denied/delegated.
- **File uploads**: copy picked `content://` streams to `cacheDir`, confirm with
  `Uri.fromFile`.
- **Fullscreen**: `ContentDelegate.onFullScreen` toggles `fullscreen` flow; UI hides top
  bar and system bars via `WindowInsetsControllerCompat`, back exits fullscreen first.
- **Keep screen on**: `keepScreenOn` setting OR fullscreen playback keeps FLAG_KEEP_SCREEN_ON.

## Out of scope for v0.1

- Logging into Dailymotion is supported via the site itself (cookies persist in Gecko
  profile); no native account UI.
- No downloads, PiP controls, background audio, or multi-account sessions.
- No release signing key configured yet (debug APK only).
