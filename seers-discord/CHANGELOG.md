# Changelog

## 0.2.4

- Added icon metadata to release-meta.json for mods.seeruk.dev.

## 0.2.3

- Added release metadata for mods.seeruk.dev.

## 0.2.2

### Changes

- Works with Seer's Resource Zones 0.4. With 0.2.1, the game won't start alongside it.

## 0.2.1

### Changes

- Works with Seer's Leaders 0.3 and Seer's Resource Zones 0.3. With 0.2.0, the game won't start
  alongside them.

## 0.2.0

### Upgrading

- From this version, each of Seer's mods has its own version, and is only released when it
  changes, rather than with every other mod.
- Seer's mods it needs can be any compatible version (e.g. any 0.2.x from 0.2.0), not only the
  same version as this one. That's true of the ones it works with but doesn't need, too.

## 0.1.7

### Upgrading

- Update Seer's Core too, as this version uses a new part of it.
- From this version, the Seer's mods it uses must be the same version as this one, so the game won't
  start with a mix of versions. It also needs at least the Fabric API it's built against (0.169.3
  for this version).

### Changes

- `/players` (and `/playerlist`) shows more: each player's name is in bold, followed by their
  username if they're shown by another name (e.g. a nickname), and how long they've been online.
- If Discord closes the bot's connection for good (e.g. because its token was reset), sending a
  message can't crash the server any more.
- For mod developers: `DiscordStatus`, for checking whether the bot's connected.

## 0.1.5

### Upgrading

- This version is for Minecraft 26.4. 0.1.4 is the last one for 26.3.

## 0.1.4

### Upgrading

- Your existing config file keeps working, and gets the new settings' defaults.

### Changes

- Logging in to Discord is retried, with a growing wait, while Discord can't be reached.
- Creating the webhook is retried too.
- Item names are escaped, so they can't use Discord's formatting.
- Mentions with IDs too big to be real ones no longer cause an error.
- Messages cut short at the line limit leave room for the cut-off marker.
- In-game labels are now in config.
- It only runs on dedicated servers. In singleplayer (or a LAN world), it stays disabled, and
  logs why.
