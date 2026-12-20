#!/usr/bin/env bash
# Reproducible source build of veil-core Android JNI libraries (shared by release CI and F-Droid).
set -euo pipefail

SRC="${1:?path to veil-core source checkout}"
OUT="${2:?output jniLibs dir}"
ABIS="${3:-armeabi-v7a,arm64-v8a,x86_64}"

SRC="$(cd "$SRC" && pwd)"
mkdir -p "$OUT"
OUT="$(cd "$OUT" && pwd)"

: "${ANDROID_NDK_HOME:?ANDROID_NDK_HOME must be set}"
export PATH="$HOME/.cargo/bin:$PATH"
export CARGO_HOME="${CARGO_HOME:-$HOME/.cargo}"
export CARGO_INCREMENTAL=0
export TZ=UTC
export LC_ALL=C
export ZERO_AR_DATE=1
export SOURCE_DATE_EPOCH=0
export RYNET_NIGHTLY=disabled

# Inject deterministic path remapping and strip ELF build-id inside the checkout's build-android.sh.
REMAP="-C debuginfo=0 -C link-arg=-Wl,--build-id=none --remap-path-prefix=${SRC}=/src --remap-path-prefix=${CARGO_HOME}=/cargo --remap-path-prefix=${ANDROID_NDK_HOME}=/ndk"
if ! grep -q "build-id=none" "$SRC/build-android.sh"; then
  sed -i "s|pack-dyn-relocs=android\"|pack-dyn-relocs=android ${REMAP}\"|" "$SRC/build-android.sh"
fi

export API=24
bash "$SRC/build-android.sh" "$OUT" "$ABIS"
