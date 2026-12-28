# Seer's Resource Zones

Allows admins to mark groups of chunks as resource zones, signalling to players that they'll be
reset, and making it easy for admins to reset them.

But why? In the past I made a "Resource Worlds" mod. That mod added separate copies of each Vanilla
dimension that players could teleport into, and destroy for resources as they saw fit. There's
another nice benefit they gave, which is that they also gave access to new blocks and biomes without
needing to reset anything in the regular dimensions.

The problem is, they depend heavily on having teleport / home / back mods or functionality. Without
that they don't really work. It's difficult for players to get around in these worlds, but because
players know these worlds are temporary they aren't willing to build efficient transport routes
between locations in them. I also had to disable portals because they wouldn't link up in an
expected way.

Resource _zones_ alleviate these issues. They're areas in the regular Vanilla dimensions. They're
easy to reset, but they're static. Players can, and may _want to_ build transport links to them
because while the zone contents are ephemeral, the location will remain static.

This mod aims to make regular areas in the Vanilla dimensions easy to mark and reset for admins, and
easy for players to identify. They'll be static once defined (by admins), and therefore players can
build worthwhile transport links to them (e.g. nether tunnels, so on).

## Features

- **Marked Zones**: Players are told when they're in one by a notice in their action bar, and can
  turn on particles (or install the mod on the client for rendered world-border-style walls) to see
  where zones' edges are.
- **Fly-through Editing**: Admins can add or remove lots of chunks at once by flying over them, and
  look over their changes before committing them.
- **MCA Selector CSV Export**: Resource zones are automatically written to CSV files on the server
  whenever they change, ready to be used with MCA Selector.
- **Reset Detection**: Resets are noticed when the server starts, and players who logged out in a
  reset chunk are moved to their respawn point (or spawn) when they next join.
- **Web Maps**: With [Scry][2] installed, zones are shown on its live web maps, where pointing at
  one shows its name and description.

### Usage

#### For Players

While you're in a resource zone, a notice is kept in your action bar, so you know that anything you
build there will be reset eventually. Resource zones are otherwise normal areas, so you can still
build, use items, and set your respawn point in them.

To see where zones are, turn on borders with `/resourcezones borders on` (and hide them with
`/resourcezones borders off`). Borders are off until you turn them on, and your choice is
remembered.

