#!/usr/bin/env bash
# Runs the Gradle wrapper with AGP 9's aapt2 override pointed at the Nix
# SDK's patched aapt2 when ANDROID_HOME provides one (the binary AGP
# downloads from Maven cannot exec on NixOS). Outside Nix it degrades to
# a plain ./gradlew invocation.
set -euo pipefail
cd "$(dirname "$0")/.."

args=()
if [[ -n "${ANDROID_HOME:-}" ]]; then
  aapt2="$(ls "$ANDROID_HOME"/build-tools/*/aapt2 2>/dev/null | sort -V | tail -n 1 || true)"
  if [[ -n "$aapt2" ]]; then
    args+=("-Pandroid.aapt2FromMavenOverride=$aapt2")
  fi
fi

exec ./gradlew "${args[@]}" "$@"
