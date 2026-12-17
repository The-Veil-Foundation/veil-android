# veil-core for Android

The pinned source archive is from The Veil Foundation's veil-core commit
`aa57fbe4efaa53e0884dbfc42b5f0d63ad500b3e`. It includes upstream attribution,
the GPL-3.0-or-later license and Cargo.lock. Its SHA-256 digest is
`8055fdd6c1887ebf724fd7e48cd42d3e2c1873c65a2252cffa1428d401cd9f6a`.

On Linux x86-64, install JDK 21, Android SDK 36, NDK 29.0.14206865 and Rust with the
Android standard libraries. The Gradle Android build compiles rv-android for all
three supported ABIs and packages librynet.so.

```sh
rustup target add armv7-linux-androideabi aarch64-linux-android x86_64-linux-android
./gradlew :composeApp:assembleDebug
```

To build only the JNI libraries, run `bash Scripts/build-core-android.sh`. Set
`ANDROID_NDK_HOME` if building outside Gradle with a custom NDK location.
The generated files are in `composeApp/build/generated/veilJniLibs/<abi>/`.

The Android patch adds authenticated hotspot listeners and a Shizuku test TUN
to the active engine, exposes traffic totals and outbound conversion to Kotlin,
and reuses the upstream .dat reader. Android owns the original TUN descriptor
and Rust owns a duplicate until the tunnel stops.

The app passes its routing rules in the native profile. The adapter rejects
source IP/port rules, inversion, external rule sets and Clash-mode predicates.

## Verification

Run the Kotlin tests and build a universal debug APK from the project root.
The native build prepares the patched Cargo workspace used by the Rust tests.

```sh
./gradlew :composeApp:assembleDebug :composeApp:testDebugUnitTest :composeApp:desktopTest
cargo test --locked --lib --manifest-path build/veil-native/veil-core-main/Cargo.toml \
    -p rv-config -p rv-stats -p rv-rules -p rv-tun
cargo test --locked --lib --manifest-path build/veil-native/veil-core-main/Cargo.toml \
    -p rv-android --features plugins
unzip -l composeApp/build/outputs/apk/debug/*.apk | grep 'lib/.*\.so'
```

On an Android device, check VPN permission, DNS, a server switch, pause/resume,
a Wi-Fi to mobile handoff, traffic counters and hotspot sharing.
