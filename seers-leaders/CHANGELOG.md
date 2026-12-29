# Changelog

## 0.3.3

- Added icon metadata to release-meta.json for mods.seeruk.dev.

## 0.3.2

- Added release metadata for mods.seeruk.dev.

## 0.3.1

### Upgrading

- It needs at least Seer's Core 0.2.1.

### Changes

- Right-clicking a leader mannequin no longer uses the item in your hand too (e.g. throwing an ender
  pearl, or eating). Players might see it used for a moment, but it isn't really.

## 0.3.0

### Changes

- `/leaders set <category> [rank]` changes what the leader mannequin you're looking at shows,
  keeping it where it is, facing the same way.
- `/leaders face` turns the leader mannequin you're looking at to face you.
- Players can right-click a leader mannequin to see its category's top players in chat, and their
  own rank if they're ranked lower. Anyone can also run `/leaders top <category>` to see the same.
  Each line uses the category's `description`, or its new `board_description` if it has one, and
  the rest of the board's wording is set in the config's new `board` section.

## 0.2.1

### Changes

- The default config has a monthly version of every category, not only Miner, Explorer, and Slayer.

## 0.2.0

### Upgrading

- From this version, each of Seer's mods has its own version, and is only released when it
  changes, rather than with every other mod.
- Seer's mods it needs can be any compatible version (e.g. any 0.2.x from 0.2.0), not only the
  same version as this one. That's true of the ones it works with but doesn't need, too.

## 0.1.7

### Upgrading

- From this version, the Seer's mods it uses must be the same version as this one, so the game won't
  start with a mix of versions. It also needs at least the Fabric API it's built against (0.169.3
  for this version).

## 0.1.5

### Upgrading

- This version is for Minecraft 26.4. 0.1.4 is the last one for 26.3.
- Update Seer's Core too, as this version uses a new part of it.

### Changes

- `excluded_players` stops players being ranked (e.g. an admin's account), by UUID or username.
- The default config has an "XP Collector" category, which needs Seer's Digest.
- Mannequins' text is easier to read with the default config, which colours it yellow and white
  instead of grey.

## 0.1.4

### Upgrading

- Update Seer's Core and Text too, as this version uses new parts of them.
- `timezone` now defaults to `UTC`, not the server's time zone. If your server's time zone isn't
  UTC, set `timezone` to keep your periods as they were, as changing it starts every period again
  from nothing.

### Changes

- Periods count stats that go down (e.g. `time_since_death` when a player dies, or a score that's
  reset) like Prometheus counts counters, keeping what they counted before.
- Mannequins showing last period's leader wear their skin, as well as naming them.
- Ties are always broken the same way.
- Leaders refresh halfway between autosaves, and do much less work when a period ends.
- A period's results are announced once every period has started again, and a failing listener or
  once-a-second job no longer stops the others, or crashes the server.
