#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

version=$(sed -n 's/^ *versionName = "\([^"]*\)".*/\1/p' build.gradle.kts | tr -d '\r')
code=$(sed -n 's/^ *versionCode = \([0-9]*\).*/\1/p' build.gradle.kts | tr -d '\r')
number='(0|[1-9][0-9]*)'
pattern="^$number[.]$number[.]$number(-beta[.][1-9][0-9]*)?$"
if ! [[ "$version" =~ $pattern && "$code" =~ ^[1-9][0-9]*$ ]]; then
    echo "Expected a semantic version and positive Android version code" >&2
    exit 1
fi
notes="docs/releases/$version.md"
if ! awk -v version="$version" '
    { sub(/\r$/, "") }
    NR == 1 { app = ($0 == "# Handy2 Looper"); next }
    /^# / { extra = 1 }
    NF && !meta { meta = $0 }
    END { exit !(app && !extra && meta == "Android · " version) }
' "$notes"; then
    echo "Missing or mismatched release notes in $notes" >&2
    exit 1
fi
for section in 'TL;DR' 'Features' 'Fixes' 'Breaking changes' 'Included pull requests'; do
    if ! tr -d '\r' < "$notes" | grep -Fx "## $section" > /dev/null; then
        echo "Missing $section in $notes" >&2
        exit 1
    fi
done
echo "Handy2 Looper $version (Android version code $code)"
if [[ ${1:-} == --check ]]; then
    exit 0
fi
bash ./gradlew testReleaseUnitTest lintRelease assembleRelease "$@"
mkdir -p dist
target="dist/handy2-looper-$version-unsigned.apk"
cp build/outputs/apk/release/Handy2Looper-release-unsigned.apk "$target"
echo "Unsigned APK for signing: $target"
