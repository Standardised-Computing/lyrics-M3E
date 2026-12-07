# Implementation status vs plan §17 (Definition of done)

Evidence column points at the proving test/module. "Device" items are
implemented but can only be finally confirmed on hardware (this project is
built headlessly by policy — no emulator/device in the loop); they are
listed honestly rather than checked off blindly.

| # | Criterion | Status | Evidence |
| --- | --- | --- | --- |
| 1 | Spotify playback detected without polling | ✅ logic, device-pending | `MediaSessionRepository` (callbacks only), policy/reducer tests; live Spotify session needs a device |
| 2 | Track metadata extracted reliably | ✅ | `MediaMetadataMapper` + Robolectric tests (missing album/duration tolerated) |
| 3 | LRCLIB lyrics retrieved and cached | ✅ | `LrcLibProvider` (MockEngine tests), `LyricsRepository` cache tests, Room cache |
| 4 | Provider failures / missing lyrics handled | ✅ | `LyricsLookup` sealed results, negative cache, retry tests; player/widget empty states |
| 5 | Timestamped lyrics synchronise with playback | ✅ | `LyricsSynchronizer` + 23 deterministic tests (seek/pause/speed/offset) |
| 6 | Small/medium/large widgets work | ⚠️ compiles + model-tested, device-pending | `LyricsWidget` responsive layouts; layout model unit-tested; launcher rendering unverified headlessly |
| 7 | Current lyric visually highlighted | ✅ (logic) | Widget snapshot active line + player active/word highlighting; visual check device-pending |
| 8 | Widget controls operate active session | ✅ (logic) | `WidgetActions` → `ActiveSessionPlaybackController` re-resolves per call; live transport device-pending |
| 9 | Tapping lyrics opens full player | ✅ | `EXTRA_OPEN_PLAYER` intent → `MainActivity` player route |
| 10 | Full-screen player smooth karaoke scrolling | ✅ (logic) | `PlayerScreen` auto-follow/centring; frame smoothness device-pending |
| 11 | Word highlighting when timestamps exist | ✅ | Word spans in `LyricRow`; VM word index/progress tests |
| 12 | Manual scrolling suspends auto-follow | ✅ | `onUserScrolled`/return-to-current tests |
| 13 | M3E theming + dynamic (wallpaper) colour | ✅ | `LyricsM3ETheme`, resolution matrix tests, dynamic widget palette |
| 14 | No album artwork displayed | ✅ | No artwork code/decoding anywhere (audit: no image loading deps) |
| 15 | Cached lyrics work offline | ✅ | Room-first repository; cache-hit test asserts zero provider calls |
| 16 | No permanent wakelock / unnecessary foreground service | ✅ | `scripts/audit-power.sh` (source + merged manifest); no FGS declared |
| 17 | Widget updates event-driven and deduplicated | ✅ | `WidgetUpdateScheduler` + boundary job tests; `updatePeriodMillis=0` |
| 18 | Battery/performance tests documented | ⚠️ protocol + static audit | `docs/POWER.md` scenario table & device protocol; hardware numbers pending |
| 19 | Permission and privacy flows complete | ✅ | Onboarding + player permission card + settings privacy section; revocation handling tested at state level |

## Known limitations

- **No device verification anywhere in this stack** (headless-by-policy):
  live Spotify sessions, launcher widget rendering/resizing, wallpaper
  contrast on real wallpapers, and battery numbers need a physical-device
  pass (protocol in `docs/POWER.md`).
- Widget freshness depends on the app process being alive (listener
  service connected) or the launcher holding the last RemoteViews; after
  process death the widget shows the last rendered snapshot until the
  next session event — inherent to Android widgets.
- LRCLIB is the only lyrics provider (plan §5.1: only verified providers).
  Coverage varies by track; misses show a no-lyrics state with retry.
- Database schema v1 has no migrations yet; the first schema change must
  add a `Migration` + `MigrationTestHelper` test against the exported
  schema (see `docs/POWER.md`).
- Release builds are unsigned until a signing keystore is configured.
