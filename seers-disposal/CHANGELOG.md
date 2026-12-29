# Changelog

## 0.2.2

- Added icon metadata to release-meta.json for mods.seeruk.dev.

## 0.2.1

- Added release metadata for mods.seeruk.dev.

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

- Items inside disposed items (e.g. in a shulker box or a bundle) count towards the message and
  the `seers_disposal.items_disposed` stat.
- Player-facing messages are now in config.
