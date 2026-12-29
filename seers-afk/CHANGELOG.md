# Changelog

## 0.2.3

- Added icon metadata to release-meta.json for mods.seeruk.dev.

## 0.2.2

- Updated the mod icon to the `sleep` icon.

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

- Moving only counts as doing something while a movement key is held, so players being carried
  (e.g. by water or a minecart) still go AFK.
- Players riding something who'd turned all the way round counted as looking around every tick,
  so they never went AFK. They do now.
- `timeout_seconds` is capped, so a very long timeout can't overflow.
- The README notes how Vanilla's `player-idle-timeout` kick fits with the AFK timeout. If you use
  it, set it higher than `timeout_seconds`.
