#!/usr/bin/env bash
set -euo pipefail

gh api "repos/$RELEASE_REPO" --jq .full_name
latest="$(gh release view --repo "$RELEASE_REPO" --json tagName --jq .tagName 2>/dev/null || true)"
if [[ "$latest" == vibe-v* ]]; then
  gh release download "$latest" --repo "$RELEASE_REPO" -p version.json -O "$1"
fi
