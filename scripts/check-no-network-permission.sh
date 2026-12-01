#!/usr/bin/env bash
# Fails if the given APK requests any network permission.
# The app must work fully offline: this check runs on the final APK, after all library manifests are merged.
set -euo pipefail

apk="${1:?usage: $0 path/to/app.apk}"

build_tools_dir="$(find "${ANDROID_HOME:?ANDROID_HOME is not set}/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)"
aapt2="${build_tools_dir}/aapt2"

permissions="$("${aapt2}" dump permissions "${apk}")"
echo "Permissions requested by ${apk}:"
echo "${permissions}"

forbidden='android\.permission\.(INTERNET|ACCESS_NETWORK_STATE|ACCESS_WIFI_STATE|CHANGE_NETWORK_STATE|CHANGE_WIFI_STATE)'
if echo "${permissions}" | grep -Eq "${forbidden}"; then
    echo "::error::The APK requests a network permission. The app must stay fully offline."
    exit 1
fi
echo "OK: no network permission in the final APK."
