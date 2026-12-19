# Functions for reading mods' versions, their release tags, and the mods they use, to be sourced.

root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
properties="$root/gradle.properties"

# Prints every mod with a version, other than the template, which is never released
mods() {
    sed -n 's/^version\.\(seers-[a-z0-9-]*\)=.*/\1/p' "$properties" | grep -vx seers-template
}

# Prints a mod's version, without the Minecraft version, e.g. 0.2.0-SNAPSHOT
mod_version() {
    sed -n "s/^version\.$1=//p" "$properties"
}

# Prints a mod's version as it was at the given tag, e.g. 0.2.0
mod_version_at() {
    local tag=$1 mod=$2
    git -C "$root" show "$tag:gradle.properties" | sed -n "s/^version\.$mod=//p"
}

# Prints the first version that may break what was built against the given one, e.g. 0.3.0 for
# 0.2.4, or 2.0.0 for 1.3.0, as a minor version can break things until 1.0.0. It must match the
# build's `nextBreaking`, which fills in the ranges between mods.
next_breaking() {
    local major minor
    IFS=. read -r major minor _ <<< "${1%-SNAPSHOT}"
    if [[ $major -eq 0 ]]; then
        echo "0.$((minor + 1)).0"
        return
    fi
    echo "$((major + 1)).0.0"
}

# Prints the other Seer's mods a mod depends on, or works with but doesn't need, from the ranges in
# its fabric.mod.json
mods_used_by() {
    jq -r '[.depends, .breaks] | map(keys? // []) | add | unique[] | select(startswith("seers-"))' \
        "$root/$1/src/main/resources/fabric.mod.json"
}

# Prints the Minecraft version every mod is built for, e.g. 26.4
minecraft_version() {
    sed -n 's/^minecraft = "\(.*\)"$/\1/p' "$root/gradle/libs.versions.toml"
}

# Prints the tag a mod's version is released as, e.g. seers-core/0.2.0+26.4
release_tag() {
    echo "$1/$(mod_version "$1")+$(minecraft_version)"
}

# Prints the path of a mod's built jar, e.g. seers-core/build/libs/seers-core-0.2.0+26.4.jar
mod_jar() {
    echo "$1/build/libs/$1-$(mod_version "$1")+$(minecraft_version).jar"
}

# Succeeds if the tag exists
tag_exists() {
    git -C "$root" rev-parse --quiet --verify "refs/tags/$1" > /dev/null
}

# Prints the tag of a mod's newest release for this Minecraft version in this commit's history
# (e.g. seers-core/0.2.1+26.4), or nothing if it has none
newest_release_tag() {
    git -C "$root" tag --merged HEAD --list "$1/*+$(minecraft_version)" | sort -V | tail -n 1
}

# Succeeds if a release, given by its tag, allows the given version of a Seer's mod it uses. A mod
# that didn't exist yet isn't in the release's ranges, so any version of it is allowed.
release_allows() {
    local tag=$1 used=$2 version=$3
    local released_with
    released_with=$(mod_version_at "$tag" "$used")
    [[ -z $released_with || $(next_breaking "$released_with") == "$(next_breaking "$version")" ]]
}

# Prints each Minecraft version a mod's version was released for, oldest first, e.g. 26.4
released_for() {
    git -C "$root" tag --list "$1/$(mod_version "$1")+*" | sed 's/.*+//' | sort -V
}

# Succeeds if the first version is older than the second, e.g. 26.4 and 26.10
older_than() {
    [[ $1 != "$2" && $(printf '%s\n' "$1" "$2" | sort -V | sed -n 1p) == "$1" ]]
}
