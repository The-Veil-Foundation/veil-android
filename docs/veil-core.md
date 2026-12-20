# veil-core for Android

Android now uses the upstream `The-Veil-Foundation/veil-core` release directly,
with no local patch queue or vendored source archive.

`Scripts/fetch-veil-core.sh` downloads `veil-core-android-jniLibs.zip` for the
pinned release (`v0.2.4`, SHA-256
`e014f397da45a02eb0b0041f67ca18f8f0c0347b9f4bc736b7c49e92aa0b2b7e`), verifies
the digest, and extracts `librynet.so` for `arm64-v8a`, `armeabi-v7a`, and
`x86_64` into `composeApp/build/generated/veilJniLibs/<abi>/`.

The Gradle `preBuild` task runs the script automatically:

```sh
./gradlew :composeApp:assembleDebug
```

To build against a local `veil-core` checkout instead, set `VEIL_CORE_DIR`
(requires Rust Android targets and Android NDK):

```sh
VEIL_CORE_DIR=../veil-core bash Scripts/fetch-veil-core.sh
```

The upstream release already includes Android hotspot proxy authentication,
Shizuku test TUN sharing, traffic totals, outbound conversion, `.dat` geo
loading, source-port routing, and the `v0.2.4` GET ping EOF fix.

## Verification

```sh
./gradlew :composeApp:desktopTest :composeApp:assembleDebug
unzip -l composeApp/build/outputs/apk/debug/*.apk | grep 'lib/.*\.so'
```

On an Android device, check VPN permission, DNS, TCP/ICMP/HEAD/GET ping modes
(including cancel mid-run), a server switch, pause/resume, a Wi-Fi to mobile
handoff, traffic counters, and hotspot sharing.
