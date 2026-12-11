# Seer's Shulkers

Small, Vanilla-friendly additions to shulkers.

## Features

- **Unpacking**: Craft an empty shulker box, of any colour, back into 2 shulker shells.
- **Safe for Contents**: Boxes with anything in them can't be unpacked, so nothing inside is lost.
- **Dyeing**: Use a dye on a shulker to change its colour, like a sheep.
- **Configurable**: Each addition can be turned off.

## Usage

This mod is server-side only.

### Config

Settings live in `config/seers-shulkers/config.yml` (see `config.dist.yml` next to it for every
setting, and their defaults). Changes are read when the server starts.

| Setting             | Default | Description                                   |
|---------------------|---------|-----------------------------------------------|
| `unpacking.enabled` | `true`  | Whether shulker boxes can be unpacked at all. |
| `dyeing.enabled`    | `true`  | Whether shulkers can be dyed at all.          |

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

### Dyeing

Using (right-clicking) a shulker while holding a dye changes the shulker's colour, and uses up the
dye, unless the player's in creative mode. A dye of the colour the shulker already is does nothing,
and isn't used up.

Either hand works, but using a dye with the main hand never uses what's in the off hand too, whether
that's another dye, or something else (e.g. an ender pearl). Players might see the off hand's item
being used for a moment, as their game doesn't know that shulkers can be dyed, but it isn't really.

There's no way to undo it, other than dyeing the shulker purple, which is close to an undyed
shulker's colour.
