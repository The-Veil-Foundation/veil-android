#!/usr/bin/env bash
# Download the pinned veil-core Android JNI libraries (or build from a local checkout).
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
version="${VEIL_CORE_VERSION:-0.2.8}"
repo="${VEIL_CORE_REPO:-The-Veil-Foundation/veil-core}"
asset="veil-core-android-jniLibs.zip"
pinned_sha256="6f36e2c66bf853e493e7614a4bb3f29d45b0b908a73284535414d2d1063936b0"
output="$root/composeApp/build/generated/veilJniLibs"
stamp="$output/.veil-core-stamp"
abis=(arm64-v8a armeabi-v7a x86_64)

if [[ -n "${VEIL_CORE_DIR:-}" ]]; then
    export API=24
    bash "$VEIL_CORE_DIR/build-android.sh" "$output" armeabi-v7a,arm64-v8a,x86_64
    rm -f "$stamp"
    exit 0
fi

expected_stamp="${repo}@v${version}"
if [[ "$version" == "0.2.8" && "$repo" == "The-Veil-Foundation/veil-core" ]]; then
    expected_stamp="${expected_stamp} ${pinned_sha256}"
fi

all_present=true
for abi in "${abis[@]}"; do
    [[ -f "$output/$abi/librynet.so" ]] || { all_present=false; break; }
done
if $all_present && [[ -f "$stamp" && "$(<"$stamp")" == "$expected_stamp" ]]; then
    exit 0
fi

sha256_of() {
    if command -v sha256sum >/dev/null 2>&1; then
        sha256sum "$1" | awk '{ print $1 }'
    else
        shasum -a 256 "$1" | awk '{ print $1 }'
    fi
}

base_url="https://github.com/${repo}/releases/download/v${version}"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

echo "Fetching ${asset} (v${version}) from ${repo}..."
curl -fsSL --retry 3 "${base_url}/${asset}" -o "${tmp}/${asset}"

if [[ "$version" == "0.2.8" && "$repo" == "The-Veil-Foundation/veil-core" ]]; then
    expected="$pinned_sha256"
else
    curl -fsSL --retry 3 "${base_url}/SHA256SUMS" -o "${tmp}/SHA256SUMS"
    expected="$(awk -v f="$asset" '$2 == f { print $1; exit }' "${tmp}/SHA256SUMS")"
    if [[ -z "$expected" ]]; then
        echo "ERROR: ${asset} not found in SHA256SUMS" >&2
        exit 1
    fi
fi

actual="$(sha256_of "${tmp}/${asset}")"
if [[ "$actual" != "$expected" ]]; then
    echo "ERROR: SHA-256 mismatch for ${asset} (expected ${expected}, got ${actual})" >&2
    exit 1
fi

rm -rf "$output"
mkdir -p "$output"
unzip -oq "${tmp}/${asset}" -d "$output"
for abi in "${abis[@]}"; do
    [[ -f "$output/$abi/librynet.so" ]] || { echo "ERROR: missing $abi/librynet.so in ${asset}" >&2; exit 1; }
done
printf '%s\n' "$expected_stamp" > "$stamp"
echo "Installed veil-core Android libraries (v${version}, sha256 verified)."
