# Changelog

## 0.2.3

- Added icon metadata to release-meta.json for mods.seeruk.dev.

## 0.2.2

- Added release metadata for mods.seeruk.dev.

## 0.2.1

### Changes

- For mod developers: `PlayerClientEvents`, for when a player's client says one of its ticks has
  ended, that it's clicked a slot, or that it's closed a menu, moved here from Seer's Shulkers.
- For mod developers: `ClientCorrections`, for putting right what a player's client shows when it's
  guessed wrong (e.g. undoing an item use the server refused), also moved from Seer's Shulkers.
  Undoing an item use now also ends a cooldown the client shows for an item in either hand, unless
  the server has one for it too.

## 0.2.0

### Upgrading

- From this version, each of Seer's mods has its own version, and is only released when it
  changes, rather than with every other mod.

## 0.1.7

### Upgrading

- From this version, it needs at least the Fabric API it's built against (0.169.3 for this version).

### Changes

- For mod developers: `WorkEvents.RAN`, fired each time a mod's regular work is done, or fails.
- For mod developers: `PlayerNames.usernameIfRenamed`, for showing a player's username alongside
  another name they're shown by (e.g. a nickname).
- For mod developers: `RetriedWork` adds "The" to the start of the work's name itself, so names
  should leave it out (e.g. "issue check"). Its logger must be the mod's own, named by the mod's ID.

## 0.1.5

### Upgrading

- This version is for Minecraft 26.4. 0.1.4 is the last one for 26.3.

### Changes

- For mod developers: `PlayerSelection`, a set of players chosen by UUID or username, for configs.

## 0.1.4

- Every saved data file is saved atomically, Vanilla's included (and player files like stats), so
  a crash part way through saving can't leave a file cut short.
- The server's tick time (TPS and MSPT) now includes the time other mods spend on each tick.
- Reading every player's stats is much faster, especially with lots of players.
- Loading saved data from more than one dimension at once can no longer corrupt it.
- For mod developers:
  - `StatEvents.STATS_RESETTING`, fired when players' stats or scores go down, or are removed.
  - Stat periods keep what a stat counted before it was reset.
  - `KeyedWorldStorage`, for saving a value per key in its own file.
  - `PlayerNames.id`, for finding a player's UUID by username without asking Mojang.
  - `RetriedWork`, for regular jobs that log a failure once, rather than every time.
