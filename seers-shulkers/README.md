# Seer's Shulkers

Small, Vanilla-friendly additions to shulkers.

## Features

- **Unpacking**: Craft an empty shulker box, of any colour, back into 2 shulker shells.
- **Safe for Contents**: Boxes with anything in them can't be unpacked, so nothing inside is lost.
- **Opening**: Right-click a shulker box in your inventory or ender chest to open it, without
  placing it.
- **Dyeing**: Use a dye on a shulker to change its colour, like a sheep.
- **Configurable**: Each addition can be turned off.
- **Optional Client Mod**: Lets you go back from a box to your inventory or ender chest, and stops
  your client briefly showing what Vanilla would do instead.

## Usage

This mod is server-side, and optionally client-side.

The optional client-side mod keeps the behaviour of opening boxes and dyeing shulkers in-sync with 
the server, and enables some additional quality of life benefits:

- Pressing Escape in a box goes back to the inventory or ender chest that you opened it from,
  without resetting your cursor position. Your inventory key closes everything.
- You can open boxes in the creative mode inventory too.
- Boxes don't show on your cursor before they open, and the open box doesn't look like it's moved if
  you click it.
- Using a dye on a shulker never looks like it uses what's in your off-hand too.

It only does anything on servers that have this mod, for the features that the server has turned on.

**Note:** Vanilla clients can still connect, open boxes, and dye shulkers, without the client-side
mod. There are only a few limits, listed below.

### Config

Settings live in `config/seers-shulkers/config.yml` (see `config.dist.yml` next to it for every
setting, and their defaults). Changes are read when the server starts.

| Setting             | Default | Description                                               |
|---------------------|---------|-----------------------------------------------------------|
| `unpacking.enabled` | `true`  | Whether shulker boxes can be unpacked at all.             |
| `opening.enabled`   | `true`  | Whether shulker boxes can be opened without placing them. |
| `dyeing.enabled`    | `true`  | Whether shulkers can be dyed at all.                      |

### Unpacking

Putting an empty shulker box in a crafting grid, on its own, makes 2 shulker shells, and the chest
is lost. A box's colour, name, or anything else about it doesn't matter, only that it's empty, so a
box with anything in it shows no result.

The recipe is `seers-shulkers:unpack_shulker_box`. Players are given it in the recipe book when
they first have a shulker box. With unpacking turned off, the recipe isn't loaded at all.

The recipe book can't tell empty boxes from full ones, so clicking the recipe might put a full one
in the grid, which shows no result. It also leaves out boxes that have been named. Putting an empty
box in by hand always works.

Shells stack to 64, where boxes don't stack, so unpacking spare boxes is a way of storing them more
compactly. They can be crafted back into boxes with a chest, as usual.

### Opening

Right-clicking a shulker box in your inventory or ender chest, with nothing on the cursor, opens it.
Left-clicking still picks it up. While a box is open, right-clicking another one in your inventory
switches to it. Unlike opening a placed box, it doesn't anger piglins.

The open box can't be moved until it's closed, and boxes can't go inside other boxes, as usual.
Anything you put in or take out is saved to the box straight away, so nothing's lost or duplicated
if you die or disconnect.

It only works in the inventory screen, your ender chest's screen, or while another box is open this
way. In a normal chest or any other screen, right-clicking works as usual. A box in your ender chest
closes if you move too far from the ender chest, or if the ender chest is broken.

These boxes can't be opened this way at all:

- Locked boxes.
- Boxes with loot that hasn't been generated yet (e.g. from a datapack).
- Stacked boxes, if another mod or a datapack lets them stack.

With the client-side mod, pressing Escape goes back to the inventory or ender chest you started
from, even if you've switched boxes since. If the ender chest has been broken or is too far away, it
goes back to the game.

Without the client-side mod, there are some limits:

- Closing a box always goes back to the game, not the inventory or ender chest.
- It doesn't work in the creative mode inventory, which doesn't tell the server about clicks.
- The box might show on the cursor for a moment before it opens.
- The open box might look like it's moved for a moment if you click it.

### Dyeing

Using (right-clicking) a shulker while holding a dye changes the shulker's colour, and uses up the
dye, unless the player's in creative mode. A dye of the colour the shulker already is does nothing,
and isn't used up.

Either hand works, but using a dye with the main hand never uses what's in the off hand too, whether
that's another dye, or something else (e.g. an ender pearl). Without the client-side mod, players
might see the off hand's item being used for a moment, as their game doesn't know that shulkers can
be dyed, but it isn't really being used.

There's no way to undo it, other than dyeing the shulker purple, which is close to an undyed
shulker's colour.
