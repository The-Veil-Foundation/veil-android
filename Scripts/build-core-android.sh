#!/usr/bin/env bash
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
source_dir="$root/build/veil-native/veil-core-main"
output="$root/composeApp/build/generated/veilJniLibs"
archive="$root/CoreBridge/veil-core-aa57fbe.zip"
mkdir -p "$(dirname "$source_dir")"
# Preserve Cargo's source timestamps between standalone and Gradle builds.
stamp="$source_dir/.android-inputs"
inputs=$(sha256sum "$archive" "$root/CoreBridge/"{android.patch,sharing.rs,proxy_auth.rs} "$root/Scripts/build-core-android.sh")
if [[ ! -f "$stamp" || $(<"$stamp") != "$inputs" ]]; then
    rm -f "$stamp"
    unzip -oq "$archive" -d "$(dirname "$source_dir")"
    patch --silent -d "$source_dir" -p1 < "$root/CoreBridge/android.patch"
    cp "$root/CoreBridge/sharing.rs" "$source_dir/rv-android/src/sharing.rs"
    cp "$root/CoreBridge/proxy_auth.rs" "$source_dir/rv-desktop/src/proxy_auth.rs"
    printf '%s\n' "$inputs" > "$stamp"
fi
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-${ANDROID_HOME:-$HOME/Android/Sdk}/ndk/29.0.14206865}"
export API=24
bash "$source_dir/build-android.sh" "$output" armeabi-v7a,arm64-v8a,x86_64
