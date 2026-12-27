#!/usr/bin/env bash
# Default to full checks for manual runs, empty diffs and unavailable history.
set -euo pipefail

# Test the same NUL-delimited path filter that handles the Git diff.
classify() {
  local path result=docs
  while IFS= read -r -d '' path; do
    case "$path" in
      .github/workflows/docs-only.sh) ;;
      .agents/skills/*) result=skills ;;
      *.md|*.mdx|*.rst) ;;
      docs/*|*/docs/*)
        case "$path" in
          *.png|*.jpg|*.jpeg|*.svg|*.webp|*.gif|*.pdf|*.txt) ;;
          *) result=full; break ;;
        esac ;;
      *) result=full; break ;;
    esac
  done
  echo "$result"
}

expect() {
  local expected=$1 actual
  shift
  actual=$(printf '%s\0' "$@" | classify)
  if [[ $actual != "$expected" ]]; then
    echo "Expected $expected, got $actual for $*" >&2
    exit 1
  fi
}

filter=.github/workflows/docs-only.sh
skill=.agents/skills/example/scripts/search.py
expect docs "$filter"
expect docs README.md AGENTS.md "docs/screen shot.png"
expect skills "$skill" "$filter" CONTRIBUTING.md
expect full "$filter" apps/looper/src/Main.kt
expect full "$skill" apps/looper/web/src/app.ts README.md
expect full .github/workflows/looper.yml "$filter"
expect full "$filter" .github/actions/android-checks/action.yml
expect full .gitattributes
expect full docs/build.sh
echo "Path filter tests passed"
if [[ ${1:-} == --test ]]; then exit 0; fi

case "${GITHUB_EVENT_NAME:-}" in
  pull_request) range="$BASE_SHA...$HEAD_SHA" ;;
  push) range="$BASE_SHA..$HEAD_SHA" ;;
  *) exit 0 ;;
esac

files=$(mktemp)
trap 'rm -f "$files"' EXIT
git diff --no-renames --name-only -z "$range" -- > "$files"
[[ -s $files ]] || exit 0
result=$(classify < "$files")
[[ $result == docs || $result == skills ]] || exit 0
if [[ $result == skills ]]; then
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
