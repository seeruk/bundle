# Changelog

## Unreleased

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
