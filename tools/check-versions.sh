#!/usr/bin/env bash
# Checks that each mod is at a new version once its release no longer matches the mod, i.e. when
# its folder has changed since its version was released, or when its version was released for an
# older Minecraft version. A released version is then only ever one build.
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

failed=0
for mod in $(mods); do
    check_unchanged "$mod" || failed=1
    check_not_released_for_older "$mod" || failed=1
done

exit $failed
