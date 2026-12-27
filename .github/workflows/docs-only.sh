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
skills_changed=false
while IFS= read -r -d '' path; do
  case "$path" in
    .agents/skills/*) skills_changed=true ;;
    *.md|*.mdx|*.rst) ;;
    docs/*|*/docs/*)
      case "$path" in
        *.png|*.jpg|*.jpeg|*.svg|*.webp|*.gif|*.pdf|*.txt) ;;
        *) exit 0 ;;
      esac ;;
    *) exit 0 ;;
  esac
done < "$files"
if [[ $skills_changed == true ]]; then
  # Read metadata only. Never run contributed skill scripts during classification.
  for dir in .agents/skills/*/; do
    [[ -d $dir ]] || continue
    if [[ -L ${dir%/} || -L ${dir}SKILL.md ]] || ! awk '
      NR == 1 { if ($0 != "---") exit 1; next }
      /^---$/ { closed = 1; exit }
      /^name:[[:space:]]+[^[:space:]]/ { name = 1 }
      /^description:[[:space:]]+[^[:space:]]/ { description = 1 }
      END { if (!(closed && name && description)) exit 1 }
    ' "${dir}SKILL.md"; then
      echo "Missing or invalid skill metadata in ${dir}SKILL.md" >&2
      exit 1
    fi
  done
fi
echo "docs_only=true" >> "$GITHUB_OUTPUT"
