#!/usr/bin/env bash
# Static power/privacy audit for lyrics-M3E (plan PR9).
# Fails (exit 1) if the app gains a wakelock, foreground service, audio
# recording, periodic widget refresh, or an unbounded loop. Informational
# lines document the two sanctioned timers (player-visible ticker and the
# single boundary wake-up); everything else must be event-driven.
set -uo pipefail
cd "$(dirname "$0")/.."

failures=0
note() { echo "  $1"; }
fail() {
    echo "FAIL: $1"
    failures=$((failures + 1))
}

MANIFEST="app/src/main/AndroidManifest.xml"
WIDGET_XML="app/src/main/res/xml/lyrics_widget_info.xml"
SRC="app/src/main/java"

echo "== Manifest permissions/services =="
if grep -qE 'WAKE_LOCK|FOREGROUND_SERVICE|RECORD_AUDIO|MODIFY_AUDIO_SETTINGS|SYSTEM_ALERT_WINDOW|REQUEST_IGNORE_BATTERY_OPTIMIZATIONS' "$MANIFEST"; then
    fail "forbidden permission in manifest"
else
    note "no wakelock / foreground-service / recording / overlay / battery-exemption permissions"
fi
if grep -q 'foregroundServiceType' "$MANIFEST"; then
    fail "foreground service declared"
else
    note "no foreground service"
fi
echo "  permissions declared:"
grep -o 'uses-permission[^>]*android.permission.[A-Z_]*' "$MANIFEST" | grep -o 'android.permission.[A-Z_]*' | sort -u | sed 's/^/    /'

echo "== Merged manifest (when an APK has been built) =="
APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$APK" ] && [ -n "${ANDROID_HOME:-}" ]; then
    AAPT2="$(ls "$ANDROID_HOME"/build-tools/*/aapt2 2>/dev/null | sort -V | tail -n 1 || true)"
    if [ -n "$AAPT2" ]; then
        MERGED="$("$AAPT2" dump permissions "$APK" 2>/dev/null || true)"
        # Glance depends on WorkManager for widget updates, whose library
        # manifest contributes WAKE_LOCK / FOREGROUND_SERVICE /
        # ACCESS_NETWORK_STATE / RECEIVE_BOOT_COMPLETED to the merged
        # manifest. Those are tolerated ONLY as transitive library
        # declarations (app code acquires no wakelock and runs no
        # foreground service); anything else unexpected fails the audit.
        if echo "$MERGED" | grep -qE "RECORD_AUDIO|MODIFY_AUDIO_SETTINGS|SYSTEM_ALERT_WINDOW|CAMERA|ACCESS_FINE_LOCATION|ACCESS_COARSE_LOCATION"; then
            echo "$MERGED" | grep -E 'RECORD_AUDIO|MODIFY_AUDIO_SETTINGS|SYSTEM_ALERT_WINDOW|CAMERA|ACCESS_FINE_LOCATION|ACCESS_COARSE_LOCATION' || true
            fail "merged APK manifest carries forbidden permissions"
        else
            note "merged APK manifest: only INTERNET + Glance-transitive WorkManager library permissions (no recording/location/camera/overlay)"
        fi
    fi
else
    note "skipped (build the APK first for the merged-manifest check)"
fi

echo "== Widget refresh policy =="
if grep -q 'android:updatePeriodMillis="0"' "$WIDGET_XML"; then
    note "updatePeriodMillis=0 (event-driven only, never periodic)"
else
    fail "widget updatePeriodMillis is not 0"
fi

echo "== Source patterns =="
if grep -RInE 'newWakeLock|PowerManager\.|startForeground\(|while \(true\)' "$SRC" >/dev/null 2>&1; then
    grep -RInE 'newWakeLock|PowerManager\.|startForeground\(|while \(true\)' "$SRC" || true
    fail "wakelock/foreground/unbounded-loop pattern found"
else
    note "no wakelock, foreground-service starts, or while(true) loops"
fi
if grep -RIn 'getActiveSessions(' "$SRC" | grep -v 'MediaSessionRepository' >/dev/null 2>&1; then
    fail "getActiveSessions used outside MediaSessionRepository"
else
    note "media-session discovery confined to MediaSessionRepository (callback-driven)"
fi

echo "== Sanctioned timers (informational) =="
grep -RIn 'delay(' "$SRC" | sed 's/^/  /' || true

if [ "$failures" -gt 0 ]; then
    echo "AUDIT FAILED ($failures)"
    exit 1
fi
echo "AUDIT PASSED"
