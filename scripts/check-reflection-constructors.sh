#!/usr/bin/env bash
# Fails if a class that Android or a library creates by reflection lost its no-argument constructor in the
# final, optimized APK. R8 full mode does not keep that constructor unless a rule asks for it, and the app then
# fails only on the phone (this broke text recognition in v0.2.0: ML Kit could not start).
#
# Checked: every component registrar declared in the merged manifest (ML Kit / Firebase components), and the
# CameraX configuration provider. Each list must be non-empty, so that a change in the manifest format (or a
# library removed) breaks the check loudly instead of letting it pass without checking anything.
set -euo pipefail

apk="${1:?usage: $0 path/to/app.apk}"
apkanalyzer="${ANDROID_HOME:?ANDROID_HOME is not set}/cmdline-tools/latest/bin/apkanalyzer"

work="$(mktemp -d)"
trap 'rm -rf "${work}"' EXIT

"${apkanalyzer}" manifest print "${apk}" > "${work}/manifest.xml"
"${apkanalyzer}" dex packages --defined-only "${apk}" > "${work}/dex.txt"

# <meta-data android:name="com.google.firebase.components:CLASS" android:value="...ComponentRegistrar" />
registrars="$(
    { grep -o 'com\.google\.firebase\.components:[A-Za-z0-9_.$]*' "${work}/manifest.xml" || true; } \
        | sed 's/^com\.google\.firebase\.components://' | sort -u
)"
# <meta-data android:name="...DEFAULT_CONFIG_PROVIDER" android:value="CLASS" />
providers="$(
    { grep -A1 'DEFAULT_CONFIG_PROVIDER' "${work}/manifest.xml" || true; } \
        | { grep -o 'android:value="[^"]*"' || true; } | sed 's/^android:value="//; s/"$//' | sort -u
)"

if [ -z "${registrars}" ]; then
    echo "::error::No ML Kit component registrar found in the manifest: the check itself is broken."
    exit 1
fi
if [ -z "${providers}" ]; then
    echo "::error::No CameraX configuration provider found in the manifest: the check itself is broken."
    exit 1
fi

missing=0
while IFS= read -r class; do
    # Method lines of the dump start with "M", name the class in a column of their own and end with the method.
    # The class must match a whole column, so that a class whose name merely ends the same way does not count.
    if awk -v c="${class}" '
        $1 == "M" && $NF == "<init>()" { for (i = 2; i < NF; i++) if ($i == c) found = 1 }
        END { exit !found }' \
        "${work}/dex.txt"; then
        echo "OK: ${class}"
    else
        echo "::error::${class} has no no-argument constructor in the APK: add a keep rule in app/proguard-rules.pro."
        missing=1
    fi
done <<< "$(printf '%s\n%s\n' "${registrars}" "${providers}")"
exit "${missing}"
