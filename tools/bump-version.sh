#!/usr/bin/env bash
# Bumps each given mod's version in gradle.properties to the next major, minor, or patch version,
# as a -SNAPSHOT. It also starts an Unreleased section, saying there are no changes yet, at the top
# of the mod's CHANGELOG.md if it has none.
#
# A -SNAPSHOT is only moved up to that kind of version, so no version is skipped, e.g. "minor" makes
# 0.1.7-SNAPSHOT into 0.2.0-SNAPSHOT, but "patch" leaves it as it is.
#
# "release" drops the -SNAPSHOT instead, and names the Unreleased section after the version.
#
# Usage: tools/bump-version.sh major|minor|patch|release <mod>...
set -euo pipefail

source "$(dirname "$0")/versions.sh"

usage() {
    echo "Usage: $0 major|minor|patch|release <mod>..." >&2
    exit 1
}

fail() {
    echo "$1" >&2
    exit 1
}

# Prints the version after the given one, for the given part (e.g. minor)
next_version() {
    local part=$1 current=$2
    if [[ ! $current =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)(-SNAPSHOT)?$ ]]; then
        fail "Can't read the version: $current"
    fi
    local major=${BASH_REMATCH[1]}
    local minor=${BASH_REMATCH[2]}
    local patch=${BASH_REMATCH[3]}
    local snapshot=${BASH_REMATCH[4]}

    case $part in
        major)
            if [[ -z $snapshot || $minor -ne 0 || $patch -ne 0 ]]; then
                major=$((major + 1))
                minor=0
                patch=0
            fi
            echo "$major.$minor.$patch-SNAPSHOT"
            ;;
        minor)
            if [[ -z $snapshot || $patch -ne 0 ]]; then
                minor=$((minor + 1))
                patch=0
            fi
            echo "$major.$minor.$patch-SNAPSHOT"
            ;;
        patch)
            if [[ -z $snapshot ]]; then
                patch=$((patch + 1))
            fi
            echo "$major.$minor.$patch-SNAPSHOT"
            ;;
        release)
            echo "$major.$minor.$patch"
            ;;
    esac
}

# Starts an Unreleased section at the top of the changelog, if it has none
start_unreleased() {
    local changelog=$1
    if [[ $(grep -m 1 '^## ' "$changelog" || true) == "## Unreleased" ]]; then
        return
    fi

    local section='## Unreleased\n\nNo changes yet.\n'
    local updated
    updated=$(awk -v section="$section" '
        !started && /^## / { print section; started = 1 }
        { print }
        END { if (!started) print "\n" section }
    ' "$changelog")
    printf '%s\n' "$updated" > "$changelog"
}

# Succeeds if the changelog's Unreleased section lists any changes
lists_unreleased() {
    local unreleased
    unreleased=$(awk '/^## / { listing = ($0 == "## Unreleased"); next } listing' "$1")
    [[ -n $unreleased && $unreleased != *"No changes yet."* ]]
}

# Names the changelog's Unreleased section after the version
name_unreleased() {
    local changelog=$1 version=$2
    local updated
    updated=$(sed "s/^## Unreleased$/## $version/" "$changelog")
    printf '%s\n' "$updated" > "$changelog"
}

# Fails if a Seer's mod the mod uses is at a -SNAPSHOT, and isn't among the mods being released,
# as a release's ranges can't name a -SNAPSHOT
check_mods_used_released() {
    local mod=$1
    shift
    local used version
    for used in $(mods_used_by "$mod"); do
        version=$(mod_version "$used")
        if [[ $version == *-SNAPSHOT && " $* " != *" $used "* ]]; then
            fail "$mod uses $used, which is at $version, so release them together (e.g. tools/bump-version.sh release $used $mod)"
        fi
    done
}

# Fails if a Seer's mod that uses the mod, and isn't among the mods being released, has a newest
# release that doesn't allow the mod's new version, as the game wouldn't start with both
check_allowed_by_mods_using_it() {
    local mod=$1 version=$2
    shift 2
    local other tag
    for other in $(mods); do
        if [[ " $* " == *" $other "* ]] || ! mods_used_by "$other" | grep -x "$mod" > /dev/null; then
            continue
        fi

        tag=$(newest_release_tag "$other")
        if [[ -n $tag ]] && ! release_allows "$tag" "$mod" "$version"; then
            fail "$tag doesn't allow $mod $version, so release a new version of $other with it (e.g. tools/bump-version.sh patch $other, then tools/bump-version.sh release $mod $other)"
        fi
    done
}

[[ $# -ge 2 ]] || usage
part=$1
shift
[[ $part =~ ^(major|minor|patch|release)$ ]] || usage

# Every mod is checked before any is changed, so a mistake leaves them all as they were
for mod in "$@"; do
    current=$(mod_version "$mod")
    [[ -n $current ]] || fail "$mod has no version in gradle.properties"
    changelog="$root/$mod/CHANGELOG.md"
    [[ -f $changelog ]] || fail "$mod has no CHANGELOG.md"

    if [[ $part == release && $current != *-SNAPSHOT ]]; then
        fail "$mod is already released, at $current"
    fi
    # A version moved past before it's released for any Minecraft version would never be released
    if [[ $part != release && $current != *-SNAPSHOT && -z $(released_for "$mod") ]]; then
        fail "$mod $current isn't released yet, so wait for its release, then run git fetch --tags"
    fi
    if [[ $part == release ]]; then
        lists_unreleased "$changelog" || fail "$mod's CHANGELOG.md lists no unreleased changes"
        check_mods_used_released "$mod" "$@"
        check_allowed_by_mods_using_it "$mod" "${current%-SNAPSHOT}" "$@"
    fi
done

for mod in "$@"; do
    current=$(mod_version "$mod")
    changelog="$root/$mod/CHANGELOG.md"
    next=$(next_version "$part" "$current")
    if [[ $next == "$current" ]]; then
        echo "$mod: $current is already the next $part version"
        continue
    fi

    if [[ $part == release ]]; then
        name_unreleased "$changelog" "$next"
    else
        start_unreleased "$changelog"
    fi

    updated=$(sed "s/^version\.$mod=.*/version.$mod=$next/" "$properties")
    printf '%s\n' "$updated" > "$properties"

    echo "$mod: $current -> $next"
done
