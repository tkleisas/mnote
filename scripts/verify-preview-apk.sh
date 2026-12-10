#!/usr/bin/env bash
set -euo pipefail

APK="${1:?usage: verify-preview-apk.sh <apk> [expected-version] [expected-version-code]}"
EXPECTED_VERSION="${2:-}"
EXPECTED_CODE="${3:-}"

if [[ ! -f "$APK" ]]; then
    echo "APK not found: $APK" >&2
    exit 1
fi

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
BUILD_TOOLS="${BUILD_TOOLS:-$(find "$SDK/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)}"
AAPT2="$BUILD_TOOLS/aapt2"
APKSIGNER="$BUILD_TOOLS/apksigner"
UNZIP="${UNZIP:-unzip}"

for tool in "$AAPT2" "$APKSIGNER"; do
    if [[ ! -x "$tool" ]]; then
        echo "Required Android build tool not found: $tool" >&2
        exit 1
    fi
done

badging="$("$AAPT2" dump badging "$APK")"
package_line="$(grep -m1 "^package:" <<<"$badging")"
if [[ "$package_line" != *"name='dev.mnote.app'"* ]]; then
    echo "Unexpected package: $package_line" >&2
    exit 1
fi
version_name="$(sed -n "s/.*versionName='\([^']*\)'.*/\1/p" <<<"$package_line")"
version_code="$(sed -n "s/.*versionCode='\([^']*\)'.*/\1/p" <<<"$package_line")"
if [[ -n "$EXPECTED_VERSION" && "$version_name" != "$EXPECTED_VERSION" ]]; then
    echo "Expected version $EXPECTED_VERSION, found $version_name" >&2
    exit 1
fi
if [[ -n "$EXPECTED_CODE" && "$version_code" != "$EXPECTED_CODE" ]]; then
    echo "Expected versionCode $EXPECTED_CODE, found $version_code" >&2
    exit 1
fi

native_code="$(grep -m1 "^native-code:" <<<"$badging" || true)"
if [[ "$native_code" != *"'arm64-v8a'"* || "$native_code" != *"'armeabi-v7a'"* ]]; then
    echo "Unexpected native ABIs: ${native_code:-none}" >&2
    exit 1
fi
if [[ "$native_code" == *"'x86'"* || "$native_code" == *"'x86_64'"* ]]; then
    echo "Debug-only x86 libraries are present: $native_code" >&2
    exit 1
fi

entries="$("$UNZIP" -Z1 "$APK")"
if grep -qE '^lib/x86(_64)?/' <<<"$entries"; then
    echo "x86 native libraries are present" >&2
    exit 1
fi
if grep -qE '\.onnx$' <<<"$entries"; then
    echo "ONNX model weights must not be bundled" >&2
    exit 1
fi
if grep -qE 'META-INF/androidx\.compose\.ui_ui-tooling\.version' <<<"$entries"; then
    echo "Compose debug tooling is present; this looks like a debug build" >&2
    exit 1
fi

signer="$("$APKSIGNER" verify --print-certs "$APK")"
if ! grep -q "CN=Android Debug" <<<"$signer"; then
    echo "Preview APK is not signed with the debug certificate" >&2
    exit 1
fi

size_bytes="$(stat -c%s "$APK")"
max_bytes=$((120 * 1024 * 1024))
if (( size_bytes > max_bytes )); then
    echo "APK is unexpectedly large: $size_bytes bytes" >&2
    exit 1
fi

echo "Verified preview APK"
echo "  package:      dev.mnote.app"
echo "  version:      $version_name ($version_code)"
echo "  ABIs:         arm64-v8a, armeabi-v7a"
echo "  signer:       Android Debug"
echo "  size:         $size_bytes bytes"
echo "  sha256:       $(sha256sum "$APK" | cut -d' ' -f1)"
