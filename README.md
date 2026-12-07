# lyrics-M3E

Android home-screen karaoke lyrics widget (Material 3 Expressive), detecting
playback from the active Android media session (Spotify first) and showing
line-synchronised lyrics from LRCLIB in small, medium and large Glance
widgets, plus a full-screen Compose lyrics player with word-level
highlighting. No album artwork, no audio recording, no account, no
analytics — and battery is a design constraint, not an afterthought:
event-driven updates only, no polling, no wakelocks, no foreground
service (see `docs/POWER.md`).

## Screenshots

Rendered off-screen by Paparazzi vision tests (`ui/ScreenshotTest`, goldens in
`app/src/test/snapshots`) — manage them with `scripts/screenshots.sh`
(`record` / `verify` / `sync` / `list`, or no subcommand for all three). The home-screen shot hosts
the real Glance widget RemoteViews (via Glance's preview composition) on a
simulated launcher background:

| Player (dark, word highlighting) | Onboarding |
| --- | --- |
| <img src="docs/screenshots/player.png" width="260" alt="Full-screen player showing karaoke lyrics with the active line and current word highlighted"> | <img src="docs/screenshots/onboarding.png" width="260" alt="Onboarding screen explaining notification-listener access"> |
| Settings | No-access empty state |
| <img src="docs/screenshots/settings.png" width="260" alt="Settings screen with appearance, lyrics and privacy sections"> | <img src="docs/screenshots/player-no-access.png" width="260" alt="Player empty state prompting to grant notification access"> |
| Widget on a home screen | Lyric rows (dark) |
| <img src="docs/screenshots/widget-home-screen.png" width="260" alt="Home screen with the Lyrics M3E Glance widget showing the current track and highlighted lyric line"> | <img src="docs/screenshots/lyrics-dark.png" width="260" alt="Lyric rows in dark theme with the active line and current word highlighted"> |

## Features

- **Home-screen widget** (small/medium/large): previous/current/next lines
  with the active line dominant, previous/play-pause/next controls, tap to
  open the player, loading/empty/no-playback states. Updates happen only
  when the visible line or play state changes.
- **Full-screen player**: smooth auto-follow scrolling, word-level
  highlighting when word timestamps exist, manual-scroll suspension with
  "Return to current lyric", seek slider and transport controls.
- **Playback detection**: `MediaSessionManager` + a system-bound
  `NotificationListenerService` (the only way Android authorises session
  access). Spotify preferred when several players are active; a preferred
  player can be pinned in Settings.
- **Lyrics**: LRCLIB (documented public API) with deterministic candidate
  matching, LRC / enhanced-LRC / TTML / plain-text parsing, Room caching
  for offline use, negative caching, and bounded retries.
- **Theming**: Material 3 Expressive (`MaterialExpressiveTheme`, expressive
  motion, 8-size shapes) with dynamic wallpaper colour on Android 12+ in
  both the app and the widget; light/dark/system/forced modes in Settings.
- **Privacy**: notification access is used only to read the current media
  session. Nothing is recorded, uploaded, or tracked. Only track
  title/artist/duration leave the device (to LRCLIB, over HTTPS).

## Build

Everything runs headlessly in the Nix dev shell (JDK 21 + Android SDK 36/37,
no emulator or GUI):

```bash
nix develop        # or: direnv allow .
scripts/gradle-nix.sh :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
scripts/audit-power.sh   # static power/privacy audit (incl. merged manifest)
```

`scripts/gradle-nix.sh` wraps `./gradlew`, adding the aapt2 override AGP 9
needs on NixOS. Release:

```bash
scripts/gradle-nix.sh :app:assembleRelease   # unsigned until a keystore is configured
```

CI (`.github/workflows/android.yml`) runs the same commands in the Nix
shell on every push/PR.

## Debugging

Crashes write local reports (stack trace + breadcrumbs, nothing uploaded)
under `files/crashes/` on device. Collect them and other diagnostics with
`scripts/debug.sh` (`info` / `crashes` / `logcat` / `pull`) — see
`docs/DEBUGGING.md`. Coding agents: start at `AGENTS.md`.

## Architecture

```
Spotify / other players
        │  MediaSessionManager + MediaController callbacks (no polling)
        ▼
MediaSessionRepository ──► PlaybackClock ──► LyricsSynchronizer ──► active line/word
        │                        ▲                    │
        │                        │            LyricsRepository ──► LRCLIB / Room cache
        ▼                        │                    ▼
   WidgetStateRepository ────────┴──► LyricsWidgetState (deduped, boundary-scheduled)
        │                                        │
        ├──────────────► Glance widget           └────► Compose player (50 ms ticker only while visible)
```

Key docs: `docs/DECISIONS.md` (toolchain/architecture decisions),
`docs/POWER.md` (power guarantees + device measurement protocol),
`docs/STATUS.md` (plan Definition-of-Done mapping and known limitations).

## Implementation stack

Built as stacked PRs PR0–PR10 (each targeting the previous branch; merge
bottom-up): scaffold/Nix → persistence → playback → LRCLIB/parsers →
synchronisation → widget state → Glance widget → M3E theme → full player →
hardening → release readiness. Original plan: `planning/` (local).

## Limitations

- Device verification (live Spotify sessions, launcher rendering, battery
  numbers) is pending a hardware pass — see `docs/STATUS.md`.
- LRCLIB coverage varies by track; misses show a no-lyrics state.
- Widgets follow Android's line-level update model: discrete line changes,
  never per-frame animation (smooth word highlighting lives in the
  full-screen player).
