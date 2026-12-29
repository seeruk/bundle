#!/usr/bin/env bash
# Checks that each mod is at a new version once its release no longer matches the mod, i.e. when
# its folder has changed since its version was released, when its version was released for an
# older Minecraft version, or when its release doesn't work with the versions of the Seer's mods it
# uses. A released version is then only ever one build. A mod at a -SNAPSHOT is also checked
# against its newest release, so a mod it uses can't be released at a version that release doesn't
# allow, unless the mod is released too.
#
# Usage: tools/check-versions.sh
set -euo pipefail

source "$(dirname "$0")/versions.sh"

# Fails if the mod's folder has changed since its version was released for this Minecraft version
check_unchanged() {
    local mod=$1
    local tag
    tag=$(release_tag "$mod")
    if ! tag_exists "$tag" || git -C "$root" diff --quiet "$tag" -- "$mod"; then
        return 0
    fi

    echo "$mod has changed since $tag, so it needs a new version (e.g. tools/bump-version.sh patch $mod)" >&2
    return 1
}

# Fails if the mod's version was released for an older Minecraft version, and not yet for this
# one, as building for a newer Minecraft version changes the mod too
check_not_released_for_older() {
    local mod=$1
    local minecraft released
    if tag_exists "$(release_tag "$mod")"; then
        return 0
    fi

    minecraft=$(minecraft_version)
    for released in $(released_for "$mod"); do
        if older_than "$released" "$minecraft"; then
            echo "$mod $(mod_version "$mod") was released for Minecraft $released, so it needs a new version for $minecraft (e.g. tools/bump-version.sh patch $mod)" >&2
            return 1
        fi
    done
}

# Fails if a Seer's mod the mod uses has moved past the versions the mod's newest release allows,
# e.g. Core moving to 0.3.0-SNAPSHOT when the mod was released with Core 0.2.1, as the release's
# range for it ends before 0.3.0. A mod at a -SNAPSHOT only fails once the mod it uses is released,
# as until then they can still be released together.
check_works_with_mods_used() {
    local mod=$1
    local version tag used used_version failed=0
    version=$(mod_version "$mod")
    # A mod at a released version with no tag yet is about to be released, with new ranges
    if [[ $version != *-SNAPSHOT ]] && ! tag_exists "$(release_tag "$mod")"; then
        return 0
    fi
    tag=$(newest_release_tag "$mod")
    if [[ -z $tag ]]; then
        return 0
    fi

    for used in $(mods_used_by "$mod"); do
        used_version=$(mod_version "$used")
        if release_allows "$tag" "$used" "$used_version"; then
            continue
        fi

        if [[ $version != *-SNAPSHOT ]]; then
            echo "$tag only allows $used before $(next_breaking "$(mod_version_at "$tag" "$used")"), so it needs a new version (e.g. tools/bump-version.sh patch $mod)" >&2
            failed=1
        elif [[ $used_version != *-SNAPSHOT ]]; then
            echo "$tag doesn't allow $used $used_version, so $mod $version needs releasing too (e.g. tools/bump-version.sh release $mod)" >&2
            failed=1
        fi
    done
    return $failed
}

# Fails if a releasable mod is missing custom.seeruk metadata required for release-meta.json, or
# declares a non-Seer's dependency missing from tools/dependencies.json.
check_release_metadata() {
    local mod=$1
    local manifest="$root/$mod/src/main/resources/fabric.mod.json"
    local failed=0

    if ! jq -e '
        .custom.seeruk as $m |
        ($m.categories | type == "array" and length > 0 and all(.[]; type == "string" and test("^[a-z0-9-]+$"))) and
        ($m.docsPath | type == "string") and
        ($m.sides.server | type == "string") and
        ($m.sides.client | type == "string")
    ' "$manifest" > /dev/null; then
        echo "$mod/src/main/resources/fabric.mod.json is missing custom.seeruk (categories, sides, docsPath)" >&2
        failed=1
    fi

    local dep
    for dep in $(jq -r '[.depends, .suggests, .breaks] | map(keys? // []) | add | unique[]' "$manifest"); do
        if [[ $dep == java || $dep == minecraft || $dep == fabricloader || $dep == seers-* ]]; then
            continue
        fi
        if ! jq -e --arg dep "$dep" 'has($dep)' "$root/tools/dependencies.json" > /dev/null; then
            echo "$mod references unknown dependency '$dep' — add it to tools/dependencies.json" >&2
            failed=1
        fi
    done

    return $failed
}

failed=0
for mod in $(mods); do
    check_unchanged "$mod" || failed=1
    check_not_released_for_older "$mod" || failed=1
    check_works_with_mods_used "$mod" || failed=1
    check_release_metadata "$mod" || failed=1
done

exit $failed
