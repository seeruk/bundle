# Seer's Item Text

Adds player utilities for editing item text, including support for formatting markup and tags.

## Features

- **Item Text Commands**: Commands any player can run to edit an item's name and lore.
- **Formatting Support**: Support for formatting markup and tags, including allowing setting colour,
  bold, italic, and more.
- **Configurable Text**: Item Text's messages and lore dialog can be reworded or translated.

## Usage

This mod is server-side.

All the functionality of this mod is driven by commands, listed below. Formatting uses the excellent
[Text Placeholder API][1] by Patbox. You can find more information about available tags and
formatting options in the [Text Placeholder API documentation][2].

### Config

Settings live in `config/seers-item-text/config.yml` (see `config.dist.yml` next to it for every
setting, and their defaults). They're only the text players see, so a server can reword or
translate it.

| Setting                          | Description                                                                         |
|----------------------------------|-------------------------------------------------------------------------------------|
| `messages.spectating`            | Shown when a spectator tries to edit their item.                                    |
| `messages.no_item`               | Shown when a player tries to edit their item with an empty hand.                    |
| `messages.name.updated`          | Shown when an item's name is set or reset, with `${name}`.                          |
| `messages.name.blank`            | Shown when a new name is blank.                                                     |
| `messages.name.too_long`         | Shown when a new name is too long, with `${max_length}` and `${length}`.            |
| `messages.name.too_many_accents` | Shown when a new name has too many accents on one character, with `${max_accents}`. |
| `messages.name.no_custom_name`   | Shown when a name's reset, but the item has no custom name.                         |
| `messages.lore.updated`          | Shown when an item's lore is edited, with `${lore}`.                                |
| `messages.lore.line`             | Each line in `${lore}`, with `${number}` and `${line}`.                             |
| `messages.lore.none`             | Used for `${lore}` when there's no lore left.                                       |
| `messages.lore.too_many_lines`   | Shown when lore has too many lines, with `${max_lines}` and `${lines}`.             |
| `messages.lore.too_many_accents` | Shown when lore has too many accents on one character, with `${max_accents}`.       |
| `messages.lore.too_long`         | Shown when the lore dialog's text is too long, with `${max_length}`.                |
| `lore_dialog.title`              | The lore dialog's title.                                                            |
| `lore_dialog.input`              | The label of the box the lore's written in.                                         |
| `lore_dialog.save`               | The save button's label.                                                            |
| `lore_dialog.hint`               | Tips on writing lore in the box.                                                    |
| `lore_dialog.not_as_written`     | Shown when the item's lore wasn't written with Item Text.                           |

All of these can use any of [Text Placeholder API's formatting][2]. The `${max_*}` placeholders are
the limits (see [Limits](#limits)). `${length}` is how many characters the new name has, and
`${lines}` is how many lines the new lore has, once long lines are wrapped.

### Commands

| Command                | Description                                       |
|------------------------|---------------------------------------------------|
| `/itemname set <name>` | Sets the name of an item                          |
| `/itemname reset`      | Resets the name of an item to its default         |
| `/itemlore`            | Opens an editor dialog for very easy lore editing |
| `/itemlore edit`       | Also opens the lore editor dialog                 |
| `/itemlore remove`     | Removes all of an item's lore                     |

### Lore Editor

`/itemlore` (or `/itemlore edit`) opens a Vanilla dialog with a form that allows players to easily
edit an item's lore. No client mod is needed for this. Items remember the raw input used to set
their lore, so a player can pick up where they left off without having to retype everything. This
editor has support for formatting tags just like `/itemname` does, but will also automatically wrap
long lines and words, and supports editing multiple lines at once. It even supports formatting tags
spanning multiple lines!

### Limits

Limits are based on plain text, so formatting tags don't count towards them (e.g. `<red>Sword</red>`
counts as 5 characters).

| Limit                            | Value |
|----------------------------------|-------|
| Maximum item name length         | 50    |
| Maximum number of lore lines     | 10    |
| Maximum lore line length         | 60    |
| Maximum accents on one character | 3     |

Accents (and other marks) stacked on one character are limited so they can't spill over the lines
around them (i.e. "zalgo" text). Three is enough for languages that stack them, like Thai or Hebrew.

The lore dialog can also only save 2048 characters at once, which does include formatting tags.

### Events

#### ItemNameEvents.CHANGED

Fired when an item's name is set or reset, providing both the old and new name. Only fired when the
name has actually changed.

```
dev.seeruk.bundle.itemtext.api.ItemNameEvents.CHANGED
```

**Callback signature:**

```java
void onNameChanged(Player player, ItemStack item, Optional<Component> original, Optional<Component> edited);
```

| Parameter  | Description                                      |
|------------|--------------------------------------------------|
| `player`   | The player that modified the name                |
| `item`     | The item that had its name modified              |
| `original` | The original custom name of the item, if present |
| `edited`   | The new custom name of the item, if present      |

#### ItemLoreEvents.CHANGED

Fired when an item's lore is modified in any way, providing both the old and new lore. Only fired
when the lore has actually changed.

```
dev.seeruk.bundle.itemtext.api.ItemLoreEvents.CHANGED
```

**Callback signature:**

```java
void onLoreChanged(Player player, ItemStack item, List<Component> original, List<Component> edited);
```

| Parameter  | Description                                   |
|------------|-----------------------------------------------|
| `player`   | The player that modified the lore             |
| `item`     | The item that had its lore modified           |
| `original` | The original lore of the item, before editing |
| `edited`   | The new lore of the item, after editing       |

### Statistics

Statistics only count new text written by players, i.e. the plain text of a new name, or new words
of lore. Words that only move (e.g. to another line, as lore wraps differently) aren't new, and
spaces between words aren't counted. Removing names or lore doesn't affect them, and nor does
restyling them. A line of lore counts as written if it has any new words in it.

| Scoreboard Objective                 | Description                                                       |
|--------------------------------------|-------------------------------------------------------------------|
| `seers_item_text.name_characters`    | The total number of characters a player has written in item names |
| `seers_item_text.lore_characters`    | The total number of characters a player has written in item lore  |
| `seers_item_text.items_renamed`      | The number of times a player has renamed an item                  |
| `seers_item_text.lore_lines_written` | The number of lines of lore with new words a player has written   |

Objectives can be removed while the server is running, but will be recreated on server restart.
Removing an objective will reset it for all players.

[1]: https://placeholders.pb4.eu/
[2]: https://placeholders.pb4.eu/user/text-format/
