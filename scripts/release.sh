#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

usage() {
  cat <<'EOF'
Usage: scripts/release.sh <version-tag> [options]

Examples:
  scripts/release.sh v1.0.0
  scripts/release.sh v1.0.0 --build-only
  scripts/release.sh v1.0.1 --draft

Options:
  --build-only   Build and audit release artifacts into dist/ without tagging or publishing
  --draft        Create the GitHub Release as a draft
  --skip-tests   Skip cargo test and Gradle desktopTest
  --allow-dirty  Allow uncommitted git changes (useful with --build-only)
  -h, --help     Show this help text
EOF
}

if [[ $# -lt 1 ]]; then
  usage
  exit 1
fi

TAG=""
BUILD_ONLY=false
DRAFT=false
SKIP_TESTS=false
ALLOW_DIRTY=false

for arg in "$@"; do
  case "$arg" in
    -h|--help)
      usage
      exit 0
      ;;
    --build-only)
      BUILD_ONLY=true
      ;;
    --draft)
      DRAFT=true
      ;;
    --skip-tests)
      SKIP_TESTS=true
      ;;
    --allow-dirty)
      ALLOW_DIRTY=true
      ;;
    -*)
      echo "ERROR: Unknown option '$arg'" >&2
      usage
      exit 1
      ;;
    *)
      if [[ -z "$TAG" ]]; then
        TAG="$arg"
      else
        echo "ERROR: Unexpected argument '$arg'" >&2
        usage
        exit 1
      fi
      ;;
  esac
done

if [[ -z "$TAG" ]]; then
  echo "ERROR: Missing version tag (e.g. v1.0.0)" >&2
  exit 1
fi

if [[ ! "$TAG" =~ ^v[0-9]+\.[0-9]+\.[0-9]+([.-][0-9A-Za-z.-]+)?$ ]]; then
  echo "ERROR: Version tag '$TAG' must follow semver format vX.Y.Z (e.g. v1.0.0)" >&2
  exit 1
fi

VERSION_NAME="${TAG#v}"
MAX_APK_BYTES=$((15 * 1024 * 1024))

if [[ -d "$ROOT/.git" && "$ALLOW_DIRTY" == false ]]; then
  if [[ -n "$(git status --porcelain)" ]]; then
    echo "ERROR: Working tree is dirty. Commit or stash changes first (or pass --allow-dirty)." >&2
    exit 1
  fi
fi

if [[ "$BUILD_ONLY" == false ]]; then
  if [[ ! -d "$ROOT/.git" ]]; then
    echo "ERROR: Not a git repository. Run git init and commit first." >&2
    exit 1
  fi
  if ! command -v gh >/dev/null 2>&1; then
    echo "ERROR: GitHub CLI (gh) is required to publish a release." >&2
    exit 1
  fi
  if ! gh auth status >/dev/null 2>&1; then
    echo "ERROR: GitHub CLI is not authenticated. Run 'gh auth login' first." >&2
    exit 1
  fi
  if ! git remote get-url origin >/dev/null 2>&1; then
    echo "ERROR: Git remote 'origin' is not configured." >&2
    exit 1
  fi
fi

if [[ -z "${SIPSTER_VERSION_CODE:-}" ]]; then
  if [[ -d "$ROOT/.git" ]] && git rev-parse --verify HEAD >/dev/null 2>&1; then
    export SIPSTER_VERSION_CODE="$(git rev-list --count HEAD)"
  else
    export SIPSTER_VERSION_CODE="1"
  fi
fi
export SIPSTER_VERSION_NAME="$VERSION_NAME"

echo "==> Preparing SIPster release $TAG (versionName=$SIPSTER_VERSION_NAME, versionCode=$SIPSTER_VERSION_CODE)"

if [[ "$SKIP_TESTS" == false ]]; then
  echo "==> [1/5] Running Rust unit tests..."
  (cd "$ROOT/rust-core" && cargo test)
else
  echo "==> [1/5] Skipping Rust tests (--skip-tests)"
fi

echo "==> [2/5] Building Rust native libraries (host desktop + Android arm64-v8a)..."
bash "$ROOT/scripts/build-rust.sh"

if [[ "$SKIP_TESTS" == false ]]; then
  echo "==> [3/5] Running Compose Desktop tests..."
  ./gradlew :composeApp:desktopTest --no-daemon
else
  echo "==> [3/5] Skipping Desktop tests (--skip-tests)"
fi

echo "==> [4/5] Building Android release APK & Desktop uber-JAR..."
./gradlew :composeApp:assembleRelease :composeApp:packageUberJarForCurrentOS --no-daemon

APK_SRC="$ROOT/composeApp/build/outputs/apk/release/composeApp-release.apk"
if [[ ! -f "$APK_SRC" ]]; then
  echo "ERROR: Release APK not found at $APK_SRC" >&2
  exit 1
fi

APK_BYTES=$(stat -c%s "$APK_SRC" 2>/dev/null || wc -c <"$APK_SRC")
echo "    Release APK size: $APK_BYTES bytes ($((APK_BYTES / 1024)) KiB)"
if (( APK_BYTES >= MAX_APK_BYTES )); then
  echo "ERROR: Release APK ($APK_BYTES bytes) exceeds strict 15 MB ($MAX_APK_BYTES bytes) limit!" >&2
  exit 1
fi

DIST_DIR="$ROOT/dist/$TAG"
rm -rf "$DIST_DIR"
mkdir -p "$DIST_DIR"

APK_OUT="$DIST_DIR/sipster-${VERSION_NAME}-android-arm64-v8a.apk"
cp "$APK_SRC" "$APK_OUT"

JAR_SRC="$(find "$ROOT/composeApp/build/compose/jars" -maxdepth 1 -type f -name '*.jar' | head -n 1 || true)"
ARTIFACTS=("$APK_OUT")
if [[ -n "$JAR_SRC" && -f "$JAR_SRC" ]]; then
  OS_TAG="$(uname -s | tr '[:upper:]' '[:lower:]')"
  ARCH_TAG="$(uname -m)"
  JAR_OUT="$DIST_DIR/sipster-${VERSION_NAME}-desktop-${OS_TAG}-${ARCH_TAG}.jar"
  cp "$JAR_SRC" "$JAR_OUT"
  ARTIFACTS+=("$JAR_OUT")
fi

(
  cd "$DIST_DIR"
  sha256sum ./* > SHA256SUMS.txt
)
ARTIFACTS+=("$DIST_DIR/SHA256SUMS.txt")

echo "==> [5/5] Packaged release artifacts in $DIST_DIR:"
ls -lh "$DIST_DIR"

if [[ "$BUILD_ONLY" == true ]]; then
  echo "==> Build-only mode complete."
  exit 0
fi

CURRENT_BRANCH="$(git rev-parse --abbrev-ref HEAD)"
if git rev-parse "$TAG" >/dev/null 2>&1; then
  echo "ERROR: Git tag '$TAG' already exists locally." >&2
  exit 1
fi

echo "==> Tagging $TAG and pushing to origin ($CURRENT_BRANCH)..."
git tag -a "$TAG" -m "Release $TAG"
git push origin "$CURRENT_BRANCH"
git push origin "$TAG"

GH_ARGS=(
  "$TAG"
  "${ARTIFACTS[@]}"
  --title "SIPster $TAG"
  --generate-notes
)
if [[ "$DRAFT" == true ]]; then
  GH_ARGS+=(--draft)
fi

echo "==> Publishing GitHub Release $TAG..."
gh release create "${GH_ARGS[@]}"
echo "==> Released SIPster $TAG successfully!"
