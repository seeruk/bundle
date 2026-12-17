# Functions for reading mods' versions and release tags, to be sourced.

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

# Prints each Minecraft version a mod's version was released for, oldest first, e.g. 26.4
released_for() {
    git -C "$root" tag --list "$1/$(mod_version "$1")+*" | sed 's/.*+//' | sort -V
}

# Succeeds if the first version is older than the second, e.g. 26.4 and 26.10
older_than() {
    [[ $1 != "$2" && $(printf '%s\n' "$1" "$2" | sort -V | sed -n 1p) == "$1" ]]
}
