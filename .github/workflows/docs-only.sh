#!/usr/bin/env bash
# Default to full checks for manual runs, empty diffs and unavailable history.
set -euo pipefail
case "${GITHUB_EVENT_NAME:-}" in
  pull_request) range="$BASE_SHA...$HEAD_SHA" ;;
  push) range="$BASE_SHA..$HEAD_SHA" ;;
  *) exit 0 ;;
esac

files=$(mktemp)
trap 'rm -f "$files"' EXIT
git diff --no-renames --name-only -z "$range" -- > "$files"
[[ -s $files ]] || exit 0
while IFS= read -r -d '' path; do
  case "$path" in
    *.md|*.mdx|*.rst) ;;
    docs/*|*/docs/*)
      case "$path" in
        *.png|*.jpg|*.jpeg|*.svg|*.webp|*.gif|*.pdf|*.txt) ;;
        *) exit 0 ;;
      esac ;;
    *) exit 0 ;;
  esac
done < "$files"
echo "docs_only=true" >> "$GITHUB_OUTPUT"
