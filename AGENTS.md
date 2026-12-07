# AGENTS.md — working on lyrics-M3E

Read this first. It is the contract a coding agent needs to be productive
in this repo without re-deriving decisions (full rationale:
`docs/DECISIONS.md`, `docs/POWER.md`, `docs/STATUS.md`, `docs/DEBUGGING.md`).

## Environment (non-negotiable)

- **Nix flakes only.** Everything runs inside `nix develop` (auto-loaded by
  direnv via `.envrc`): JDK 21 + Android SDK (platform 37.0 / build-tools
  37.0.0), applied at `ANDROID_HOME`. Never install toolchains globally;
  add tools to `packages` in `flake.nix` instead.
- **Headless by default.** No emulator/GUI unless the user explicitly asks
  for device work. JVM unit tests, Robolectric, and Paparazzi carry
  verification. Nothing should pop open on the host display.
- Builds via **`scripts/gradle-nix.sh`** (wrapper + AGP 9 aapt2 override
  for NixOS). Plain `./gradlew` fails on NixOS aapt2 exec — don't debug
  that again; use the script.

## Commands

```bash
scripts/gradle-nix.sh :app:testDebugUnitTest     # fast test loop (122+ tests)
scripts/gradle-nix.sh :app:lintDebug :app:assembleDebug
scripts/gradle-nix.sh :app:assembleRelease       # unsigned until a keystore exists
./scripts/screenshots.sh                         # record + sync + verify Paparazzi
./scripts/debug.sh info|crashes|logcat|pull      # on-device diagnostics (needs adb device)
./scripts/audit-power.sh                         # power/privacy static audit — must pass
nix flake check
```

## Architecture in one screen

- Single `:app` module; feature packages mirror the plan: `core/model`,
  `playback`, `lyrics` (+`parser`/`provider`/`net`/`sync`), `data`
  (Room/DataStore), `widget`, `ui` (`theme`, `player`, `settings`,
  `onboarding`), `diag`.
- DI is manual: `LyricsApplication` → `AppContainer` owns Room, Ktor/LRCLIB,
  preferences, repositories, `CrashReporter`, and the widget pipeline.
- Central principle (plan §18): *the playback engine knows the position;
  the synchroniser knows the active lyric; the widget renders meaningful
  state changes only.* Don't collapse these layers.
- Errors: repositories map platform exceptions to `DataError` at the
  boundary (`core/result`); `CancellationException` is always rethrown.
  Ktor: retry plugin **before** timeout, `expectSuccess=false` with
  explicit status handling (see `lyrics/net/HttpClientFactory.kt`).

## Hard constraints (enforced by audit/tests)

- No polling (media sessions, providers, positions). Event-driven only:
  `MediaController.Callback`, active-session listener, line-boundary job,
  player ticker only while the player is STARTED.
- No wakelocks acquired by app code, no foreground service, no
  `updatePeriodMillis` (must stay `0`), no audio recording, no analytics,
  no listening-history uploads. `./scripts/audit-power.sh` must pass;
  note Glance transitively brings WorkManager library permissions into
  the merged manifest — documented in `docs/POWER.md`, don't "fix" by
  excluding WorkManager (Glance needs it for updates).
- No album artwork anywhere.
- Breadcrumbs for crash diagnostics: short, PII-free notes only — never
  track titles/lyrics/notification content (see `docs/DEBUGGING.md`).

## Version pins (don't bump casually)

AGP 9.5.3 / Gradle 9.6 / Kotlin 2.2.21 (built-in Kotlin — **no**
`kotlin-android` plugin), KSP 2.3.15, compileSdk/targetSdk 37, minSdk 29,
Material3 1.5.0, Glance 1.2.0, Room 2.8.5, Ktor 3.3.1. Rationale and
compatibility traps (aapt2, KSP vs built-in Kotlin, Paparazzi AGP 9
workaround) are in `docs/DECISIONS.md` — read before touching build files.

## Workflow expectations

- Work in stacked PRs (branch per PR, each targeting the previous until
  merged to `main`); merge bottom-up. The stack that built this app is
  PRs #1–#13; check `git log origin/main` / open PRs for current state.
- Verify headlessly before declaring done: scoped tests while iterating,
  full `testDebugUnitTest + verifyPaparazziDebug + lintDebug +
  assembleDebug` (and `assembleRelease` for build changes) at the end.
- Screenshot/vision changes: `./scripts/screenshots.sh` (record → sync →
  verify), visually inspect the PNGs, commit goldens + `docs/screenshots/`
  together.
- Device-only verification (live Spotify, launchers, battery numbers)
  cannot be faked headlessly — record it as a limitation (`docs/STATUS.md`)
  instead of claiming it.

## Where things live

`planning/` (local only, git-ignored) — original plan · `docs/DECISIONS.md`
· `docs/POWER.md` · `docs/STATUS.md` · `docs/DEBUGGING.md` ·
`docs/screenshots/` · scripts: `gradle-nix.sh`, `screenshots.sh`,
`debug.sh`, `audit-power.sh`.
