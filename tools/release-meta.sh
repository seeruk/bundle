#!/usr/bin/env bash
# Writes release-meta.json for a built mod jar, following the schema consumed by mods.seeruk.dev.
#
# Usage: tools/release-meta.sh <mod> <jar> <notes-file> <out-file> <repo>
set -euo pipefail

source "$(dirname "$0")/versions.sh"

if [[ $# -ne 5 ]]; then
    echo "Usage: $0 <mod> <jar> <notes-file> <out-file> <repo>" >&2
    exit 1
fi

mod=$1
jar=$2
notes_file=$3
out_file=$4
repo=$5

version=$(mod_version "$mod")
mc_version=$(minecraft_version)
tag=$(release_tag "$mod")
filename=$(basename "$jar")
published_at=$(date -u +%Y-%m-%dT%H:%M:%SZ)
size_bytes=$(wc -c < "$jar" | tr -d '[:space:]')
if command -v sha256sum > /dev/null 2>&1; then
    sha256=$(sha256sum "$jar" | awk '{print $1}')
else
    sha256=$(shasum -a 256 "$jar" | awk '{print $1}')
fi

signer_workflow="$repo/.github/workflows/release.yml"
verify_command="gh attestation verify $filename --repo $repo --signer-workflow $signer_workflow"
# GitHub release asset URLs encode `/` and `+` in tags
encoded_tag=$(jq -rn --arg t "$tag" '$t | @uri')
download_url="https://github.com/$repo/releases/download/$encoded_tag/$filename"

manifest=$(unzip -p "$jar" fabric.mod.json)
dep_map=$(cat "$root/tools/dependencies.json")
icons_map=$(cat "$root/tools/icons/icons.json")
changelog=$(cat "$notes_file")

jq -n \
    --argjson manifest "$manifest" \
    --argjson dep_map "$dep_map" \
    --argjson icons_map "$icons_map" \
    --arg repo "$repo" \
    --arg mod "$mod" \
    --arg version "$version" \
    --arg mc_version "$mc_version" \
    --arg tag "$tag" \
    --arg published_at "$published_at" \
    --arg filename "$filename" \
    --arg download_url "$download_url" \
    --argjson size_bytes "$size_bytes" \
    --arg sha256 "$sha256" \
    --arg signer_workflow "$signer_workflow" \
    --arg verify_command "$verify_command" \
    --arg changelog "$changelog" \
    '
    def resolve_dep($id; $relation; $range):
      if ($id == "java" or $id == "minecraft" or $id == "fabricloader") then
        empty
      elif ($id | startswith("seers-")) then
        {
          source: "internal",
          id: $id,
          relation: $relation,
          versionRange: $range,
          loaders: ["fabric"]
        }
      elif ($dep_map[$id] != null) then
        $dep_map[$id] as $entry |
        if $entry.embedded == true then
          {
            source: $entry.source,
            coordinates: $entry.coordinates,
            relation: "embedded",
            versionRange: $range
          }
        elif $entry.source == "modrinth" then
          {
            source: "modrinth",
            slug: $entry.slug,
            name: $entry.name,
            relation: $relation,
            versionRange: $range,
            loaders: ["fabric"]
          }
        elif $entry.source == "internal" then
          {
            source: "internal",
            id: $entry.id,
            relation: $relation,
            versionRange: $range
          }
        else
          error("Unsupported dep_map entry for \($id)")
        end
      else
        error("Unknown dependency \($id) in \($mod)/fabric.mod.json — add it to tools/dependencies.json")
      end;

    def deps_from($obj; $relation):
      ($obj // {}) | to_entries | map(resolve_dep(.key; $relation; .value));

    ($manifest.custom.seeruk // error("\($mod) is missing custom.seeruk in fabric.mod.json")) as $meta |
    ($manifest.depends.java // ">=25" | ltrimstr(">=")) as $java_version |
    (if $manifest.icon then
      "https://raw.githubusercontent.com/\($repo)/\($tag | gsub("\\+"; "%2B"))/\($mod)/src/main/resources/\($manifest.icon)"
     else null end) as $icon_url |
    ($icons_map.mods[$mod] // null) as $icon_entry |
    (if $icon_entry != null then
      {
        symbol: $icon_entry.symbol,
        colour: $icon_entry.colour,
        symbolColour: ($icon_entry.symbolColour // $icons_map.defaults.symbolColour // "#ffffff")
      }
     else null end) as $icon_spec |
    {
      schemaVersion: 1,
      id: $manifest.id,
      name: $manifest.name,
      summary: $manifest.description,
      repo: $repo,
      version: $version,
      tag: $tag,
      publishedAt: $published_at,
      license: $manifest.license,
      categories: $meta.categories,
      sides: $meta.sides,
      docsPath: $meta.docsPath,
      artifacts: [
        {
          kind: "mod",
          filename: $filename,
          url: $download_url,
          license: $manifest.license,
          sizeBytes: $size_bytes,
          hashes: { sha256: $sha256 },
          mcVersions: [$mc_version],
          mcRange: $manifest.depends.minecraft,
          loaders: ["fabric"],
          javaVersion: $java_version,
          attestation: {
            repo: $repo,
            signerWorkflow: $signer_workflow,
            subject: $filename,
            verifyCommand: $verify_command
          }
        }
      ],
      dependencies: (
        deps_from($manifest.depends; "required") +
        deps_from($manifest.suggests; "optional") +
        deps_from($manifest.breaks; "breaks")
      ),
      changelog: $changelog
    }
    + (if $icon_spec != null then { icon: $icon_spec } else {} end)
    + (if $icon_url != null then { iconUrl: $icon_url } else {} end)
    ' > "$out_file"
