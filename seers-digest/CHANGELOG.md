# Changelog

## 0.2.5

- Added icon metadata to release-meta.json for mods.seeruk.dev.

## 0.2.4

- Updated the mod icon to the `file-big-article` icon.

## 0.2.3

- Added release metadata for mods.seeruk.dev.

## 0.2.2

### Changes

- Spotlight spreads out each player's leads, rather than showing them all in a row: each leader is
  the next led by a different player from the one before, if there is one.

## 0.2.1

### Changes

- Firsts are listed newest first, with challenges before the rest. The other advancements and the
  deaths take turns, so a section that's cut short still shows some of each.
- In the default book, Firsts, Advancements, and Deaths can each take up to 7 pages, rather than 3.
  A `book.yml` with its own `sections` keeps its own `max_pages`.

## 0.2.0

### Upgrading

- From this version, each of Seer's mods has its own version, and is only released when it
  changes, rather than with every other mod.
- Seer's mods it needs can be any compatible version (e.g. any 0.2.x from 0.2.0), not only the
  same version as this one.

## 0.1.7

### Upgrading

- Update Seer's Core too, as this version uses a new part of it.
- From this version, the Seer's mods it uses must be the same version as this one, so the game won't
  start with a mix of versions. It also needs at least the Fabric API it's built against (0.169.3
  for this version).

## 0.1.5

### Upgrading

- This version is for Minecraft 26.4. 0.1.4 is the last one for 26.3.
- Update Seer's Core too, as this version uses a new part of it.

### Changes

- `excluded_players` leaves players out of issues (e.g. an admin's account), by UUID or username.
- The `seers_digest.xp_picked_up` stat counts the experience players pick up in orbs, including
  any that goes into repairing their items (e.g. with Mending).
- The default config and book have an `xp` group, with headlines and a "Most experienced"
  spotlight, and `bottle_o_enchanting` and `level_30` comparisons.

## 0.1.4

### Upgrading

- Update Seer's Core and Text too, as this version uses new parts of them.
- `timezone` now defaults to `UTC`, not the server's time zone. If your server's time zone isn't
  UTC, set `timezone` to keep your schedule as it was, as changing `timezone` starts the current
  issue again from nothing.

### Changes

- Each issue's book is written once, when it's published, so every copy of an issue is the same,
  whenever it's picked up.
- Names in the book show the player's username on hover.
- Issues count stats that go down (e.g. `time_since_death` when a player dies, or a score that's
  reset) like Prometheus counts counters, keeping what they counted before.
- `/digest list` is split into pages of 10, newest first (e.g. `/digest list 2`).
- Shop villagers act like Vanilla's: a name tag with a name names them, a villager spawn egg makes
  a baby villager, and they don't trade while asleep.
- Deaths whose message isn't shown to everyone are left out.
- Sections' `more` entries and titles fit within their `max_pages`.
- A group added since the last issue no longer looks like it went up from nothing.
- The book in a lectern can only be taken with the button, even by modified clients.
- Publishing is sturdier: an issue's only archived once the next has started, and a failing
  once-a-second job can no longer crash the server.
- Each issue is saved in its own file, and books are laid out much faster, so publishing and
  reading issues is quicker.
