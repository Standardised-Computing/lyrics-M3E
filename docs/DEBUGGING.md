# Debugging guide (for humans and agents)

How to collect crash/debug information when lyrics-M3E misbehaves. Start
here before guessing; most failures in this app are form one of a handful
of platform-shape problems listed at the bottom.

## Fastest path

```bash
nix develop   # or direnv (loads .envrc); scripts also auto-enter Nix
./scripts/debug.sh info      # device + installed app + notification access
./scripts/debug.sh crashes   # latest on-device crash report (if any)
./scripts/debug.sh logcat    # app-pid logcat dump to build/agent-debug/
./scripts/debug.sh pull      # pull all crash reports off the device
```

`scripts/debug.sh` needs a connected device/emulator (`adb` comes from the
Nix shell's platform-tools). Crash files are read via `run-as`, so they
require a **debuggable** build (`assembleDebug` or a debug-signed alpha).

## Crash reports (`CrashReporter`)

On any uncaught exception the app writes, synchronously and locally only:

- `files/crashes/crash_<epochMs>.txt` — timestamped report
- `files/crashes/latest_crash.txt` — always the most recent report

Path on device: `/data/data/io.github.standardisedcomputing.lyricsm3e/files/crashes/`
(accessible via `run-as` on debuggable builds, or Android Studio's Device
Explorer / App Inspection).

Report contents:

- timestamp, app id + version, device manufacturer/model, Android version/SDK
- thread name and full stack trace
- **breadcrumbs**: last 100 timestamped diagnostic notes (ring buffer).
  Current emitters: `app` process start, `lyrics` provider outcomes
  (`provider=lrclib outcome=found|not-found|failed error=server-503|network|…`),
  `widget-action` failures (exception class only).

Nothing is uploaded anywhere — there is no analytics/backend in this app.
Breadcrumb rule for contributors: short, PII-free event notes only. Never
breadcrumb track titles, lyrics text, notification content, or anything
user-identifying.

Reading a report:

1. The exception type/message and first frame in *our* packages
   (`io.github.standardisedcomputing.lyricsm3e.…`) localise the failure.
2. Breadcrumbs just above it show the last lyrics/playback outcome.
3. For release builds, de-obfuscate with the R8 mapping file from that
   build (`app/build/outputs/mapping/release/mapping.txt`) before
   interpreting frames. Debug/alpha builds are not obfuscated.

## Build/test commands (headless)

```bash
scripts/gradle-nix.sh :app:testDebugUnitTest            # unit tests (fast loop)
scripts/gradle-nix.sh :app:verifyPaparazziDebug         # vision tests
scripts/gradle-nix.sh :app:lintDebug :app:assembleDebug # lint + debug APK
scripts/gradle-nix.sh :app:assembleRelease              # minified release
./scripts/audit-power.sh                                # power/privacy audit
./scripts/screenshots.sh                                # record+sync+verify screenshots
nix flake check
```

Scope Gradle to the module/task you touched; full-suite runs are for the
final check. Vision tests: regenerate goldens with
`./scripts/screenshots.sh record`, then `sync`, then commit both goldens
and `docs/screenshots/`.

## Common failure shapes

| Symptom | Likely cause | Check |
| --- | --- | --- |
| Widget/player say “No music playing” forever | Notification-listener access not granted, or granted to an old build pairing | `debug.sh info` (listeners setting); revoke/re-grant in system Settings; restart Spotify |
| Lyrics never load for one track | LRCLIB miss or provider outage | `debug.sh crashes` breadcrumbs (`outcome=not-found/failed`); negative cache lasts 1 h — Retry button bypasses |
| Widget stale after killing the app | Expected: process death freezes widget until next session event | Relaunch app / play-pause once; see `docs/POWER.md` |
| Widget wrong size/text clipped | Launcher cell sizing differs | Resize widget; small/medium/large layouts are covered by `WidgetLayoutModel` tests + Paparazzi shots |
| Lyrics offset (early/late lines) | Provider timestamps vs player reporting skew | Settings → Lyrics offset ±5 s (persisted, applied in synchroniser) |
| Build fails on `aapt2` exec on NixOS | AGP's Maven aapt2 can't run on NixOS | Always build via `scripts/gradle-nix.sh` (adds the SDK aapt2 override) |
| Paparazzi golden mismatch on another machine | Rendering differences (fonts/layoutlib) | Regenerate in the Nix shell (`./scripts/screenshots.sh record`), inspect diffs visually, commit goldens + docs together |

## Project map for agents

- `AGENTS.md` — agent operating rules, constraints, and command index
- `docs/DECISIONS.md` — toolchain/architecture decisions (ADR-001…)
- `docs/POWER.md` — battery guarantees, audit, device measurement protocol
- `docs/STATUS.md` — plan Definition-of-Done mapping + known limitations
- `planning/` (local, git-ignored) — original implementation plan
