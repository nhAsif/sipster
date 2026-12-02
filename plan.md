# SIPster — Phased Build Plan

> Cross-platform SIP/VoIP softphone (Android, Windows, Linux) using Kotlin + Compose Multiplatform (M3E) and a Rust (`sipral` + `tokio` + `cpal` + `uniffi`) SIP/RTP engine.
> UI source of truth: `design.md` and `designs/sipster_m3e_*`.
> Legacy reference logic: `sipdroid/`.

---

## Phase 1: Rust SIP/RTP Engine, Audio & UniFFI Bridge (`rust-core/` + `scripts/`)
**Goal:** Build and verify the native Rust core (`sipster_core`) with `sipral`, `tokio`, `uniffi` proc-macros, and desktop `cpal` audio I/O, plus `scripts/build-rust.sh` to compile for Linux (`x86_64`) and Android (`arm64-v8a`) and generate UniFFI Kotlin bindings.

- [x] `rust-core/Cargo.toml` — `cdylib` + `rlib`, `sipral` (`opus`, `stun`), `tokio`, `uniffi` (`cli`), `cpal` (non-Android), `android_logger` (Android), release profile (`opt-level = "z"`, `lto = true`, `codegen-units = 1`, `strip = true`, `panic = "abort"`).
- [x] `rust-core/build.rs` & `rust-core/src/bin/uniffi-bindgen.rs` — UniFFI Kotlin binding generator entrypoint.
- [x] `rust-core/src/storage.rs` — SIP URI/domain parsing, RFC 3263 `_sip._udp`/`_sip._tcp` SRV resolution helper, transport (`Udp`/`Tcp`) and codec preference validation.
- [x] `rust-core/src/audio.rs` — Desktop (`cpal`) WASAPI / ALSA-PulseAudio device enumeration & duplex PCM callback bridge with resampling via `sipral::MediaSession::set_application_rate`; Android audio device descriptor list + thread-safe PCM ring bridge (`push_capture_pcm`, `pop_playback_pcm`).
- [x] `rust-core/src/engine.rs` — `tokio` worker runtime driving `sipral::UserAgent` + `sipral::MediaEngine`: register/unregister, place call, answer, decline/hangup, hold/resume, blind transfer, RFC 2833/4733 DTMF, mute, WAV recording (`sipral::RecordingSink`), network rebind, quality metrics, and `SipEventListener` UniFFI callbacks.
- [x] `rust-core/src/lib.rs` — `uniffi::setup_scaffolding!()` and FFI types (`SipCore`, `SipEventListener`, `SipAccountConfig`, `SipCallState`, `SipRegistrationState`, `AudioDeviceInfo`, `CallQualityStats`).
- [x] `scripts/build-rust.sh` — Cross-compiles `aarch64-linux-android` (`arm64-v8a` via NDK) and host desktop library, strips binaries, generates UniFFI Kotlin bindings into `composeApp/src/jvmSharedMain/kotlin/`.
- **Exit Criteria:** `cargo test` passes; `scripts/build-rust.sh` generates Kotlin bindings + Linux `.so` + stripped Android `arm64-v8a` `.so`.

---

## Phase 2: Compose Multiplatform Scaffold, SQLDelight & UniFFI Repository (`composeApp/`)
**Goal:** Establish the Gradle KMP workspace (`androidTarget` + `jvm("desktop")` sharing `jvmSharedMain`), SQLDelight schema, Multiplatform Settings, ProGuard/R8 rules, and `SipRepository`.

- [x] Root `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, Gradle wrapper (`9.4.1`, JDK 21 toolchain).
- [x] `composeApp/build.gradle.kts` — KMP targets (`androidTarget` arm64-v8a only, `jvm("desktop")`), custom `jvmSharedMain` hierarchy, SQLDelight, Multiplatform Settings, JNA (`jna` + `jna@aar`), R8 (`isMinifyEnabled = true`, `isShrinkResources = true`).
- [x] `composeApp/proguard-rules.pro` — Keep rules for JNA (`com.sun.jna.**`) and UniFFI (`uniffi.**`).
- [x] `composeApp/src/commonMain/sqldelight/.../Sipster.sq` — Tables for `SipAccount`, `CallHistory`, `Contact`, `CallRecording`.
- [x] `composeApp/src/commonMain/kotlin/.../storage/SipStorage.kt` — Local persistence for accounts, call history, contacts, recordings, settings flags, and JSON config export/import.
- [x] `composeApp/src/jvmSharedMain/kotlin/.../SipRepository.kt` — Wraps UniFFI `SipCore` & `SipEventListener` into reactive `StateFlow`s on `Dispatchers.IO`.
- **Exit Criteria:** `./gradlew :composeApp:compileKotlinDesktop :composeApp:compileDebugKotlinAndroid` succeeds.

---

## Phase 3: M3E Design System, Custom Vector Icons & Domain Logic (`commonMain`)
**Goal:** Implement the exact M3E theme tokens, custom `ImageVector` icon set (strictly no `material-icons-extended`), ported `sipdroid` business logic, and shared `SipViewModel`.

- [x] `theme/Theme.kt`, `theme/Color.kt`, `theme/Type.kt`, `theme/Shape.kt` — Dark (`#0D0E12`) & Light (`#FAF9FE`) M3E tonal tokens, `tnum` tabular numerals, monospace styles, squircle shapes (`8/12/16/24/28dp`).
- [x] `ui/icons/SipIcons.kt` — Exact 32 custom `ImageVector`s required by `designs/` (`add`, `arrow_back`, `backspace`, `bar_chart`, `bluetooth_audio`, `call`, `call_end`, `call_made`, `call_received`, `chat_bubble_outline`, `check`, `chevron_right`, `circle`, `cloud_upload`, `dialpad`, `expand_more`, `graphic_eq`, `headset_mic`, `keyboard`, `lock`, `mic`, `mic_off`, `notifications`, `notifications_off`, `pause`, `person`, `phone_forwarded`, `radio_button_checked`, `schedule`, `settings`, `volume_up`, `wifi`).
- [x] `domain/CallRates.kt` — Longest-prefix BDT tariff lookup & formatting (ported from `SipCallRates.kt`).
- [x] `domain/RecentsGrouper.kt` & `domain/ContactsMatcher.kt` — Consecutive call grouping (`SipRecents.kt`) & T9 dialpad contact matching (`SipContacts.kt`).
- [x] `domain/AmarIpClient.kt` (via `jvmSharedMain` HTTP client) — AmarIP `/api/login`, `/api/clients/me`, `/api/dashboard` balance, CDRs, payment history, and dynamic rate plan sync (`AmarIpBalanceClient.kt`).
- [x] `viewmodel/SipViewModel.kt` — Unified `StateFlow` state holder for navigation, registration, balance, recents, keypad + URI mode, stats + CDRs, settings, active call, and incoming call.
- **Exit Criteria:** Common/JVM unit tests (`CallRatesTest`, `RecentsGrouperTest`, `ContactsMatcherTest`) pass via `./gradlew :composeApp:desktopTest`.

