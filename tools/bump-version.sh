#!/usr/bin/env bash
# Bumps every mod's version in gradle.properties to the next major, minor, or patch version, as a
# -SNAPSHOT. It also starts an Unreleased section, saying there are no changes yet, at the top of
# CHANGELOG.md if it has none.
#
# A -SNAPSHOT is only moved up to that kind of version, so no version is skipped, e.g. "minor" makes
# 0.1.7-SNAPSHOT into 0.2.0-SNAPSHOT, but "patch" leaves it as it is.
#
# Usage: tools/bump-version.sh major|minor|patch
set -euo pipefail

usage() {
    echo "Usage: $0 major|minor|patch" >&2
    exit 1
}

[[ $# -eq 1 ]] || usage
part=$1

root=$(cd "$(dirname "$0")/.." && pwd)
properties="$root/gradle.properties"
changelog="$root/CHANGELOG.md"

current=$(sed -n 's/^version=//p' "$properties")
if [[ ! $current =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)(-SNAPSHOT)?\+(.+)$ ]]; then
    echo "Can't read the version in gradle.properties: $current" >&2
    exit 1
fi
major=${BASH_REMATCH[1]}
minor=${BASH_REMATCH[2]}
patch=${BASH_REMATCH[3]}
snapshot=${BASH_REMATCH[4]}
minecraft=${BASH_REMATCH[5]}

case $part in
    major)
        if [[ -z $snapshot || $minor -ne 0 || $patch -ne 0 ]]; then
            major=$((major + 1))
            minor=0
            patch=0
        fi
        ;;
    minor)
        if [[ -z $snapshot || $patch -ne 0 ]]; then
            minor=$((minor + 1))
            patch=0
        fi
        ;;
    patch)
        if [[ -z $snapshot ]]; then
            patch=$((patch + 1))
        fi
        ;;
    *)
        usage
        ;;
esac

next="$major.$minor.$patch-SNAPSHOT+$minecraft"
if [[ $next == "$current" ]]; then
    echo "$current is already the next $part version"
    exit 0
fi

updated=$(sed "s/^version=.*/version=$next/" "$properties")
printf '%s\n' "$updated" > "$properties"

if [[ $(grep -m 1 '^## ' "$changelog") != "## Unreleased" ]]; then
    section='## Unreleased\n\nNo changes yet.\n'
    updated=$(awk -v section="$section" '!started && /^## / { print section; started = 1 } { print }' "$changelog")
    printf '%s\n' "$updated" > "$changelog"
fi

echo "$current -> $next"
