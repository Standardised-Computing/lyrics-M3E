#!/usr/bin/env bash
# Reusable Paparazzi vision-test driver for lyrics-M3E.
#
# Subcommands:
#   record   Regenerate golden PNGs (recordPaparazziDebug). Extra args are
#            passed through to Gradle, e.g.:
#              scripts/screenshots.sh record --tests "*ScreenshotTest.playerPlaying*"
#   verify   Run unit tests + Paparazzi verification against committed goldens.
#   sync     Copy goldens from app/src/test/snapshots/images to
#            docs/screenshots using the name map below (fails on unmapped
#            goldens so new screenshots get explicit README names).
#   list     Show the golden -> docs/screenshots mapping and what exists.
#   all      record + sync + verify (default when no subcommand is given).
#
# Everything runs off-screen (Paparazzi/layoutlib on the JVM) inside the
# Nix dev shell; if ANDROID_HOME is unset the script re-execs itself via
# `nix develop` so it can be run from any shell.
set -euo pipefail
cd "$(dirname "$0")/.."

if [[ -z "${ANDROID_HOME:-}" && "${SCREENSHOTS_IN_NIX:-}" != "1" ]]; then
    if command -v nix >/dev/null 2>&1; then
        exec nix develop --command env SCREENSHOTS_IN_NIX=1 bash scripts/screenshots.sh "$@"
    fi
    echo "error: not inside the Nix dev shell — run via 'nix develop' or install nix" >&2
    exit 1
fi

# Golden file name (Paparazzi) -> README/docs file name.
declare -A SCREENSHOT_MAP=(
    ["io.github.standardisedcomputing.lyricsm3e.ui_ScreenshotTest_onboarding.png"]="onboarding.png"
    ["io.github.standardisedcomputing.lyricsm3e.ui_ScreenshotTest_settings.png"]="settings.png"
    ["io.github.standardisedcomputing.lyricsm3e.ui_ScreenshotTest_playerPlaying.png"]="player.png"
    ["io.github.standardisedcomputing.lyricsm3e.ui_ScreenshotTest_playerNoAccess.png"]="player-no-access.png"
    ["io.github.standardisedcomputing.lyricsm3e.ui_ScreenshotTest_playerDark.png"]="lyrics-dark.png"
    ["io.github.standardisedcomputing.lyricsm3e.ui_ScreenshotTest_widgetOnHomeScreen.png"]="widget-home-screen.png"
)

GOLDEN_DIR="app/src/test/snapshots/images"
DOCS_DIR="docs/screenshots"

usage() {
    sed -n '2,20p' "$0" | sed 's/^# \{0,1\}//'
}

list_screenshots() {
    echo "Golden -> docs mapping:"
    local golden docs
    for golden in $(printf '%s\n' "${!SCREENSHOT_MAP[@]}" | sort); do
        docs="${SCREENSHOT_MAP[$golden]}"
        local golden_state="missing" docs_state="missing"
        [[ -f "$GOLDEN_DIR/$golden" ]] && golden_state="present"
        [[ -f "$DOCS_DIR/$docs" ]] && docs_state="present"
        printf '  %-90s golden=%-7s docs=%-7s (%s)\n' "$golden" "$golden_state" "$docs_state" "$docs"
    done
}

sync_docs() {
    mkdir -p "$DOCS_DIR"
    local failures=0
    local golden docs
    for golden in "${!SCREENSHOT_MAP[@]}"; do
        docs="${SCREENSHOT_MAP[$golden]}"
        if [[ ! -f "$GOLDEN_DIR/$golden" ]]; then
            echo "error: golden missing: $GOLDEN_DIR/$golden (run: $0 record)" >&2
            failures=$((failures + 1))
            continue
        fi
        cp "$GOLDEN_DIR/$golden" "$DOCS_DIR/$docs"
        echo "synced $docs"
    done

    # Any golden not in the map must be named explicitly before it can ship.
    local file base
    for file in "$GOLDEN_DIR"/*.png; do
        [[ -e "$file" ]] || continue
        base="$(basename "$file")"
        if [[ -z "${SCREENSHOT_MAP[$base]:-}" ]]; then
            echo "error: unmapped golden '$base' — add it to SCREENSHOT_MAP in $0" >&2
            failures=$((failures + 1))
        fi
    done

    if [[ "$failures" -gt 0 ]]; then
        echo "sync failed with $failures error(s)" >&2
        exit 1
    fi
    echo "docs screenshots up to date in $DOCS_DIR/"
}

record() {
    ./scripts/gradle-nix.sh :app:recordPaparazziDebug --console=plain "$@"
}

verify() {
    ./scripts/gradle-nix.sh :app:testDebugUnitTest :app:verifyPaparazziDebug --console=plain "$@"
}

COMMAND="${1:-all}"
if [[ $# -gt 0 ]]; then
    shift
fi

case "$COMMAND" in
    record)
        record "$@"
        ;;
    verify)
        verify "$@"
        ;;
    sync)
        sync_docs
        ;;
    list)
        list_screenshots
        ;;
    all)
        record "$@"
        sync_docs
        verify
        ;;
    -h|--help|help)
        usage
        ;;
    *)
        echo "error: unknown subcommand '$COMMAND'" >&2
        usage >&2
        exit 1
        ;;
esac
