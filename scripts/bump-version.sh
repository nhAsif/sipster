#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

GRADLE_FILE="composeApp/build.gradle.kts"
ANDROID_RUNTIME_FILE="composeApp/src/androidMain/kotlin/org/sipster/platform/SipRuntime.kt"
VIEWMODEL_FILE="composeApp/src/commonMain/kotlin/org/sipster/viewmodel/SipViewModel.kt"
DESKTOP_MAIN_FILE="composeApp/src/desktopMain/kotlin/org/sipster/Main.kt"
DESKTOP_TEST_FILE="composeApp/src/desktopTest/kotlin/org/sipster/ui/SipsterUiTest.kt"

VERSION_FILES=(
  "$GRADLE_FILE"
  "$ANDROID_RUNTIME_FILE"
  "$VIEWMODEL_FILE"
  "$DESKTOP_MAIN_FILE"
  "$DESKTOP_TEST_FILE"
)

usage() {
  cat <<'EOF'
Usage: scripts/bump-version.sh <version|patch|minor|major> [options]

Updates the app version across Gradle, Android, Desktop, common ViewModel,
and UI tests.

Examples:
  scripts/bump-version.sh 1.0.5
  scripts/bump-version.sh v1.0.5 --commit
  scripts/bump-version.sh patch --tag
  scripts/bump-version.sh minor --push
  scripts/bump-version.sh patch --dry-run

Options:
  --commit     Stage the version files and commit ("Bump version to X.Y.Z")
  --tag        Commit and create git tag vX.Y.Z (implies --commit)
  --push       Commit, tag vX.Y.Z, and push branch + tag to origin (implies --tag)
  --dry-run    Print the resolved version and target files without modifying anything
  -h, --help   Show this help text
EOF
}

TARGET=""
DO_COMMIT=false
DO_TAG=false
DO_PUSH=false
DRY_RUN=false

for arg in "$@"; do
  case "$arg" in
    -h|--help)
      usage
      exit 0
      ;;
    --commit)
      DO_COMMIT=true
      ;;
    --tag)
      DO_COMMIT=true
      DO_TAG=true
      ;;
    --push)
      DO_COMMIT=true
      DO_TAG=true
      DO_PUSH=true
      ;;
    --dry-run)
      DRY_RUN=true
      ;;
    -*)
      echo "ERROR: Unknown option '$arg'" >&2
      usage
      exit 1
      ;;
    *)
      if [[ -z "$TARGET" ]]; then
        TARGET="$arg"
      else
        echo "ERROR: Unexpected argument '$arg'" >&2
        usage
        exit 1
      fi
      ;;
  esac
done

if [[ -z "$TARGET" ]]; then
  echo "ERROR: Missing version or bump type (patch|minor|major|X.Y.Z)." >&2
  usage
  exit 1
fi

for file in "${VERSION_FILES[@]}"; do
  if [[ ! -f "$file" ]]; then
    echo "ERROR: Expected version file not found: $file" >&2
    exit 1
  fi
done

