# lyrics-M3E

Android home-screen karaoke lyrics widget (Material 3 Expressive), detecting
playback from the active Android media session (Spotify first) and showing
line-synchronised lyrics from LRCLIB in small, medium and large Glance
widgets, plus a full-screen Compose lyrics player.

## Implementation status

This repository is being built as a stack of pull requests (PR0–PR10, see
`planning/android-karaoke-lyrics-widget-plan.md` locally). Each PR targets the
previous PR's branch; merge from the bottom of the stack up.

| PR | Scope | Base |
| --- | --- | --- |
| PR0 | Repository scaffold, Nix dev shell, Gradle/Kotlin baseline | `main` |
| PR1 | Domain models and Room/DataStore persistence | PR0 |
| PR2 | Playback monitoring (media sessions) | PR1 |
| PR3 | Lyrics provider (LRCLIB) and parsers | PR2 |
| PR4 | Synchronisation engine (clock + active line) | PR3 |
| PR5 | Shared widget state and update scheduler | PR4 |
| PR6 | Glance widget (small/medium/large) | PR5 |
| PR7 | Material 3 Expressive design system | PR6 |
| PR8 | Full-screen lyrics player | PR7 |
| PR9 | Power and reliability hardening | PR8 |
| PR10 | Release readiness (onboarding, settings, CI) | PR9 |

## Development

Everything runs headlessly inside the Nix dev shell — no Android Studio, no
emulator window:

```bash
nix develop   # or: direnv allow .  (loads .envrc -> use flake)
scripts/gradle-nix.sh :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

`scripts/gradle-nix.sh` wraps `./gradlew`, adding the aapt2 override AGP 9
needs on NixOS (see `docs/DECISIONS.md`).

The flake pins JDK 21 and an Android SDK (platform 36, build-tools 36.0.0)
and exports `ANDROID_HOME`; Gradle itself comes from the committed wrapper.

## Design principles

- The playback engine knows the current position; the synchroniser knows the
  active lyric; the widget only renders meaningful state changes.
- No polling, no permanent wakelock, no foreground service for widget
  freshness. Widgets update at line granularity, never per frame/word.
- No album artwork. No audio recording. No listening-history uploads.