If you don't have this mod installed on your client, zone edges near you are outlined with
particles — tune them with `/resourcezones borders particles <low|medium|high>` and
`/resourcezones borders particles style <band|wall>` (a short band at your height, or a taller
wall). If you also install this mod on your client, it replaces the outline particles and edit
markers with cached, world-border-style translucent walls (using the server's configured colours)
that can be seen across your full render distance without hitting the client particle cap.

#### For Admins

Stage adding or removing chunks with `/resourcezones add` and `/resourcezones remove`:

- With no coordinates, acts on the chunk you're in.
- With one block `x z`, acts on the chunk containing that block.
- With two block `x1 z1 x2 z2` corners, acts on every chunk covered by the rectangle between them
  (up to 16,384 chunks per command, regardless of corner order).
- With `biome <biome> [radius] [x z]`, flood-fills connected `2×2` chunk tiles matching that biome
  (default radius 32 chunks, up to 128 chunks, floored to `2×2` tile steps so e.g. `1` acts like
  `0`; capped at 16,384 added or removed chunks and 16,384 visited tiles per command). `radius` must
  be given when passing `x z` (including from the console). Sampling uses the world's biome
  generator across the build height on a `2×2` horizontal grid every 16 blocks vertically, without
  loading chunks — so very thin or narrow biome pockets can be missed. Pending staged edits are
  factored in alongside saved zones: when adding, already zoned or staged matching tiles are walked
  through without counting toward the chunk limit so you can expand a large biome from another spot;
  when removing, only zoned (or staged-add) chunks are checked and removed.
- With `remove zone [x z]`, stages removing the entire resource zone connected along chunk sides to
  your chunk or the chunk containing `x z` (factoring in pending staged edits).

You can also refine zones by flying over chunks. Start with `/resourcezones edit add` (or
`remove`), and every chunk you fly over is marked to be added (or removed). Flying back over a
chunk in the other mode undoes it, and `/resourcezones edit pause` stops marking chunks while
keeping your changes.

If you aren't already editing when you run `add` or `remove`, your edit starts paused so you can
look over the staged chunks without marking extra ones as you fly around. While you have staged
changes, the middle of each chunk near you that's in a zone, or being added or removed, is marked
with particles (each kind with its own colour and shape), and your action bar shows how many chunks
you've changed. Run `/resourcezones commit` to save all your staged changes at once, or
`/resourcezones discard` to throw them away. Changes aren't saved until they're committed, and are
thrown away if you leave the server. Editing doesn't count towards your zone statistics or events.

Whenever zones change (and when the server starts), each dimension's zone chunks are written to a
file as an MCA Selector selection, e.g. `resource-zones/minecraft/overworld.csv`. The mod never
resets anything itself. To reset the zones, stop the server, delete the selected chunks in each
dimension with [MCA Selector][1], then start the server again. With MCA Selector's command line
mode, that's:

```
java -jar mcaselector.jar --mode delete --world <world>/dimensions/minecraft/overworld --selection resource-zones/minecraft/overworld.csv
```

Next time a player visits, the chunks will regenerate fresh.

When the server starts, it notices which zone chunks were deleted while it was stopped, and treats
them as reset. Anyone who logged out inside a reset chunk is moved to their respawn point (e.g.
their bed) when they next join, or to spawn if they don't have one, and told why.

### Config

Settings live in `config/seers-resource-zones/config.yml` (see `config.dist.yml` next to it for
every setting, and their defaults).

| Setting                            | Default               | Description                                                                   |
|------------------------------------|-----------------------|-------------------------------------------------------------------------------|
| `notice`                           | See `config.dist.yml` | Kept in the action bar while a player is in a resource zone.                  |
| `borders.colour`                           | `gold`                | The colour for rendered walls and fallback particles (e.g. `gold`), or hex.   |
| `borders.particles.radius_blocks`          | `16`                  | How many blocks around each player (horizontally) particles outline zones.    |
| `messages.borders.status`                  | See `config.dist.yml` | Shown when a player asks for their border settings.                           |
| `messages.borders.turned_on`               | See `config.dist.yml` | Shown when a player turns borders on.                                         |
| `messages.borders.turned_off`              | See `config.dist.yml` | Shown when a player turns borders off.                                        |
| `messages.borders.particles.settings`      | See `config.dist.yml` | Shown when a player asks for their fallback particle settings.                |
| `messages.borders.particles.intensity_set` | See `config.dist.yml` | Shown when a player sets their fallback particles' intensity.                 |
| `messages.borders.particles.style_set`     | See `config.dist.yml` | Shown when a player sets their fallback particles' style.                     |
| `edit.status`                      | See `config.dist.yml` | Kept in the action bar while editing zones.                                   |
| `edit.markers.radius_chunks`       | `8`                   | How many chunks around an editing admin are marked.                           |
| `edit.markers.colours.zone`        | `blue`                | The colour of markers on chunks in a zone that aren't changing.               |
| `edit.markers.colours.added`       | `green`               | The colour of markers on chunks being added.                                  |
| `edit.markers.colours.removed`     | `red`                 | The colour of markers on chunks being removed.                                |
| `reset.moved_to_respawn_point`     | See `config.dist.yml` | Sent to a player moved to their respawn point, because their chunk was reset. |
| `reset.moved_to_spawn`             | See `config.dist.yml` | Sent instead when they're moved to spawn, because they have no respawn point. |
| `export.folder`                    | `resource-zones`      | The folder zones are exported to, inside the server's folder.                 |
| `scry.layer`                       | `Resource zones`      | The name of the layer that zones are in on Scry's maps.                       |
| `scry.colour`                      | `gold`                | The zones' colour on Scry's maps, as a colour name (e.g. `gold`), or hex.     |
| `scry.name`                        | `Resource zone`       | Each zone's name on Scry's maps.                                              |
| `scry.description`                 | See `config.dist.yml` | Each zone's description on Scry's maps, or blank for none.                    |

Going too much higher than 16 blocks around a player to show particles can result in hitting the
client particle cap when using wall + high particles, and they'll stop showing correctly in weird
ways.

In `messages.borders`, `${state}` is `on` or `off`, `${intensity}` is `low`, `medium`, or `high`,
and `${style}` is `band` or `wall`, as they're written in the command.

On Scry's maps, each group of zone chunks that touch along their sides is a zone of its own. Its
`scry.description` can use `${chunks}`, how many chunks it covers. Names and descriptions are plain
text, and Scry allows names up to 50 characters, and descriptions up to 200.

### Commands

| Command                                             | Description                                                       |
|-----------------------------------------------------|-------------------------------------------------------------------|
| **Players**                                               |                                                                             |
| `/resourcezones borders`                                  | Shows whether borders are on, and your particle settings.                   |
| `/resourcezones borders <on\|off>`                        | Turns zone borders on or off (walls with client mod, particles otherwise).  |
| `/resourcezones borders particles`                        | Shows your fallback particle settings.                                      |
| `/resourcezones borders particles <low\|medium\|high>`    | Sets how many particles outline zones when using particles.                 |
| `/resourcezones borders particles style <band\|wall>`     | Sets whether particles are a short band, or a taller wall.                  |
| **Admins**                                          |                                                                             |
| `/resourcezones add [x1 z1 [x2 z2]]`                | Stages adding your chunk, the chunk at `x1 z1`, or the rectangle to `x2 z2`.|
| `/resourcezones add biome <biome> [radius] [x z]`  | Stages flood-filling connected `2×2` tiles matching `<biome>`.              |
| `/resourcezones remove [x1 z1 [x2 z2]]`             | Stages removing your chunk, the chunk at `x1 z1`, or the rectangle to `x2 z2`.|
| `/resourcezones remove biome <biome> [radius] [x z]`| Stages removing connected `2×2` tiles in zones matching `<biome>`.          |
| `/resourcezones remove zone [x z]`                  | Stages removing the entire resource zone connected to your chunk or `x z`.  |
| `/resourcezones commit`                             | Saves your staged changes, and stops editing.                               |
| `/resourcezones discard`                            | Throws away your staged changes, and stops editing.                         |
| `/resourcezones edit`                               | Shows what you're editing.                                                  |
| `/resourcezones edit <add\|remove>`                 | Starts adding or removing the chunks you fly over.                          |
| `/resourcezones edit pause`                         | Stops marking chunks, keeping your changes.                                 |

Rectangle commands include every chunk touched by the two block corners (up to 16,384 chunks per
command). From the console, at least `x1 z1` must be given, changes apply immediately without
staging, and chunks are in the overworld unless the command is run with
`/execute in <dimension> run ...`.

### Events

#### ResourceZoneEvents.CHANGED

Fired when chunks are added to or removed from a dimension's resource zones. It's only fired when
they've actually changed.

```
dev.seeruk.bundle.resourcezones.api.ResourceZoneEvents.CHANGED
```

**Callback signature:**

```java
void onChanged(MinecraftServer server, ResourceKey<Level> dimension);
```

#### ResourceZoneEvents.RESET

Fired when the server starts, if any resource zone chunks were reset while it was stopped (i.e.
chunks that had been generated were deleted, e.g. by MCA Selector). It's fired at most once each
time the server starts, with every reset chunk. Only chunks that were fully generated count, not
the ones around them that the game stores part way through generating, which nobody's seen.

```
dev.seeruk.bundle.resourcezones.api.ResourceZoneEvents.RESET
```

**Callback signature:**

```java
void onReset(MinecraftServer server, Map<ResourceKey<Level>, Set<ChunkPos>> chunks);
```

#### ResourceZoneEvents.PLAYER_ENTERED and PLAYER_LEFT

Fired when a player goes into a resource zone from outside one, or out of one, however they got
there (e.g. walking, teleporting, or respawning). Moving between zone chunks isn't entering, and
neither joining nor leaving the server while in a zone counts as entering or leaving it. Zones being
added or removed around a player doesn't count either (e.g. an admin adding the chunk they're in).
Only players in Survival are counted, as resource zones are for survival play, so players in
Creative, Adventure, or Spectator, and players editing zones, are left out entirely. Switching to
or from Survival while in a zone isn't entering or leaving it.

```
dev.seeruk.bundle.resourcezones.api.ResourceZoneEvents.PLAYER_ENTERED
dev.seeruk.bundle.resourcezones.api.ResourceZoneEvents.PLAYER_LEFT
```

**Callback signature:**

```java
void onPlayerMoved(ServerPlayer player);
```

### Statistics

| Scoreboard Objective                | Description                                                       |
|-------------------------------------|-------------------------------------------------------------------|
| `seers_resource_zones.zone_ticks`   | The total number of ticks a player has spent in resource zones.   |
| `seers_resource_zones.zone_entries` | The total number of times a player has entered a resource zone.   |
| `seers_resource_zones.blocks_mined` | The total number of blocks a player has broken in resource zones. |

Only players in Survival count towards these, and players editing zones don't count towards zone
ticks or entries. Zone ticks don't count while a player's dead.

Objectives can be removed while the server is running, but will be recreated on server restart.
Removing an objective will reset it for all players.

## TODO

* Warnings for players doing risky things in zones; bringing pets in, setting respawn location, etc.

[1]: https://github.com/Querz/mcaselector
[2]: https://github.com/seeruk/scry