CURRENT_VERSION="$(sed -n 's/.*?: "\([0-9][0-9]*\.[0-9][0-9]*\.[0-9][0-9]*[^"]*\)".*/\1/p' "$GRADLE_FILE" | head -n 1)"
if [[ -z "$CURRENT_VERSION" ]]; then
  echo "ERROR: Could not detect current version in $GRADLE_FILE" >&2
  exit 1
fi

case "$TARGET" in
  patch|minor|major)
    if [[ ! "$CURRENT_VERSION" =~ ^([0-9]+)\.([0-9]+)\.([0-9]+) ]]; then
      echo "ERROR: Current version '$CURRENT_VERSION' is not simple X.Y.Z; pass an explicit version instead." >&2
      exit 1
    fi
    MAJOR="${BASH_REMATCH[1]}"
    MINOR="${BASH_REMATCH[2]}"
    PATCH="${BASH_REMATCH[3]}"
    case "$TARGET" in
      patch) PATCH=$((PATCH + 1)) ;;
      minor) MINOR=$((MINOR + 1)); PATCH=0 ;;
      major) MAJOR=$((MAJOR + 1)); MINOR=0; PATCH=0 ;;
    esac
    NEW_VERSION="${MAJOR}.${MINOR}.${PATCH}"
    ;;
  *)
    NEW_VERSION="${TARGET#v}"
    if [[ ! "$NEW_VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+([.-][0-9A-Za-z.-]+)?$ ]]; then
      echo "ERROR: Version '$TARGET' must be patch|minor|major or semver X.Y.Z (e.g. 1.0.5)." >&2
      exit 1
    fi
    ;;
esac

NEW_TAG="v${NEW_VERSION}"

if [[ "$NEW_VERSION" == "$CURRENT_VERSION" ]]; then
  echo "ERROR: New version ($NEW_VERSION) matches current version ($CURRENT_VERSION)." >&2
  exit 1
fi

echo "Current version: $CURRENT_VERSION"
echo "New version:     $NEW_VERSION ($NEW_TAG)"

if [[ "$DRY_RUN" == true ]]; then
  echo "Dry run — files that would be updated:"
  for file in "${VERSION_FILES[@]}"; do
    echo "  - $file"
  done
  exit 0
fi

if [[ "$DO_TAG" == true ]]; then
  if git rev-parse "$NEW_TAG" >/dev/null 2>&1; then
    echo "ERROR: Git tag '$NEW_TAG' already exists locally." >&2
    exit 1
  fi
fi

replace_in_file() {
  local file="$1"
  local pattern="$2"
  local replacement="$3"
  local tmp_file
  tmp_file="$(mktemp)"
  if ! sed -E "s|$pattern|$replacement|g" "$file" > "$tmp_file"; then
    rm -f "$tmp_file"
    echo "ERROR: Failed to process $file" >&2
    exit 1
  fi
  if cmp -s "$file" "$tmp_file"; then
    rm -f "$tmp_file"
    echo "ERROR: Expected version pattern not matched in $file" >&2
    exit 1
  fi
  mv "$tmp_file" "$file"
}

replace_in_file \
  "$GRADLE_FILE" \
  '(\?: ")[0-9]+\.[0-9]+\.[0-9]+([^"]*)(")' \
  "\1${NEW_VERSION}\3"

replace_in_file \
  "$ANDROID_RUNTIME_FILE" \
  '(appVersion = ")v?[0-9]+\.[0-9]+\.[0-9]+([^"]*)(")' \
  "\1${NEW_TAG}\3"

replace_in_file \
  "$VIEWMODEL_FILE" \
  '(appVersion: String = ")v?[0-9]+\.[0-9]+\.[0-9]+([^"]*)(")' \
  "\1${NEW_TAG}\3"

replace_in_file \
  "$DESKTOP_MAIN_FILE" \
  '(appVersion = ")v?[0-9]+\.[0-9]+\.[0-9]+([^"]*)(")' \
  "\1${NEW_TAG}\3"

replace_in_file \
  "$DESKTOP_TEST_FILE" \
  '(appVersion = ")v?[0-9]+\.[0-9]+\.[0-9]+([^"]*)(")' \
  "\1${NEW_TAG}\3"

echo "Updated version in:"
for file in "${VERSION_FILES[@]}"; do
  echo "  - $file"
done

if [[ "$DO_COMMIT" == true ]]; then
  git add -- "${VERSION_FILES[@]}"
  git commit -m "Bump version to ${NEW_VERSION}"
fi

if [[ "$DO_TAG" == true ]]; then
  git tag -a "$NEW_TAG" -m "Release ${NEW_TAG}"
  echo "Created tag $NEW_TAG"
fi

if [[ "$DO_PUSH" == true ]]; then
  CURRENT_BRANCH="$(git rev-parse --abbrev-ref HEAD)"
  echo "Pushing $CURRENT_BRANCH and $NEW_TAG to origin..."
  git push origin "$CURRENT_BRANCH" "$NEW_TAG"
fi
