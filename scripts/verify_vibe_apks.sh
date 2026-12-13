#!/usr/bin/env bash
set -euo pipefail

build_tools="$(find "$ANDROID_HOME/build-tools" -type f -name apksigner | sort -V | tail -n 1)"
aapt="$(dirname "$build_tools")/aapt"
if [[ ! -x "$build_tools" || ! -x "$aapt" ]]; then
    echo "::error::Android build tools were unavailable on the verification runner."
    exit 1
fi

certificate() {
    local apk="$1" report digest
    report="$("$build_tools" verify --min-sdk-version 24 --print-certs "$apk")" || return
    digest="$(awk 'tolower($0) ~ /certificate sha-256 digest:/ { sub(/^.*digest:[[:space:]]*/, ""); print; exit }' <<< "$report")"
    digest="$(tr -d '[:space:]:' <<< "$digest")"
    if [[ ! "$digest" =~ ^[[:xdigit:]]{64}$ ]]; then
        echo "::error::Could not read the signing certificate from $apk" >&2
        printf '%s\n' "$report" >&2
        return 1
    fi
    printf '%s\n' "$digest"
}

signer=""
for suffix in "" "-chroot" "-x86_64"; do
    apk="output/Vibe-v$VIBE_VERSION$suffix.apk"
    badging="$("$aapt" dump badging "$apk")"
    package="$(awk -F "'" '/^package: name=/{print $2; exit}' <<< "$badging")"
    label="$(awk -F "'" '/^application-label:/{print $2; exit}' <<< "$badging")"
    printf '%s package=%s label=%s\n' "$apk" "$package" "$label"
    if [[ "$package" != ai.vibeapp || "$label" != Vibe ]]; then
        echo "::error::Unexpected identity for $apk"
        exit 1
    fi
    digest="$(certificate "$apk")"
    if [[ -z "$signer" ]]; then
        signer="$digest"
    elif [[ "$signer" != "$digest" ]]; then
        echo "::error::The Vibe variants disagree on their signing certificate."
        exit 1
    fi
done

if [[ -f "$1" ]]; then
    previous="$(python3 scripts/release_version.py name "$1")"
    gh release download "vibe-v$previous" --repo "$RELEASE_REPO" \
        -p "Vibe-v$previous.apk" -O "$RUNNER_TEMP/installed-vibe.apk"
    if [[ "$(certificate "$RUNNER_TEMP/installed-vibe.apk")" != "$signer" ]]; then
        echo "::error::The new build cannot update the published Vibe APK with its current signing certificate."
        exit 1
    fi
fi
