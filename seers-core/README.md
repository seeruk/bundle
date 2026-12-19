# Seer's Core

Shared core library mod for my mods.

## Features

- **Action Bar Messages**: Lets several mods keep messages in players' action bars while they apply
  (e.g. a reminder), taking turns between them, while allowing any other action bar messages to
  interrupt and be displayed as they pop up.
- **Command Registration Helpers**: Provides utilities for registering commands along with a
  namespaced alias, ensuring commands remain accessible even if another mod takes the original name.
- **Player Events**: Events for things Vanilla and Fabric don't have events for: an advancement's
  announcement, and a player's death message, each fired only when the game shows it in chat.
- **Player Client Events**: Events for what players' clients say they've done (a tick ending, a
  slot clicked, or a menu closing), which Vanilla and Fabric don't have events for.
- **Client Corrections**: Puts right what a player's client shows when it's guessed wrong about what
  the server did (e.g. undoing an item use the server refused).
- **Stat Events**: An event for players' stats going down (a Vanilla stat or score set lower, or a
  score removed), with what each was before and after, which Vanilla doesn't say.
- **Work Events**: An event for the work mods do regularly (e.g. a check every second), with how
  long it took, and whether it failed.
- **Custom Actions**: Lets mods handle Vanilla's custom click actions (e.g. a dialog's buttons),
  along with the player who sent them, which Vanilla doesn't provide.
- **Config**: Utilities for loading and parsing config, with opinionated behaviour around filenames,
  and merging defaults with overrides, etc.
- **Scoreboard Stat Helpers**: Utilities for registering and interacting with scoreboard objectives.
  Keeps names consistent, and mod code compact.
- **Storage**: Data saved with each player or the world, and also files written for admins and other
  tools, checked so they can only be saved in the server's folder.
- **Whole World Data Saves**: Every mod's world data, Vanilla's included, and players' stats and
  advancements, are saved whole, so a crash while saving can't leave a file half-written (see
  [below](#saving-world-data)).
- **Tab List Names**: Shared functionality to allow several mods change how players are shown in the
  tab list (e.g. adding a nickname, or an AFK marker), and where they're shown, without overriding
  each other.

This mod must also be installed on servers using any mods depending on it.

## Usage

You'll probably need to dive into the code for this one, or look at my other mods for examples of
how this library is used. Everything in here is used somewhere, and generally just serves the
purpose of making my other mods easier to write and maintain.

There are no promises of backwards compatibility with this library, so if you're using it in your
own mods, you should be aware that it may change and break your code at any time...

## Offline scoreboard stats

Seer's Leaders and Seer's Digest use Vanilla's profile cache to match saved scoreboard scores to
offline players. Vanilla saves up to 1,000 profiles across restarts. If a player's profile is
missing from the cache, their scoreboard totals are omitted until the server learns their username
again. Their scores remain in the scoreboard.

## Saving world data

This changes how Vanilla saves the files in the world's `data` folder, for every mod, not only mine.
These are Vanilla's own (e.g. the scoreboard, maps, `/data` storage, raids, and the world border),
and any mod's that save their data the usual way. It also changes how players' stats and
advancements are saved, in the world's `stats` and `advancements` folders.

Vanilla writes each of these over the old file in place, so a crash while saving can leave a file
that can't be read, which Vanilla then treats as empty, losing everything in it (e.g. every
scoreboard objective, or all of a player's stats). Instead, each file's written beside it first,
then moved into place, as Vanilla already does for `level.dat` and player data.

Nothing else changes: the files are named the same, hold the same data, and are saved at the same
times. A crash while saving can leave a `.tmp` file beside the file being saved, which is safe to
delete. Chunks aren't affected.
