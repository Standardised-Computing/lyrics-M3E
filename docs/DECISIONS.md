# Architecture decisions

## ADR-001: Baseline toolchain (PR0)

Verified against Maven metadata at implementation time (Dec 2026); stable
releases only, no alpha/beta pins.

| Concern | Choice | Why |
| --- | --- | --- |
| Gradle | 9.6.0 (wrapper) | Minimum/default Gradle for AGP 9.5 |
| AGP | 9.5.3 | Compose 1.12 / Material3 1.5.0 require AGP 9.1+ and SDK 37 (verified from library metadata); built-in Kotlin removes the `kotlin-android` plugin |
| Kotlin | 2.2.21 (+ Compose compiler, serialization plugins) | Aligns KGP above AGP 9.5's 2.2.10 floor |
| KSP | 2.3.15 | First-class KSP release line compatible with AGP 9 built-in Kotlin; the older `2.2.21-2.0.4` KSP is rejected by built-in Kotlin |
| JDK | 21 in dev shell, bytecode target 17 | AGP 9.5 requires JDK 17+ |
| compileSdk / targetSdk | 37 (minor 0) | Required by Compose 1.12/Material3 1.5.0; platform 37.0 in the pinned Nix SDK |
| minSdk | 29 (Android 10) | Comfortably covers Glance/Material3 requirements; media-session and widget APIs used are API 26–29 era |
| Compose | BOM 2025.09.01, Material3 1.5.0 | Material3 1.5.0 is the stable Expressive line (`MaterialExpressiveTheme`, 8-size shapes, `MotionScheme`) per the repo M3E skill baseline |
| Widgets | Glance + glance-appwidget 1.2.0 | Plan §7; line-level updates only |
| Persistence | Room 2.8.5 (KSP), DataStore Preferences 1.1.7 | Plan §11 |
| Networking | Ktor 3.3.1 (OkHttp engine) | Plan §2; plugin order per repo Ktor skill (retry before timeout) |
| DI | Constructor injection via an application-owned container | Plan §2 permits this for small scope; Hilt/KSP wiring is deferred until module count justifies it |
| Modules | Single `:app` module, feature packages inside | Avoids premature multi-module build cost; packages follow plan §3.1 so extraction stays mechanical |

## ADR-002: Headless development environment

`flake.nix` is the only supported dev environment definition: JDK 21, a
composable Android SDK (platform 37.0 / build-tools 37.0.0, no emulator, no
NDK, no system images), Gradle (bootstrap only — builds use `./gradlew`),
`gh`, `jq`, `ripgrep`, `fd`, `git`. `ANDROID_HOME` comes from the shell;
nothing is installed globally and no GUI/emulator is launched. Builds run
through `scripts/gradle-nix.sh`, which passes AGP 9's
`android.aapt2FromMavenOverride` pointing at the Nix SDK's patched `aapt2`
(the binary AGP downloads from Maven cannot exec on NixOS). Instrumented
tests therefore do not run in the default loop; JVM unit tests (and
Robolectric where needed) carry the verification load, and device-only
checks are recorded as limitations per PR.

## ADR-003: Power model (applies to all PRs)

Event-driven only: `MediaController.Callback` + active-session listener, a
single `NotificationListenerService` owned by the system, no polling loops,
no wakelocks, no lyrics-driven foreground service. Widget updates happen
only on meaningful snapshot changes (deduplicated, coalesced) — plan §10.
