#!/usr/bin/env bash
# Prints each mod that's at a released version with no tag yet, so it's due to be released, one per
# line, after the mods it depends on.
#
# Usage: tools/pending-releases.sh
set -euo pipefail

source "$(dirname "$0")/versions.sh"

pending=()
for mod in $(mods); do
    if [[ $(mod_version "$mod") != *-SNAPSHOT ]] && ! tag_exists "$(release_tag "$mod")"; then
        pending+=("$mod")
    fi
done

if [[ ${#pending[@]} -eq 0 ]]; then
    exit 0
fi

# Each pair is a mod, then a mod that depends on it, so `tsort` prints the mods depended on first.
# Each mod is also paired with itself, so ones with no dependencies are printed too. Then only the
# mods due are kept, as the mods they depend on may already be released.
for mod in "${pending[@]}"; do
    echo "$mod $mod"
    jq -r '.depends | keys[] | select(startswith("seers-"))' \
        "$root/$mod/src/main/resources/fabric.mod.json" | sed "s/\$/ $mod/"
done | tsort | grep -xF -f <(printf '%s\n' "${pending[@]}")
