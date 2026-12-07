#!/usr/bin/env bash
# Agent/developer debug collector for lyrics-M3E (see docs/DEBUGGING.md).
#
# Subcommands:
#   info       Device + app identity (devices, model, Android version,
#              installed package version, pid, notification-access state).
#   crashes    Print the latest on-device crash report (files/crashes/
#              latest_crash.txt via run-as; requires a debuggable build).
#   pull       Pull all crash reports into build/agent-debug/crashes-<ts>/.
#   logcat     Dump the app process logcat buffer to
#              build/agent-debug/logcat-<ts>.txt and print its path.
#   bugreport  Capture a full adb bugreport zip (slow; several minutes).
#
# Runs inside the Nix shell (auto re-exec via nix develop when
# ANDROID_HOME is unset). Needs a connected adb device/emulator.
set -euo pipefail
cd "$(dirname "$0")/.."

if [[ -z "${ANDROID_HOME:-}" && "${DEBUG_IN_NIX:-}" != "1" ]]; then
    if command -v nix >/dev/null 2>&1; then
        exec nix develop --command env DEBUG_IN_NIX=1 bash scripts/debug.sh "$@"
    fi
    echo "error: not inside the Nix dev shell — run via 'nix develop' or install nix" >&2
    exit 1
fi

PKG="${LYRICSM3E_PACKAGE:-io.github.standardisedcomputing.lyricsm3e}"
OUT_DIR="build/agent-debug"
CRASH_DIR_REMOTE="files/crashes"

require_adb() {
    if ! command -v adb >/dev/null 2>&1; then
        echo "error: adb not found (expected platform-tools from the Nix shell)" >&2
        exit 1
    fi
    if ! adb get-state >/dev/null 2>&1; then
        echo "error: no adb device/emulator connected (adb devices):" >&2
        adb devices >&2 || true
        exit 1
    fi
}

timestamp() {
    date +%Y%m%d-%H%M%S
}

usage() {
    sed -n '2,16p' "$0" | sed 's/^# \{0,1\}//'
}

cmd_info() {
    require_adb
    echo "== adb devices =="
    adb devices -l
    echo
    echo "== device =="
    echo "model:   $(adb shell getprop ro.product.model 2>/dev/null | tr -d '\r')"
    echo "android: $(adb shell getprop ro.build.version.release 2>/dev/null | tr -d '\r') (SDK $(adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r'))"
    echo
    echo "== app ($PKG) =="
    local pid
    pid="$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r' || true)"
    echo "pid: ${pid:-not running}"
    adb shell dumpsys package "$PKG" 2>/dev/null \
        | grep -E 'versionCode|versionName|firstInstallTime|lastUpdateTime' | head -4 || \
        echo "package not installed (or dumpsys unavailable)"
    echo
    echo "== notification listeners (secure setting) =="
    adb shell settings get secure enabled_notification_listeners 2>/dev/null \
        | tr -d '\r' || echo "unavailable"
}

cmd_crashes() {
    require_adb
    echo "== latest crash report ($PKG) ==" >&2
    adb exec-out run-as "$PKG" cat "$CRASH_DIR_REMOTE/latest_crash.txt" 2>/dev/null \
        && return 0
    echo "error: could not read latest_crash.txt via run-as." >&2
    echo "Causes: app not installed, no crash recorded yet, or the installed" >&2
    echo "build is not debuggable. Inventory via run-as:" >&2
    adb shell run-as "$PKG" ls -la "$CRASH_DIR_REMOTE" >&2 2>&1 || true
    return 1
}

cmd_pull() {
    require_adb
    local dest="$OUT_DIR/crashes-$(timestamp)"
    mkdir -p "$dest"
    if adb exec-out run-as "$PKG" tar -cf - -C files crashes 2>/dev/null | tar -xf - -C "$dest" 2>/dev/null \
        && [[ -n "$(find "$dest" -name 'crash_*.txt' -o -name 'latest_crash.txt' 2>/dev/null)" ]]; then
        echo "crash reports pulled to $dest/"
        find "$dest" -type f | sort
        return 0
    fi
    echo "error: pull failed (see docs/DEBUGGING.md; try '$0 crashes')" >&2
    return 1
}

cmd_logcat() {
    require_adb
    mkdir -p "$OUT_DIR"
    local pid out
    pid="$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r' || true)"
    out="$OUT_DIR/logcat-$(timestamp).txt"
    if [[ -n "${pid:-}" ]]; then
        echo "capturing logcat for pid $pid -> $out"
        adb logcat -d --pid="$pid" -v time >"$out" 2>/dev/null || true
    else
        echo "app not running; dumping recent buffer filtered by package tag lines -> $out"
        adb logcat -d -v time >"$out" 2>/dev/null || true
        echo "note: full buffer dumped because pidof was empty; filter locally (grep $PKG)."
    fi
    echo "$out ($(wc -l <"$out") lines)"
}

cmd_bugreport() {
    require_adb
    mkdir -p "$OUT_DIR"
    local out="$OUT_DIR/bugreport-$(timestamp).zip"
    echo "capturing full bugreport -> $out (this can take several minutes)"
    adb bugreport "$out"
    echo "$out"
}

COMMAND="${1:-info}"
case "$COMMAND" in
    info) cmd_info ;;
    crashes|crash) cmd_crashes ;;
    pull) cmd_pull ;;
    logcat) cmd_logcat ;;
    bugreport) cmd_bugreport ;;
    -h|--help|help) usage ;;
    *)
        echo "error: unknown subcommand '$COMMAND'" >&2
        usage >&2
        exit 1
        ;;
esac
