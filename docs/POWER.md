# Power, reliability and privacy hardening (PR9)

This report records what the implementation guarantees statically, what was
verified headlessly, and what still needs a physical device. It is the PR9
deliverable for plan §10/§14; measurements that require hardware are listed
as a device protocol rather than invented numbers.

## Static guarantees (enforced by `scripts/audit-power.sh`)

Run it with:

```bash
./scripts/audit-power.sh
```

Current result: **AUDIT PASSED** —

- The app declares no `WAKE_LOCK`, foreground-service, audio-recording,
  overlay or battery-optimisation-exemption permissions. The only
  app-declared permission is `INTERNET` (LRCLIB over HTTPS), plus the
  system-bound notification-listener service declaration (not a
  permission request). The **merged** APK manifest also carries
  `WAKE_LOCK` / `FOREGROUND_SERVICE` / `ACCESS_NETWORK_STATE` /
  `RECEIVE_BOOT_COMPLETED` contributed transitively by Glance's
  WorkManager dependency (used by Glance to run widget updates); app code
  never acquires a wakelock, starts a foreground service, or registers a
  boot receiver of its own. (Our own cache pruning deliberately does not
  use WorkManager for this reason.) The audit script checks the merged
  manifest for anything beyond Internet + those transitive entries.
- No wakelock acquisition, no `startForeground`, no `while(true)` loops.
- Widget `updatePeriodMillis=0`: the launcher never polls the widget.
- `getActiveSessions` is called only from `MediaSessionRepository`, driven
  by the active-sessions listener and `MediaController.Callback`s — there
  is no session polling anywhere.

## Where time-based work exists (complete list)

| Timer | Where | When it runs | Bound |
| --- | --- | --- | --- |
| Next-line boundary job | `WidgetStateRepository` | Only while a synced track is playing locally | One wake-up at the next line start (uncapped), re-anchored by every platform callback (seek/pause/speed/track). No periodic drift checks. |
| Player ticker (50 ms) | `LyricsPlayerViewModel` | Only between `ON_START`/`ON_STOP` of the player screen | Cancelled in `onCleared`/hidden; off-screen cost is zero beyond platform callbacks. |
| Meaningful-update debounce (250 ms) | `AppContainer` → Glance | On state changes only | Coalesces bursts; idle when nothing changes. |
| HTTP retry backoff | `LyricsRepository` sleeper | Only after a failed provider attempt for a new track | ≤1 transport retry + ≤1 repository retry, 500 ms base. |
| Cache cleanup | `CachePruner` (opportunistic, at process start) | At most once per day, only when the process is already awake | Prunes entries not seen for 30 days. Deliberately not WorkManager: no extra wake-ups or scheduled jobs of our own (Glance still brings WorkManager transitively for widget updates). |

Everything else is event-driven: media-session callbacks, Room/DataStore
flows with `distinctUntilChanged`, and the system-managed
`NotificationListenerService` lifecycle (started/stopped by Android, not a
foreground service).

## Per-scenario behaviour

| Scenario | Expected behaviour (by construction) |
| --- | --- |
| Installed, no media session | Listener may be connected by the system; no sessions → unavailable snapshot, no timers, no network. |
| Player paused | Boundary job stops (`nextBoundaryDelayMs` returns null when not playing); only state-change callbacks wake the process. |
| Playing, widget visible | One in-process wake-up and one RemoteViews render per lyric line (debounced/coalesced). No per-word or per-frame widget updates. |
| Playing, widget off-screen | Same line-boundary publish; the launcher may defer/coalesce rendering. |
| Full-screen player visible | 50 ms ticker for smooth word progress; stops immediately when the screen stops. |
| New track | At most one provider lookup (single-flight), then Room-cached; no network while the cache entry is valid. |
| Cached track, offline | Lyrics replay from Room; zero network requests. |
| Unknown track, offline | One bounded attempt sequence, failure negative-cached for 1 hour, no repeated requests. |

## Reliability handling

- **Permission revoked at runtime:** `MediaSessionRepository` catches
  `SecurityException` from `getActiveSessions` and publishes an unavailable
  snapshot; the listener service disconnect clears the holder, which makes
  the widget/player render their unavailable states instead of stale lyrics.
  Covered by widget-repository tests (playback becoming unavailable clears
  lyrics) and reducer tests.
- **Process death:** widget shows the last RemoteViews the launcher kept;
  on restart the persisted snapshot (material changes only) is re-rendered
  and live state takes over from session callbacks. No state is held only
  in widget memory.
- **Reboot:** Android rebinds the notification listener when access is
  granted. Cache pruning is opportunistic at next process start; we
  register no boot receiver of our own (`RECEIVE_BOOT_COMPLETED` appears
  in the merged manifest only via Glance's WorkManager dependency).
- **Provider outage / bad data:** errors map to `DataError` at the
  repository boundary (network/server/malformed), negative-cached, widget
  shows a no-lyrics state with Retry; the app never crashes on provider
  failure (MockEngine + fake-provider tests).
- **Track changes mid-fetch:** fetches are cancelled and results are
  dropped unless their trackKey is still current (stale-guard tests in the
  widget and player repositories).
- **Database:** schema v1 is exported (`app/schemas/.../1.json`).
  `LyricsMigrations` holds the (currently empty) migration chain; the first
  schema bump must add a `Migration` plus a `MigrationTestHelper` test
  against the exported schema — instrumented migration tests cannot run in
  this headless environment (no emulator/device), so that test lands with
  the first migration rather than as dead code now.

## Privacy posture (audited)

No audio recording or capture permissions; no notification-content reads
(the listener service only authorises media-session access); no analytics,
no backend, no listening-history upload; HTTPS only; full lyrics and
listening history are not logged (only widget-action failures at warning
level). Cache deletion is available via Settings (PR10); pruning runs
opportunistically at most daily from `CachePruner`.

## Device measurement protocol (pending hardware)

Not measured in this environment (headless by requirement; no device or
emulator). On a physical device, record with `dumpsys batterystats` /
Battery Historian and Android Studio Profiler, baseline = app installed
with notification access revoked:

1. Idle 30 min, no session.
2. Spotify paused 30 min, widget on home screen.
3. Spotify playing, widget visible, 10 min.
4. Same, widget on a non-visible home-screen page, 10 min.
5. Rapid track changes (10 tracks), note provider requests (should be
   ≤1 per uncached track).
6. Full-screen player visible 5 min (ticker cost) vs hidden 5 min.
7. Airplane mode with cached lyrics (should display offline, no retries
   beyond the bounded sequence) and without cached lyrics.

Acceptance for the device pass: no wakelock attribution, no wakeups while
paused/idle beyond system-held listener, and widget line renders ≈ line
changes (countable via `dumpsys appwidget` update logs where available).
