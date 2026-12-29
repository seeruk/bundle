# Changelog

## 0.2.3

- Added icon metadata to release-meta.json for mods.seeruk.dev.

## 0.2.2

- Added release metadata for mods.seeruk.dev.

## 0.2.1

### Changes

- Clicking the sticking-out arm of a fence, glass pane, bar, or wall now targets that side from any
  face, including its top or bottom. Clicking the center post still targets the clicked face (or
  the side you're facing when clicking the top or bottom of the post), and wall crouch clicks are
  unchanged.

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

- Players can only PropSwap blocks they could break and place, so claims from mods that support
  Patbox's Common Protection API are respected. The API is bundled with PropSwap.
- A locked block replaced by the same kind of block (e.g. with `/setblock`) keeps its lock.
- Player-facing messages are now in config.
