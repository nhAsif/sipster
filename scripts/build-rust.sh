#!/usr/bin/env bash
set -euo pipefail

DESKTOP_ONLY=false
for arg in "$@"; do
  case "$arg" in
    --desktop-only)
      DESKTOP_ONLY=true
      ;;
    *)
      echo "Unknown option: $arg" >&2
      exit 1
      ;;
  esac
done

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUST_DIR="$ROOT/rust-core"
DESKTOP_RES="$ROOT/composeApp/src/desktopMain/resources/native"
ANDROID_JNI="$ROOT/composeApp/src/androidMain/jniLibs/arm64-v8a"
KOTLIN_OUT="$ROOT/composeApp/src/jvmSharedMain/kotlin"

# Locate Android NDK
if [[ -z "${ANDROID_NDK_HOME:-}" ]]; then
  if [[ -n "${ANDROID_NDK_ROOT:-}" ]]; then
    export ANDROID_NDK_HOME="$ANDROID_NDK_ROOT"
  else
    SDK_BASE="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
    if [[ -d "$SDK_BASE/ndk/27.0.12077973" ]]; then
      export ANDROID_NDK_HOME="$SDK_BASE/ndk/27.0.12077973"
    elif [[ -d "$SDK_BASE/ndk" ]]; then
      LATEST_NDK="$(ls -1 "$SDK_BASE/ndk" | sort -V | tail -n 1)"
      export ANDROID_NDK_HOME="$SDK_BASE/ndk/$LATEST_NDK"
    fi
  fi
fi

cd "$RUST_DIR"

echo "==> [1/3] Building host desktop release library..."
cargo build --release --lib

OS_NAME="$(uname -s)"
ARCH_NAME="$(uname -m)"
if [[ "$OS_NAME" == "Linux" ]]; then
  HOST_LIB="target/release/libsipster_core.so"
  if [[ "$ARCH_NAME" == "aarch64" || "$ARCH_NAME" == "arm64" ]]; then
    HOST_OUT_DIR="$DESKTOP_RES/linux-arm64"
  else
    HOST_OUT_DIR="$DESKTOP_RES/linux-x64"
  fi
elif [[ "$OS_NAME" == MINGW* || "$OS_NAME" == MSYS* || "$OS_NAME" == CYGWIN* ]]; then
  HOST_LIB="target/release/sipster_core.dll"
  HOST_OUT_DIR="$DESKTOP_RES/win32-x64"
else
  HOST_LIB="target/release/libsipster_core.dylib"
  HOST_OUT_DIR="$DESKTOP_RES/darwin"
fi

mkdir -p "$HOST_OUT_DIR"
cp "$HOST_LIB" "$HOST_OUT_DIR/"
echo "    Desktop lib: $HOST_OUT_DIR/$(basename "$HOST_LIB") ($(du -h "$HOST_LIB" | cut -f1))"

echo "==> [2/3] Generating UniFFI Kotlin bindings into jvmSharedMain..."
cargo build --lib
mkdir -p "$KOTLIN_OUT"
if [[ "$OS_NAME" == "Linux" ]]; then
  DEBUG_LIB="target/debug/libsipster_core.so"
elif [[ "$OS_NAME" == MINGW* || "$OS_NAME" == MSYS* || "$OS_NAME" == CYGWIN* ]]; then
  DEBUG_LIB="target/debug/sipster_core.dll"
else
  DEBUG_LIB="target/debug/libsipster_core.dylib"
fi
cargo run --bin uniffi-bindgen -- generate \
  --library "$DEBUG_LIB" \
  --language kotlin \
  --no-format \
  --out-dir "$KOTLIN_OUT"

if [[ "$DESKTOP_ONLY" == "true" ]]; then
  echo "==> [3/3] Skipping Android build (--desktop-only)."
  echo "==> Done!"
  exit 0
fi

echo "==> [3/3] Cross-compiling Android arm64-v8a release library..."
if [[ -z "${ANDROID_NDK_HOME:-}" || ! -d "$ANDROID_NDK_HOME" ]]; then
  echo "ERROR: ANDROID_NDK_HOME not found. Set ANDROID_NDK_HOME and re-run." >&2
  exit 1
fi

HOST_TAG="linux-x86_64"
TOOLCHAIN="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/$HOST_TAG"
if [[ ! -d "$TOOLCHAIN" ]]; then
  echo "ERROR: NDK toolchain not found at $TOOLCHAIN" >&2
  exit 1
fi

export CC_aarch64_linux_android="$TOOLCHAIN/bin/aarch64-linux-android26-clang"
export CXX_aarch64_linux_android="$TOOLCHAIN/bin/aarch64-linux-android26-clang++"
export AR_aarch64_linux_android="$TOOLCHAIN/bin/llvm-ar"
export RANLIB_aarch64_linux_android="$TOOLCHAIN/bin/llvm-ranlib"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$TOOLCHAIN/bin/aarch64-linux-android26-clang"

# CMake cross-compilation env for opusic-sys
export CMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake"
export ANDROID_ABI="arm64-v8a"
export ANDROID_PLATFORM="android-26"
export CMAKE_GENERATOR="Unix Makefiles"

cargo build --release --lib --target aarch64-linux-android

mkdir -p "$ANDROID_JNI"
ANDROID_SO="target/aarch64-linux-android/release/libsipster_core.so"
cp "$ANDROID_SO" "$ANDROID_JNI/libsipster_core.so"
"$TOOLCHAIN/bin/llvm-strip" --strip-unneeded "$ANDROID_JNI/libsipster_core.so" 2>/dev/null || true

echo "    Android arm64-v8a lib: $ANDROID_JNI/libsipster_core.so ($(du -h "$ANDROID_JNI/libsipster_core.so" | cut -f1))"
echo "==> Done!"
