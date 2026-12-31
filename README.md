<div align="center">
  <img src="composeApp/icons/sipster.png" alt="SIPster Logo" width="96" height="96" />

  # SIPster

  **A modern cross-platform SIP/VoIP softphone built with Kotlin, Compose Multiplatform (Material 3 Expressive), and a native Rust media engine.**

  <p>
    <img src="https://img.shields.io/badge/version-v3.0.0-1A5FD0?style=flat-square" alt="Version v3.0.0" />
    <img src="https://img.shields.io/badge/Android-arm64--v8a%20(API%2026%E2%80%9336)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android arm64-v8a" />
    <img src="https://img.shields.io/badge/Desktop-Linux%20%7C%20Windows%20%7C%20macOS-44474F?style=flat-square" alt="Desktop Platforms" />
    <img src="https://img.shields.io/badge/Rust-sipral%20%2B%20UniFFI-DEA584?style=flat-square&logo=rust&logoColor=black" alt="Rust Core" />
    <img src="https://img.shields.io/badge/UI-Material%203%20Expressive-6750A4?style=flat-square&logo=materialdesign&logoColor=white" alt="Material 3 Expressive" />
  </p>

  <p>
    <a href="#screenshots">Screenshots</a> &middot;
    <a href="#features">Features</a> &middot;
    <a href="#architecture">Architecture</a> &middot;
    <a href="#build--test">Build &amp; Test</a> &middot;
    <a href="#cicd--releases">Releases</a>
  </p>
</div>

---

SIPster pairs a low-latency **Rust SIP/RTP engine** (`sipral` + `tokio` + `cpal` + `uniffi`) with an adaptive **Kotlin + Compose Multiplatform** interface. It delivers native calling, call recording, live quality telemetry, carrier & SIP balance tracking, call scheduling, encrypted backups, and Material 3 home screen widgets across **Android (`arm64-v8a`)** and **Desktop (Linux, Windows, macOS)**.

## Screenshots

> Private phone numbers, contact names, Caller IDs, account balances, expiry dates, and server IP addresses have been replaced with placeholder demo values for privacy.

### In-Call UI & Home Screen Widgets

| Active Call UI | Android Home Screen Widgets |
| :---: | :---: |
| <img src="docs/screenshots/incallui.png" alt="Active Call UI" width="380" /> | <img src="docs/screenshots/widgets.png" alt="Android Home Screen Widgets" width="380" /> |

### Core Calling

| Recents | Contacts |
| :---: | :---: |
| <img src="docs/screenshots/01_recents.png" alt="Recents" width="340" /> | <img src="docs/screenshots/02_contacts.png" alt="Contacts" width="340" /> |

| Stats | Keypad |
| :---: | :---: |
| <img src="docs/screenshots/03_stats.png" alt="Stats" width="340" /> | <img src="docs/screenshots/04_keypad.png" alt="Keypad" width="340" /> |

### Balances, Scheduling & Audio

| Balances & Carrier Portals | Call Scheduler |
| :---: | :---: |
| <img src="docs/screenshots/05_balances.png" alt="Balances & Carrier Portals" width="340" /> | <img src="docs/screenshots/06_call_scheduler.png" alt="Call Scheduler" width="340" /> |

| Audio Codecs | Recordings |
| :---: | :---: |
| <img src="docs/screenshots/07_audio_codecs.png" alt="Audio Codecs" width="340" /> | <img src="docs/screenshots/08_recordings.png" alt="Recordings" width="340" /> |

### Diagnostics & Settings

| SIP Activity Log | Server Inspector |
| :---: | :---: |
| <img src="docs/screenshots/09_activity_log.png" alt="SIP Activity Log" width="340" /> | <img src="docs/screenshots/10_server_inspector.png" alt="Server Inspector" width="340" /> |

| Settings (Accounts & Audio) | Settings (Tools & System) |
| :---: | :---: |
| <img src="docs/screenshots/11_settings_accounts.png" alt="Settings - Accounts & Calling" width="340" /> | <img src="docs/screenshots/12_settings_tools.png" alt="Settings - Diagnostics & Tools" width="340" /> |

---

## Table of Contents

