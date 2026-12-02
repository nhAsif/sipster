#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

usage() {
  cat <<'EOF'
Usage: scripts/release.sh <version-tag> [options]

Triggers a release build & publication exclusively via GitHub Actions
(.github/workflows/release.yml) — performs no local builds.

Examples:
  scripts/release.sh v1.0.0
  scripts/release.sh v1.0.1 --no-watch
  scripts/release.sh v1.0.0 --dispatch

Options:
  --dispatch   Trigger release.yml via workflow_dispatch instead of pushing a new git tag
  --no-watch   Return immediately after triggering GitHub Actions without waiting
  -h, --help   Show this help text
EOF
}

if [[ $# -lt 1 ]]; then
  usage
  exit 1
fi

TAG=""
DISPATCH=false
WATCH=true

for arg in "$@"; do
  case "$arg" in
    -h|--help)
      usage
      exit 0
      ;;
    --dispatch)
      DISPATCH=true
      ;;
    --no-watch)
      WATCH=false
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

if [[ ! -d "$ROOT/.git" ]]; then
  echo "ERROR: Not a git repository." >&2
  exit 1
fi

if ! command -v gh >/dev/null 2>&1; then
  echo "ERROR: GitHub CLI (gh) is required." >&2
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

if [[ -n "$(git status --porcelain)" ]]; then
  echo "ERROR: Working tree is dirty. Commit or stash changes before releasing." >&2
  exit 1
fi

CURRENT_BRANCH="$(git rev-parse --abbrev-ref HEAD)"
echo "==> Pushing $CURRENT_BRANCH to origin..."
git push origin "$CURRENT_BRANCH"

if [[ "$DISPATCH" == true ]]; then
  echo "==> Dispatching GitHub Actions Release workflow for $TAG..."
  gh workflow run release.yml --ref "$CURRENT_BRANCH" -f "version=$TAG"
else
  if git rev-parse "$TAG" >/dev/null 2>&1 || git ls-remote --tags origin "refs/tags/$TAG" | grep -q "$TAG"; then
    echo "ERROR: Tag '$TAG' already exists. Use a new tag or pass --dispatch to re-run via workflow_dispatch." >&2
    exit 1
  fi
  echo "==> Creating and pushing annotated tag $TAG..."
  git tag -a "$TAG" -m "Release $TAG"
  git push origin "$TAG"
fi

if [[ "$WATCH" == false ]]; then
  echo "==> GitHub Actions release triggered for $TAG."
  exit 0
fi

echo "==> Locating triggered GitHub Actions Release run..."
RUN_ID=""
for _ in $(seq 1 15); do
  RUN_ID="$(gh run list --workflow=release.yml --limit 5 --json databaseId,headBranch,event,status --jq '
    map(select(.status == "queued" or .status == "in_progress")) | .[0].databaseId // empty
  ' || true)"
  if [[ -n "$RUN_ID" ]]; then
    break
  fi
  sleep 2
done

if [[ -z "$RUN_ID" ]]; then
  RUN_ID="$(gh run list --workflow=release.yml --limit 1 --json databaseId --jq '.[0].databaseId // empty' || true)"
fi

if [[ -n "$RUN_ID" ]]; then
  echo "==> Watching GitHub Actions run $RUN_ID..."
  gh run watch "$RUN_ID" --exit-status
fi

echo "==> GitHub Release $TAG published via GitHub Actions:"
gh release view "$TAG" --json url,tagName,assets --jq '{url, tagName, assets: [.assets[] | {name, size}]}'
