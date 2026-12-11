# Seer's Shulkers

Small, Vanilla-friendly additions to shulkers.

## Features

- **Unpacking**: Craft an empty shulker box, of any colour, back into 2 shulker shells.
- **Safe for Contents**: Boxes with anything in them can't be unpacked, so nothing inside is lost.
- **Configurable**: Each addition can be turned off.

## Usage

This mod is server-side only.

### Config

Settings live in `config/seers-shulkers/config.yml` (see `config.dist.yml` next to it for every
setting, and their defaults). Changes are read when the server starts.

| Setting             | Default | Description                                   |
|---------------------|---------|-----------------------------------------------|
| `unpacking.enabled` | `true`  | Whether shulker boxes can be unpacked at all. |

### Unpacking

Putting an empty shulker box in a crafting grid, on its own, makes 2 shulker shells, and the chest
is lost. A box's colour, name, or anything else about it doesn't matter, only that it's empty, so a
box with anything in it shows no result.

The recipe is `seers-shulkers:unpack_shulker_box`. Players are given it in the recipe book when
they first have a shulker box. With unpacking turned off, the recipe isn't loaded at all.

Shells stack to 64, where boxes don't stack, so unpacking spare boxes is a way of storing them more
compactly. They can be crafted back into boxes with a chest, as usual.