- [Screenshots](#screenshots)
- [Features](#features)
  - [Native Rust SIP & RTP Core](#native-rust-sip--rtp-core)
  - [Audio Codecs](#audio-codecs)
  - [Material 3 Expressive UI & Screens](#material-3-expressive-ui--screens)
  - [Balances, Billing & Carrier Portals](#balances-billing--carrier-portals)
  - [Android Native Integration](#android-native-integration)
  - [Android Home Screen Widgets](#android-home-screen-widgets)
  - [Desktop Integration](#desktop-integration)
  - [Security, Storage & Encrypted Backups](#security-storage--encrypted-backups)
- [Architecture](#architecture)
- [Prerequisites](#prerequisites)
- [Build & Test](#build--test)
- [Building on Termux (Android)](#building-on-termux-android)
- [CI/CD & Releases](#cicd--releases)

---

## Features

### Native Rust SIP & RTP Core

All SIP signaling, NAT traversal, RTP/RTCP media handling, and audio bridging run in [`rust-core/`](rust-core/) and communicate with Kotlin via Mozilla **UniFFI** (`0.33.0`):

- **Signaling & Transport**: UDP and TCP SIP signaling via [`sipral`](rust-core/Cargo.toml) (`1.3.2`) on a `tokio` multi-threaded runtime, with **RFC 3263 SRV** DNS lookup when no explicit port is provided.
- **NAT Traversal & Keep-Alive**: Minimal **RFC 5389 STUN** Binding client (`XOR-MAPPED-ADDRESS` preferred, `MAPPED-ADDRESS` fallback, 1.5 s budget) for private IPs, 25 s NAT keep-alives, 90 s NAT / 120 s default registration expiry, and automatic re-registration on network switches.
- **Full Call Controls**: Multi-account configuration, outgoing/incoming call handling, `place_call_with_config`, answer, hangup, hold/resume, blind transfer (`REFER`), and **RFC 2833/4733 DTMF** transmission.
- **RTP Resilience**: Separate RTCP port support with fallback, foreign RTP **SSRC filtering** (switches active SSRC only after 5 consecutive packets from a new source to prevent jitter-buffer thrashing), and 1.5 s RTP stall detection.
- **Local Ringback & Recording**: Dual-tone telephony ringback generation (400 Hz + 450 Hz cadence) and in-call **WAV call recording** (manual toggle or auto-record).
- **Live Quality Telemetry**: Real-time codec name, sample rate, RX packets, lost packets, jitter (ms), RTT (ms), MOS score, and 0–4 signal-level bars.

### Audio Codecs

SIPster includes a dedicated **Audio Codecs** screen with quick presets (**Auto**, **HD Voice**, **Standard**, **Low Data**), per-codec bandwidth/MOS metadata, and universal fallback warnings:

| Codec | Clock Rate | Bandwidth | Est. MOS | Role | Native Bridge |
| :--- | :---: | :---: | :---: | :--- | :---: |
| **Opus** | 48 kHz | 16–40 kbps | 4.5 | Adaptive wideband, best modern quality | Supported |
| **G.711A (PCMA)** | 8 kHz | 64 kbps | 4.1 | A-Law universal fallback (Asia/Europe default) | Supported |
| **G.711U (PCMU)** | 8 kHz | 64 kbps | 4.1 | μ-Law universal fallback (North America) | Supported |
| **G.722** | 16 kHz | 64 kbps | 4.2 | HD wideband preference entry | UI preset only |
| **G.729** | 8 kHz | 8 kbps | 3.8 | Low-bandwidth preference entry | UI preset only |
| **GSM** | 8 kHz | 13 kbps | 3.5 | Lightweight legacy preference entry | UI preset only |

> **Note:** In [`AudioCodecs.kt`](composeApp/src/commonMain/kotlin/org/sipster/domain/AudioCodecs.kt), `Opus`, `PCMA`, and `PCMU` are marked `nativeBridgeSupported = true`. `G.722`, `G.729`, and `GSM` exist in the UI preset and preference catalog with `nativeBridgeSupported = false`.

### Material 3 Expressive UI & Screens

- **Adaptive Layouts**: Automatically switches between a compact mobile shell (`< 600dp`, bottom navigation bar + swipeable `HorizontalPager`) and an expanded desktop shell (`>= 600dp`, `DesktopNavigationRail` + top app bar + split [`DesktopCallingHubScreen`](composeApp/src/commonMain/kotlin/org/sipster/ui/screens/DesktopCallingHubScreen.kt)).
- **Dynamic Color & Theming**: Light, Dark, and System theme modes with live **Material You** wallpaper-derived dynamic color schemes on **Android 12+** (refreshes on resume and configuration changes without Activity recreation).
- **Motion Physics (`SipMotion`)**: Underdamped spatial springs for physical movement, critically damped effect springs for opacity/color, M3 emphasized easing curves, and GPU-accelerated `expressivePressScale` feedback.

| Screen | Capabilities |
| :--- | :--- |
| **Recents** | Consecutive call grouping (up to 99× per group), direction labels (Incoming/Outgoing/Missed), relative timestamps, duration totals, and recording indicators. |
| **Contacts** | Local SQLDelight storage + Android `ContactsContract` sync, **Google Contacts CSV import** (UTF-8 BOM, RFC 4180 quoting, multi-number `:::`, USSD codes, Unicode/emojis), search, and T9 matching. |
| **Keypad** | T9 dialpad, SIP URI dialing, live contact suggestions, and dynamic call-rate/tariff display. |
| **Stats** | Outgoing call summaries, per-number duration/count/cost breakdown, AmarIP account & server CDRs, optional SIM/USSD balances section, and recordings summary. |
| **Active / Incoming Call** | Full-screen call controls (mute, speaker, hold, in-call DTMF dialpad, blind transfer, record, audio device picker), live timer, rate badge, MOS/jitter/RTT telemetry, and minimized return-to-call banner. |
| **Balances & Carrier Portals** | Unified SIP + SIM balance dashboard with **drag-and-drop card reordering**, customizable condensed **header balance chips**, expired-session badges, and detailed portal dialogs. |
| **Call Scheduler** | One-off outbound SIP call reminders with notes, line selection, live countdowns (`In Xd Yh`, `In Xh Ym`, `Due now`), exact/inexact `AlarmManager` alerts, foreground overlay with **swipe-up to call / swipe-down to dismiss**, snooze, and reboot persistence. |
| **Audio Codecs** | Codec presets (Auto, HD Voice, Standard, Low Data), individual toggles, sample rate/bandwidth/MOS details, and universal fallback checks. |
| **Recordings** | Recorded call list with duration and file size, in-app playback toggle, Android `FileProvider` sharing, and delete confirmation. |
| **SIP Activity Log** | Searchable signaling and app log viewer with filter chips. |
| **Server Inspector** | One-tap diagnostics checking **DNS resolution & latency**, **SIP registration & transport**, **active call audio quality**, and **AmarIP/Webvoice CDR endpoint reachability**. |
| **Settings** | Organized sections for Accounts, Calling & audio, Network & system, Notifications, Diagnostics & tools, and Backup & restore. |

### Balances, Billing & Carrier Portals

- **AmarIP (Semux) Integration**: Connects to `/api/login`, `/api/clients/me`, and `/api/dashboard` for live account balances, dashboard telemetry, server CDRs, payment history, and dynamic BDT tariff plans.
- **Offline Missed Call Sync**: [`OfflineMissedCallSyncManager`](composeApp/src/jvmSharedMain/kotlin/org/sipster/domain/OfflineMissedCallSyncManager.kt) fetches unseen missed calls from AmarIP/Webvoice CDR APIs after re-registration or Doze wakeups, deduplicating against local call history.
- **Mizu-Style SIP Balance Engine**: [`MizuBalanceEngine`](composeApp/src/commonMain/kotlin/org/sipster/domain/MizuBalanceEngine.kt) extracts balances and currency from `SIP REGISTER`, `NOTIFY`, `MESSAGE`, `INFO`, call packets, raw RX logs, HTTPS URL templates (with `%USERNAME%`, `%PASSWORD%`, `%AUTHUSER%`, `%DOMAIN%`, `%MD5CHECKSUM%` placeholders), and REST APIs (headers, `Warning`, `Contact` params, status line, JSON, XML, and key-value bodies).
- **Dynamic Call Rate Estimator**: [`CallRates`](composeApp/src/commonMain/kotlin/org/sipster/domain/CallRates.kt) computes per-minute BDT tariffs and call costs using longest-prefix matching with built-in Bangladesh defaults (`01`, `096`, `100`, `123`, `131`, `16`, etc.) and live dynamic overrides.
- **Bangladesh Carrier Portals & Multi-SIM USSD**: Automatically detects carriers by name or MCC/MNC (`470-*`), runs multi-SIM USSD queries via [`UssdBalanceFetcher`](composeApp/src/androidMain/kotlin/org/sipster/platform/UssdBalanceFetcher.kt), filters out promotional text so promo prices never overwrite account balances, and includes JSON parsers for MyBL and Airtel/Cirkle dashboards.

| Carrier | Tag | Default USSD | MCC/MNC | Portal Support |
| :--- | :---: | :---: | :---: | :--- |
| **Grameenphone** | `GP` | `*566#` | `47001` | USSD + Portal link |
| **Robi** | `RB` | `*222#`, `*1#` | `47002` | USSD + Portal link |
| **Banglalink** | `BL` | `*124#` | `47003` | USSD + MyBL JSON parser |
| **Teletalk** | `TT` | `*152#` | `47004` | USSD + Portal link |
| **Airtel / Cirkle** | `CK` | `*778#` | `47007` | USSD + Cirkle JSON parser |

### Android Native Integration

- **20 ms PCM Audio Bridge ([`SipAudioEngine`](composeApp/src/androidMain/kotlin/org/sipster/platform/SipAudioEngine.kt))**: Low-latency `AudioRecord`/`AudioTrack` loop with hardware `AcousticEchoCanceler` and `NoiseSuppressor`, transient call audio focus, and routing across **Bluetooth SCO**, **USB headsets**, **speaker**, and **earpiece**.
- **Foreground Service & Telecom**: [`SipCallService`](composeApp/src/androidMain/kotlin/org/sipster/platform/SipCallService.kt) keeps registration and calls alive with silent status notifications and incoming full-screen intents; [`SipConnectionService`](composeApp/src/androidMain/kotlin/org/sipster/platform/SipConnectionService.kt) provides self-managed Android Telecom integration.
- **Deep Links**: Handles `sip:`, `sips:`, and `tel:` intents (`VIEW`, `DIAL`, `CALL`, `SENDTO`).
- **Background Reliability**:
  - [`SipNetworkMonitor`](composeApp/src/androidMain/kotlin/org/sipster/platform/SipNetworkMonitor.kt) — debounced (1.5 s) Wi-Fi ↔ cellular socket rebind and re-registration.
  - [`SipKeepAliveScheduler`](composeApp/src/androidMain/kotlin/org/sipster/platform/SipKeepAliveScheduler.kt) — adaptive `AlarmManager` wakeups (3 min cellular / 5 min Wi-Fi / 4 min default) paired with a 15-minute `WorkManager` watchdog.
  - [`SipWakeLockManager`](composeApp/src/androidMain/kotlin/org/sipster/platform/SipWakeLockManager.kt) — thread-safe CPU, Wi-Fi, incoming screen, and proximity screen-off wake locks.
  - [`BootReceiver`](composeApp/src/androidMain/kotlin/org/sipster/platform/BootReceiver.kt) — restores registration, keep-alive schedules, and scheduled call alarms after reboot or app updates.
- **Contacts & Call Log Sync**: [`AndroidContactsSync`](composeApp/src/androidMain/kotlin/org/sipster/platform/AndroidContactsSync.kt) imports from `ContactsContract` and `CallLog` when permissions are granted.

### Android Home Screen Widgets

All 5 widgets use **Material 3 dynamic colors and tonal surfaces**:

| Widget | Description |
| :--- | :--- |
| **Balances** | Scrollable SIP account and linked carrier balance cards with one-tap refresh and configuration activity. |
| **Balance (Compact)** | Glanceable single-balance card for compact home screen slots. |
| **Contacts** | Scrollable list of top SIPster contacts with quick-call actions. |
| **Quick Call Contact** | Configurable single-contact shortcut for one-tap SIP calling. |
| **Quick Dial & Schedule** | Quick-launch tiles for **Keypad**, **Redial**, **Schedule**, and **Balances**. |

### Desktop Integration

- **Automatic Native Loading**: [`NativeLibraryLoader`](composeApp/src/desktopMain/kotlin/org/sipster/platform/NativeLibraryLoader.kt) extracts and loads the bundled `sipster_core` native library automatically.
- **Audio Device Picker**: Uses `cpal` (`0.18.2`) for input/output audio device enumeration and runtime switching.
- **System Tray ([`DesktopTray`](composeApp/src/desktopMain/kotlin/org/sipster/platform/DesktopTray.kt))**: Dynamic tray icon with live status indicator dot (**green** registered, **blue** in call, **gray** offline), context menu (**Open SIPster**, **Re-register SIP**, **Hang up call**, **Quit SIPster**), close-to-tray behavior, and incoming call desktop notifications.
- **Lean Packaging**: Release builds run ProGuard and strip foreign-platform SQLite/JNA native binaries to reduce installer and uber-JAR size.

### Security, Storage & Encrypted Backups

- **Local Database**: **SQLDelight** (`2.1.0`) schema ([`Sipster.sq`](composeApp/src/commonMain/sqldelight/org/sipster/db/Sipster.sq)) storing `SipAccount`, `CallHistory`, `Contact`, and `CallRecording`.
- **Encrypted Credentials at Rest**:
  - **Android**: Hardware-backed **Android Keystore** AES-256-GCM ([`AndroidKeystoreCredentialCipher`](composeApp/src/androidMain/kotlin/org/sipster/storage/AndroidKeystoreCredentialCipher.kt)), accessible while locked so background SIP registration and incoming calls continue working.
  - **Desktop**: OS keyring (**macOS Keychain**, **Linux Secret Service** via `secret-tool`, or **Windows DPAPI**) with an owner-only (`0600`) key file fallback ([`DesktopKeyringCredentialCipher`](composeApp/src/desktopMain/kotlin/org/sipster/storage/DesktopKeyringCredentialCipher.kt)).
  - Non-destructive upgrade path leaves legacy plaintext values readable until re-encrypted.
- **Folder Backups & Restore (Android SAF)**: [`BackupManager`](composeApp/src/androidMain/kotlin/org/sipster/backup/BackupManager.kt) + `BackupScheduler` support **Hourly**, **Daily**, **Weekly**, or **Monthly** automated backups to a user-selected folder, writing `sipster-config.json` or encrypted `sipster-config.enc.json` (**PBKDF2-HMAC-SHA256**, 100,000 iterations + **AES-256-GCM**). SHA-256 change detection skips redundant writes, and encrypted backups are portable across devices and platforms.

---

## Architecture

```mermaid
flowchart TD
    UI["Compose Multiplatform UI (M3 Expressive + SipMotion)"]
    VM["SipViewModel & State Flows"]
    DOM["Domain & Billing (CallRates, MizuBalanceEngine, CarrierPortals, Scheduler)"]
    DB["SQLDelight + Multiplatform Settings + CredentialCipher"]
    REPO["SipRepository (jvmSharedMain)"]
    FFI["UniFFI Bindings (uniffi.sipster_core)"]
    RUST["Rust Core (sipral + tokio + STUN + SRV + RTP/RTCP)"]
    AND["Android Audio & Services (AudioRecord/Track, Telecom, Widgets, USSD)"]
    DESK["Desktop Integration (cpal, DesktopTray, NativeLibraryLoader)"]

    UI --> VM
    VM --> DOM
    VM --> DB
    VM --> REPO
    REPO --> FFI
    FFI --> RUST
    RUST --> AND
    RUST --> DESK
```

### Project Layout

```text
sipster/
├── composeApp/src/
│   ├── commonMain/        # Shared Compose UI, theme, ViewModel, domain logic, SQLDelight schema
│   ├── jvmSharedMain/     # Shared JVM networking (AmarIP, CDR sync, Server Inspector), BackupCrypto, UniFFI bindings
│   ├── androidMain/       # Audio engine, CallService, Telecom, NetworkMonitor, USSD, Scheduler, SAF Backup, 5 Widgets
│   ├── desktopMain/       # Desktop entrypoint, cpal loader, AWT system tray, OS keyring cipher
│   └── desktopTest/       # Unit & Compose UI tests
├── rust-core/src/         # Native SIP/RTP engine (lib.rs, engine.rs, audio.rs, storage.rs, stun.rs)
├── scripts/               # build-rust.sh, bump-version.sh, release.sh
├── .github/workflows/     # CI and automated multi-platform Release workflows
└── docs/screenshots/      # App screenshots
```

### Tech Stack

- **UI**: Kotlin `2.2.20`, Compose Multiplatform `1.9.3`, Material 3 Expressive
- **Data**: SQLDelight `2.1.0`, `multiplatform-settings` `1.3.0`, `kotlinx.serialization` `1.8.1`, `kotlinx.coroutines` `1.10.2`
- **Native Core**: Rust (edition 2024), `sipral` `1.3.2` (`opus`, `stun`), `tokio`, `cpal` `0.18.2`, `uniffi` `0.33.0`, JNA `5.15.0`
- **Android**: AGP `8.13.1`, `compileSdk 36`, `targetSdk 36`, `minSdk 26`, `arm64-v8a`, WorkManager `2.10.0`

---

## Prerequisites

- **JDK 21**
- **Rust** toolchain (`stable`, plus `aarch64-linux-android` target for Android cross-compilation)
- **Android SDK 36** & **Android NDK 27** (`ANDROID_NDK_HOME` or `$ANDROID_HOME/ndk/27.0.12077973`)
- **Linux desktop build deps**: `libasound2-dev`, `pkg-config`, and `cmake`

---

## Build & Test

1. **Build Rust native libraries & regenerate UniFFI Kotlin bindings:**
   ```bash
   ./scripts/build-rust.sh
   ```
   Pass `--desktop-only` to skip Android cross-compilation:
   ```bash
   ./scripts/build-rust.sh --desktop-only
   ```

2. **Run Rust tests & lint:**
   ```bash
   (cd rust-core && cargo test && cargo clippy --all-targets -- -D warnings)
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

5. **Package Desktop installers / uber-JAR:**
   ```bash
   ./gradlew :composeApp:packageReleaseUberJarForCurrentOS   # Linux/macOS/Windows JAR
   ./gradlew :composeApp:packageReleaseExe                  # Windows setup EXE (requires Inno Setup)
   ```

---

## Building on Termux (Android)

You can compile the `arm64-v8a` Android APK natively on an Android device inside **Termux** without an `x86_64` host or the Android NDK. See **[termuxbuildguide.md](termuxbuildguide.md)** for step-by-step instructions.

---

## CI/CD & Releases

### Continuous Integration ([`.github/workflows/ci.yml`](.github/workflows/ci.yml))

Every push and pull request runs:
- Rust `cargo test` and `cargo clippy --all-targets -- -D warnings` (Linux & Windows)
- `:composeApp:desktopTest`
- Android debug & release APKs with a **`< 15 MB`** release APK size audit
- Windows release distributable, Inno Setup EXE installer, and a 5-second launch smoke test

### Automated Releases ([`.github/workflows/release.yml`](.github/workflows/release.yml))

See **[.github/RELEASE_SIGNING.md](.github/RELEASE_SIGNING.md)** for Android release keystore secrets. Releases are built and published exclusively via GitHub Actions:

| Artifact | Platform |
| :--- | :--- |
| `sipster-<version>-android-arm64-v8a.apk` | Signed Android APK (`arm64-v8a`, `< 15 MB`) |
| `sipster-<version>-desktop-linux-x64.jar` | Linux desktop uber-JAR |
| `sipster-<version>-windows-x64-setup.exe` | Windows installer (Inno Setup) |
| `SHA256SUMS.txt` | SHA-256 checksums for all release assets |

> Gradle also defines `Deb`, `Msi`, `AppImage`, and macOS bundle metadata, while the automated release workflow currently publishes the Android APK, Linux x64 JAR, and Windows x64 Setup EXE.

**Bump version across Gradle, Android, Desktop, ViewModel, and tests:**
```bash
./scripts/bump-version.sh patch --dry-run   # Preview
./scripts/bump-version.sh 2.2.5 --commit    # Update & commit
```

**Publish a release via GitHub Actions:**
```bash
./scripts/release.sh v2.2.5
```

**Re-trigger an existing tag via `workflow_dispatch`:**
```bash
./scripts/release.sh v2.2.5 --dispatch
```

---

<div align="center">
  Made with ❤️ by <strong>nhAsif</strong>
</div>
