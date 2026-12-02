# SIPster

Cross-platform SIP/VoIP softphone for **Android (`arm64-v8a`)**, **Linux**, and **Windows/macOS** built with **Kotlin + Compose Multiplatform (Material 3 Expressive)** and a native **Rust (`sipral` + `tokio` + `cpal` + `uniffi`)** SIP/RTP media engine.

## Features

- **Native Rust SIP & RTP Core**: UDP/TCP SIP signaling, RFC 3263 SRV lookup, Opus wideband & G.711 PCMU/PCMA codecs, STUN, hold/resume, blind transfer, RFC 2833/4733 DTMF, WAV call recording, and live MOS/jitter/RTT telemetry.
- **Material 3 Expressive UI**: Adaptive mobile (`< 600dp`) and desktop (`>= 600dp`) layouts with dark/light themes, Recents grouping, T9 dialpad & URI dialing, call statistics, and Settings.
- **AmarIP Integration**: Live balance display, dashboard stats, server CDRs, and dynamic BDT call-rate estimation.
- **Android Native Integration**: 20 ms `AudioRecord`/`AudioTrack` bridge with hardware AEC/NS and Bluetooth/USB/Speaker routing (`SipAudioEngine`), foreground call service with incoming full-screen intent (`SipCallService`), self-managed Telecom `ConnectionService`, network switch rebinding (`SipNetworkMonitor`), and `ContactsContract` + `CallLog` sync.
- **Desktop Integration**: Automatic native library extraction (`NativeLibraryLoader`), `cpal` audio device selection, and system tray status/controls (`DesktopTray`).

## Prerequisites

- **JDK 21**
- **Rust** toolchain (`stable`, plus `aarch64-linux-android` target for Android)
- **Android SDK 36** & **Android NDK 27** (`ANDROID_NDK_HOME` or `$ANDROID_HOME/ndk/27.0.12077973`)
- On Linux: `libasound2-dev`, `pkg-config`, and `cmake`

## Build & Test

1. **Build Rust native libraries & generate UniFFI Kotlin bindings:**
   ```bash
   ./scripts/build-rust.sh
   ```
2. **Run Rust tests:**
   ```bash
   (cd rust-core && cargo test)
   ```
3. **Run Desktop tests or launch the Desktop app:**
   ```bash
   ./gradlew :composeApp:desktopTest
   ./gradlew :composeApp:run
   ```
4. **Build Android APKs:**
   ```bash
   ./gradlew :composeApp:assembleDebug
   ./gradlew :composeApp:assembleRelease
   ```

## GitHub Release

See [.github/RELEASE_SIGNING.md](.github/RELEASE_SIGNING.md) for signing configuration. Releases are built and published exclusively via GitHub Actions (`.github/workflows/release.yml`):

```bash
./scripts/release.sh v1.0.0
```

Or re-trigger an existing version via `workflow_dispatch`:

```bash
./scripts/release.sh v1.0.0 --dispatch
```