---

## Phase 4: M3E Compose UI Screens — Mobile & Desktop (`commonMain`)
**Goal:** Implement all screens strictly matching `designs/sipster_m3e_*` and `design.md` with responsive mobile (`< 600dp`) and desktop (`>= 600dp`) layouts.

- [x] Shared UI components: `SipTopAppBar`, `MobileBottomNavBar`, `DesktopNavigationRail`, `M3ESwitch` (thick thumb with check icon), `MonogramAvatar`, `DialpadGrid` (squircle press morph), `AccountEditDialog`, `AudioPickerDialog`, `TransferDialog`.
- [x] `RecentsScreen.kt` & `KeypadScreen.kt` (mobile) + `DesktopCallingHubScreen.kt` (7:5 two-pane Recents + Companion Dialpad).
- [x] `StatsScreen.kt` (Outgoing call time hero card, Outgoing by number bars, Recordings, AmarIP account & Today on server, Server CDRs; responsive single-column vs 7:5 + 5:7 desktop grid).
- [x] `SettingsScreen.kt` (Accounts, Calling & audio, Network & system, Notifications, Backup & restore; responsive single-column vs 6:6 desktop grid).
- [x] `ActiveCallScreen.kt` (Mobile full-screen with minimize + DTMF sheet; Desktop 7:5 stage with Transfer & side-by-side DTMF keypad).
- [x] `IncomingCallScreen.kt` (Mobile full-screen & Desktop centered stage with Silence, Message, Decline, Answer).
- **Exit Criteria:** Full Compose UI compiles cleanly on both Android and Desktop; interactive navigation/flows verified on Desktop JVM.

---

## Phase 5: Android & Desktop Platform Integrations (`androidMain/` & `desktopMain/`)
**Goal:** Wire native OS audio, background call lifecycles, notifications, Telecom, system tray, and native library extraction.

- [x] `androidMain`:
  - `AndroidManifest.xml` (permissions, `sip:`/`tel:` intent filters, `FileProvider`).
  - `SipAudioEngine.kt` (20ms `AudioRecord`/`AudioTrack` <-> Rust PCM bridge, `AcousticEchoCanceler`, `NoiseSuppressor`, `AudioDeviceCallback` for Bluetooth/USB/Speaker/Earpiece).
  - `SipCallService.kt` (Foreground service: silent status notification + high-priority incoming call full-screen intent + actions).
  - `SipConnectionService.kt` (`Telecom` `ConnectionService` with `MANAGE_OWN_CALLS`).
  - `SipNetworkMonitor.kt`, `AndroidContactsSync.kt` (`ContactsContract` + `CallLog` sync), `MainActivity.kt` (edge-to-edge M3E, runtime permissions).
- [x] `desktopMain`:
  - `NativeLibraryLoader.kt` (extracts `.so` / `.dll` from resources for JNA).
  - `DesktopTray.kt` (AWT/Compose tray icon, status menu, incoming call desktop alert).
  - `Main.kt` (Desktop window, audio device picker integration, close-to-tray behavior).
- **Exit Criteria:** Desktop app runs on Linux with real audio device listing & tray; Android debug/release APKs build cleanly.

---

## Phase 6: Final Verification & APK Size Audit
**Goal:** Confirm all constraints and tests pass after final edits.

- [x] Run `cargo test` in `rust-core/`.
- [x] Run `./gradlew :composeApp:desktopTest`.
- [x] Run `./gradlew :composeApp:assembleRelease` and verify `arm64-v8a` release APK size is **strictly under 15 MB**.
- [x] Verify desktop launch (`./gradlew :composeApp:run`) and produce final `walkthrough.md`.
