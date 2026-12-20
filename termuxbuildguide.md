# Building the SIPster Android APK in Termux (`aarch64`)

This guide documents how to build the SIPster `arm64-v8a` Android APK natively on an Android device inside **Termux**.

Because Termux on `aarch64` Android runs natively on the target architecture (`aarch64-linux-android`), you can compile `rust-core` directly with Termux's `rust` toolchain without needing an `x86_64` host or the Android NDK.

---

## 1. Install Termux Dependencies

Update packages and install JDK 21, Rust, CMake, Make, Termux's native `aapt2`, and archive tools:

```bash
pkg update && pkg upgrade -y
pkg install -y openjdk-21 rust cmake make aapt2 unzip curl
```

> **Note:** If `apt`/`dpkg` prompts about a modified configuration file (such as `openssl.cnf`), choose `Y` (or `N` to keep your existing config).

Verify the installed tools:

```bash
java -version    # OpenJDK 21
rustc --version
aapt2 version
```

---

## 2. Set Up the Android SDK

1. **Download Android Command-Line Tools** into `$TMPDIR` (in Termux, `/tmp` is not writable; always use `$TMPDIR`):

   ```bash
   mkdir -p "$HOME/Android/Sdk/cmdline-tools"
   curl -L -o "$TMPDIR/cmdline-tools.zip" \
     "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip"
   unzip -q "$TMPDIR/cmdline-tools.zip" -d "$HOME/Android/Sdk/cmdline-tools"
   mv "$HOME/Android/Sdk/cmdline-tools/cmdline-tools" "$HOME/Android/Sdk/cmdline-tools/latest"
   rm "$TMPDIR/cmdline-tools.zip"
   ```

2. **Fix script shebangs** (Termux does not have `/usr/bin/env`):

   ```bash
   sed -i '1s|^#!/usr/bin/env |#!/data/data/com.termux/files/usr/bin/env |' \
     "$HOME/Android/Sdk/cmdline-tools/latest/bin/"*
   ```

3. **Set environment variables** (you can add these to `~/.bashrc`):

   ```bash
   export JAVA_HOME=/data/data/com.termux/files/usr/lib/jvm/java-21-openjdk
   export ANDROID_HOME="$HOME/Android/Sdk"
   ```

4. **Install Android SDK Platform 36 and Build-Tools 36.0.0:**

   ```bash
   "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" \
     --sdk_root="$ANDROID_HOME" \
     "platforms;android-36" \
     "build-tools;36.0.0"
   ```

   Accept the license prompt (`y`) when asked.

---

## 3. Build the Native Rust Library (`libsipster_core.so`)

`scripts/build-rust.sh` expects an `x86_64` host Android NDK (`linux-x86_64`). On Termux (`aarch64`), build `rust-core` directly with Cargo instead:

```bash
cd rust-core
cargo build --release --lib
cd ..

mkdir -p composeApp/src/androidMain/jniLibs/arm64-v8a
cp rust-core/target/release/libsipster_core.so \
  composeApp/src/androidMain/jniLibs/arm64-v8a/libsipster_core.so
```

You can verify with `readelf -d composeApp/src/androidMain/jniLibs/arm64-v8a/libsipster_core.so | grep NEEDED` that it links only against standard Android system libraries (`liblog.so`, `libdl.so`, `libm.so`, `libc.so`).

### Optional: Regenerating UniFFI Kotlin Bindings

The generated bindings are already checked into `composeApp/src/jvmSharedMain/kotlin/uniffi/sipster_core`. If you modify the Rust UniFFI interface, regenerate them with:

```bash
cd rust-core
cargo build --lib
cargo run --bin uniffi-bindgen -- generate \
  --library target/debug/libsipster_core.so \
  --language kotlin \
  --no-format \
  --out-dir ../composeApp/src/jvmSharedMain/kotlin
cd ..
```

---

## 4. Build the Android APK with Gradle

Two Termux-specific adjustments are required when running Gradle:

1. Invoke `./gradlew` with `sh ./gradlew` (the script uses `#!/bin/sh`, which does not exist in Termux).
2. Override `aapt2` with `-Pandroid.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2`, because the `aapt2` binary downloaded by AGP from Maven is `x86_64` and will fail with `Exec format error` on `aarch64`.

### Debug APK

```bash
export JAVA_HOME=/data/data/com.termux/files/usr/lib/jvm/java-21-openjdk
export ANDROID_HOME="$HOME/Android/Sdk"

sh ./gradlew :composeApp:assembleDebug \
  -Pandroid.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2
```

Output APK:
`composeApp/build/outputs/apk/debug/composeApp-debug.apk`

### Release APK

```bash
sh ./gradlew :composeApp:assembleRelease \
  -Pandroid.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2
```

Output APK:
`composeApp/build/outputs/apk/release/composeApp-release.apk`

---

## 5. Tips for Faster Subsequent Builds

- **Keep the Gradle daemon alive** (omit `--no-daemon`) so repeated builds reuse the warm JVM and cached task outputs (`org.gradle.caching=true` is already enabled in `gradle.properties`).
- **Avoid cleaning `rust-core/target`** unless necessary; incremental Cargo builds only recompile changed crates.
- **Pass `--offline`** to `sh ./gradlew` once all Maven dependencies are cached if you only changed local Kotlin/Compose code.
