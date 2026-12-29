# Changelog

## 0.4.3

- Added icon metadata to release-meta.json for mods.seeruk.dev.

## 0.4.2

- Added release metadata for mods.seeruk.dev.

## 0.4.1

### Changes

- Added `/resourcezones add biome <biome> [radius] [x z]` and
  `/resourcezones remove biome <biome> [radius] [x z]` to flood-fill connected `2×2` chunk tiles
  matching a biome without loading chunks.
- Added `/resourcezones remove zone [x z]` to stage removing an entire resource zone connected along
  chunk sides.

## 0.4.0

### Upgrading

- `commit` and `discard` have moved from `/resourcezones edit` to `/resourcezones commit` and
  `/resourcezones discard`.
- `/resourcezones particles` has moved to `/resourcezones borders`, with `on` and `off` separate
  from particle settings (`/resourcezones borders particles <low|medium|high>` and
  `/resourcezones borders particles style <band|wall>`).
- Config settings have moved from `particles` to `borders` (`colour` and `particles.radius_blocks`),
  and messages have moved from `messages.particles` to `messages.borders` (`status`, `turned_on`,
  `turned_off`, and `particles.{settings, intensity_set, style_set}`). If you customised either,
  update your `config.yml`.
- Existing saved player particle settings still load (including legacy `off`). Borders start off
  until turned on with `/resourcezones borders on`, and your preferred particle intensity is kept
  when turning them off.
- With Seer's Discord installed, update it to 0.2.2 or newer.

### Changes

- `/resourcezones add` and `/resourcezones remove` now stage changes for players (starting a paused
  edit if you aren't already editing) instead of applying them straight away. From the console,
  they still apply immediately.
- `/resourcezones add` and `/resourcezones remove` now accept an optional second pair of block
  coordinates (`[x1 z1 [x2 z2]]`) to cover every chunk in a rectangle at once, up to 16,384 chunks
  per command, regardless of corner order.
- Installing the mod on your client now renders resource zones and uncommitted edit previews as
  world-border-style walls visible across your full render distance, replacing outline particles and
  edit markers. Players without the mod on their client continue to see particles.
- Turning borders on or off is now separate from particle intensity, so hiding borders keeps your
  chosen particle settings.
- Refreshing generated chunks after zone changes now skips reading region file headers for chunks
  that are already known to be generated or loaded.

## 0.3.0

### Upgrading

- Your existing config file keeps working, and gets the new settings' defaults.
- With Scry installed, it needs a version of Scry with a 0.1.x API.

### Changes

- Resource zones are shown on [Scry][scry]'s maps, if it's installed, in a layer of their own.
  Pointing at a zone shows its name and description, which are set in the new `scry` settings.

[scry]: https://github.com/seeruk/scry

## 0.2.0

### Upgrading

- From this version, each of Seer's mods has its own version, and is only released when it
  changes, rather than with every other mod.
- Seer's mods it needs can be any compatible version (e.g. any 0.2.x from 0.2.0), not only the
  same version as this one.

## 0.1.7

### Upgrading

- From this version, the Seer's mods it uses must be the same version as this one, so the game won't
  start with a mix of versions. It also needs at least the Fabric API it's built against (0.169.3
  for this version).

## 0.1.5

### Upgrading

- This version is for Minecraft 26.4. 0.1.4 is the last one for 26.3.

## 0.1.4

### Upgrading

- Your existing config file keeps working, and gets the new settings' defaults.

### Changes

- Only players in Survival count as being in a zone, for zone stats and events. Everyone still
  sees the zone notice.
- Dead players don't gain zone ticks.
- Only chunks that were fully generated count as reset, not the ones around them that the game
  stores part way through generating.
- Region files are read the way the game reads them, including ones cut short, and are found the
  same way whatever the server's locale.
- CSV exports are written in the background, and finished before the server stops.
- Particle command replies are now in config.
