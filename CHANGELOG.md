# Changelog

## Unreleased

No changes yet.

## 0.1.7

### Upgrading

- Update every mod together, as Metrics uses new parts of Core and Discord, and Digest and Discord
  use a new part of Core.
- From this version, Seer's mods need each other to be the same version, so the game won't start
  with a mix of versions. They also need at least the Fabric API they're built against (0.169.3
  for this version), and Text needs at least Placeholder API 3.3.0.

### Seer's Core

- For mod developers: `WorkEvents.RAN`, fired each time a mod's regular work is done, or fails.
- For mod developers: `PlayerNames.usernameIfRenamed`, for showing a player's username alongside
  another name they're shown by (e.g. a nickname).
- For mod developers: `RetriedWork` adds "The" to the start of the work's name itself, so names
  should leave it out (e.g. "issue check"). Its logger must be the mod's own, named by the mod's ID.

### Seer's Discord

- `/players` (and `/playerlist`) shows more: each player's name is in bold, followed by their
  username if they're shown by another name (e.g. a nickname), and how long they've been online.
- If Discord closes the bot's connection for good (e.g. because its token was reset), sending a
  message can't crash the server any more.
- For mod developers: `DiscordStatus`, for checking whether the bot's connected.

### Seer's Leashables

- A new mod, for putting more mobs on leads. For now, that's villagers. It's server-side. See its
  README for more.

### Seer's Metrics

- A new mod, for keeping an eye on the server's health. It serves metrics about ticks, players, the
  world, Java, and Seer's mods, for Prometheus or VictoriaMetrics, and comes with Grafana dashboards
  to show them. See its README for more.

### Seer's Metronome

- A new mod, for servers on macOS. It starts ticks on time, where macOS would delay them by up to
  75ms to save power. See its README for more.

## 0.1.5

### Upgrading

- This version is for Minecraft 26.4. 0.1.4 is the last one for 26.3.
- Update Core along with Digest and Leaders, as they use a new part of it.

### Seer's Core

- For mod developers: `PlayerSelection`, a set of players chosen by UUID or username, for configs.

### Seer's Digest

- `excluded_players` leaves players out of issues (e.g. an admin's account), by UUID or username.
- The `seers_digest.xp_picked_up` stat counts the experience players pick up in orbs, including
  any that goes into repairing their items (e.g. with Mending).
- The default config and book have an `xp` group, with headlines and a "Most experienced"
  spotlight, and `bottle_o_enchanting` and `level_30` comparisons.

### Seer's Leaders

- `excluded_players` stops players being ranked (e.g. an admin's account), by UUID or username.
- The default config has an "XP Collector" category, which needs Seer's Digest.
- Mannequins' text is easier to read with the default config, using yellow and white instead of
  grey.

### Seer's Shulkers

- A new mod, for unpacking shulker boxes, opening them without placing them, and dyeing shulkers.
  It's server-side, and optionally client-side. See its README for more.

## 0.1.4

### Upgrading

- Update every mod together, as Digest and Leaders use new parts of Core and Text.
- Digest's and Leaders' `timezone` now defaults to `UTC`, not the server's time zone. If your
  server's time zone isn't UTC, set `timezone` to keep your schedules as they were, as changing it
  starts the current issue and every period again from nothing.
- Player-facing messages in most mods are now in config. Your existing config files keep working,
  and get the new settings' defaults.

### Seer's AFK

- Moving only counts as doing something while a movement key is held, so players being carried
  (e.g. by water or a minecart) still go AFK.
- Players riding something who'd turned all the way round counted as looking around every tick,
  so they never went AFK. They do now.
- `timeout_seconds` is capped, so a very long timeout can't overflow.
- The README notes how Vanilla's `player-idle-timeout` kick fits with the AFK timeout. If you use
  it, set it higher than `timeout_seconds`.

### Seer's Chat

- Tag wording is now in config.

### Seer's Core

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

### Seer's Digest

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

### Seer's Discord

- Logging in to Discord is retried, with a growing wait, while Discord can't be reached.
- Creating the webhook is retried too.
- Item names are escaped, so they can't use Discord's formatting.
- Mentions with IDs too big to be real ones no longer cause an error.
- Messages cut short at the line limit leave room for the cut-off marker.
- In-game labels are now in config.
- It only runs on dedicated servers. In singleplayer (or a LAN world), it stays disabled, and
  logs why.

### Seer's Disposal

- Items inside disposed items (e.g. in a shulker box or a bundle) count towards the message and
  the `seers_disposal.items_disposed` stat.
- Player-facing messages are now in config.

### Seer's Item Text

- Names and lore can't have more than 3 accents (or other marks) stacked on one character, so
  "zalgo" text can't spill over the lines around it. Thai, Hebrew, and the like still fit.
- Player-facing messages and the lore dialog's text are now in config, including the new
  `too_many_accents` messages.
- Saving the lore dialog without any lore (which only a modified client can send) does nothing.

### Seer's Leaders

- Periods count stats that go down (e.g. `time_since_death` when a player dies, or a score that's
  reset) like Prometheus counts counters, keeping what they counted before.
- Mannequins showing last period's leader wear their skin, as well as naming them.
- Ties are always broken the same way.
- Leaders refresh halfway between autosaves, and do much less work when a period ends.
- A period's results are announced once every period has started again, and a failing listener or
  once-a-second job no longer stops the others, or crashes the server.

### Seer's Nicks

- Nicknames can't look like another player's username or nickname. Case, formatting, accents, and
  invisible characters are ignored, and Cyrillic and Greek letters that look like Latin ones count
  as the Latin letter (e.g. Cyrillic "а").
- A player joining with a username that someone's nickname looks like releases that nickname.
- Nicknames can't have invisible characters (e.g. zero-width spaces, or Hangul fillers), or more
  than 3 accents stacked on one character.
- An admin setting a player's nickname to the one they already have makes it admin-set.
- Player-facing messages and the tab list name are now in config, including the new
  `too_many_accents` message.

### Seer's PropSwap

- Players can only PropSwap blocks they could break and place, so claims from mods that support
  Patbox's Common Protection API are respected. The API is bundled with PropSwap.
- A locked block replaced by the same kind of block (e.g. with `/setblock`) keeps its lock.
- Player-facing messages are now in config.

### Seer's Resource Zones

- Only players in Survival count as being in a zone, for zone stats and events. Everyone still
  sees the zone notice.
- Dead players don't gain zone ticks.
- Only chunks that were fully generated count as reset, not the ones around them that the game
  stores part way through generating.
- Region files are read the way the game reads them, including ones cut short, and are found the
  same way whatever the server's locale.
- CSV exports are written in the background, and finished before the server stops.
- Particle command replies are now in config.

### Seer's Text

- Readable colours and wrapping are faster, so books and messages are laid out quicker.
- For mod developers: `TextComponents.hasTooManyMarks`, for limiting the accents stacked on
  one character.
