#!/usr/bin/env bash
set -euo pipefail

if [[ -n "${JAVA_HOME:-}" ]]; then
    export PATH="$JAVA_HOME/bin:$PATH"
fi

APK="${1:?usage: verify-release-apk.sh <apk> [expected-version] [expected-version-code] [expected-cert-sha256]}"
EXPECTED_VERSION="${2:-}"
EXPECTED_CODE="${3:-}"
EXPECTED_CERT="${4:-${MNOTE_RELEASE_CERT_SHA256:-}}"
if [[ -z "$EXPECTED_CERT" && -f "$HOME/.mnote/release-cert.sha256" ]]; then
    EXPECTED_CERT="$(cat "$HOME/.mnote/release-cert.sha256")"
fi

if [[ ! -f "$APK" ]]; then
    echo "APK not found: $APK" >&2
    exit 1
fi

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
BUILD_TOOLS="${BUILD_TOOLS:-$(find "$SDK/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)}"
AAPT2="$BUILD_TOOLS/aapt2"
APKSIGNER="$BUILD_TOOLS/apksigner"
ZIPALIGN="$BUILD_TOOLS/zipalign"
UNZIP="${UNZIP:-unzip}"

for tool in "$AAPT2" "$APKSIGNER" "$ZIPALIGN"; do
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
version_name="$(sed -n "s/.*versionName='\\([^']*\\)'.*/\\1/p" <<<"$package_line")"
version_code="$(sed -n "s/.*versionCode='\\([^']*\\)'.*/\\1/p" <<<"$package_line")"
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

"$ZIPALIGN" -c -P 16 4 "$APK" >/dev/null || {
    echo "APK is not aligned for 16 KB page sizes" >&2
    exit 1
}
if command -v readelf >/dev/null 2>&1; then
    libdir="$(mktemp -d)"
    trap 'rm -rf "$libdir"' EXIT
    "$UNZIP" -q "$APK" 'lib/*.so' -d "$libdir"
    while IFS= read -r so; do
        aligns="$(readelf -lW "$so" | awk '/LOAD/{print $NF}' | sort -u)"
        if [[ -z "$aligns" ]]; then
            echo "Could not inspect ELF load alignment: $so" >&2
            exit 1
        fi
        while IFS= read -r align; do
            if (( align < 16384 )); then
                echo "ELF is not 16 KB aligned (LOAD $align): $so" >&2
                exit 1
            fi
        done <<<"$aligns"
    done < <(find "$libdir" -name '*.so' | sort)
fi

signer="$("$APKSIGNER" verify --verbose --print-certs "$APK")"
signer_dn="$(sed -n -E 's/^(Signer #1|V[0-9]+ Signer): certificate DN: //p' <<<"$signer" | head -1)"
if [[ -z "$signer_dn" || "$signer_dn" == *"CN=Android Debug"* ]]; then
    echo "Release APK is debug-signed or missing a signer: ${signer_dn:-none}" >&2
    exit 1
fi
cert_sha256="$(sed -n -E 's/^(Signer #1|V[0-9]+ Signer): certificate SHA-256 digest: //p' <<<"$signer" | head -1 | tr -d ':' | tr '[:lower:]' '[:upper:]')"
if [[ -n "$EXPECTED_CERT" ]]; then
    expected_normalized="$(printf '%s' "$EXPECTED_CERT" | tr -d ':' | tr '[:lower:]' '[:upper:]')"
    if [[ "$cert_sha256" != "$expected_normalized" ]]; then
        echo "Unexpected signing certificate: $cert_sha256" >&2
        echo "Expected: $expected_normalized" >&2
        exit 1
    fi
fi

size_bytes="$(stat -c%s "$APK")"
max_bytes=$((120 * 1024 * 1024))
if (( size_bytes > max_bytes )); then
    echo "APK is unexpectedly large: $size_bytes bytes" >&2
    exit 1
fi

echo "Verified production release APK"
echo "  package:        dev.mnote.app"
echo "  version:        $version_name ($version_code)"
echo "  ABIs:           arm64-v8a, armeabi-v7a"
echo "  16 KB aligned:  yes (zipalign + ELF LOAD)"
echo "  signer:         $signer_dn"
echo "  certificate:    $cert_sha256"
echo "  size:           $size_bytes bytes"
echo "  sha256:         $(sha256sum "$APK" | cut -d' ' -f1)"
