# Seer's Disposal

Provides a disposal inventory for quick and easy item destruction, without littering...

## Features

- **Disposal Inventory**: A double-chest sized inventory, openable on command.
- **Optional Client Mod**: Adds a quick-access key binding for opening the disposal inventory.
- **Event Hooks**: Fires an event when items are disposed, allowing other mods to react.
- **Configurable Text**: Disposal's messages and title can be reworded or translated.

## Usage

This mod is server-side, and optionally client-side.

You can always open the disposal inventory by running the `/disposal` command, this only requires
the mod server-side. If you also have the client-side mod installed, you can set a key binding to
open the disposal inventory without needing to type the command (it just sends the command for you).

**Note:** Vanilla clients can still connect without the client-side mod.

**Warning:** Items are genuinely permanently destroyed when the inventory is closed. This includes
things like putting items in and then logging out, being disconnected, dying, or the server
crashing. Basically, do not put anything in it that you might want to keep.

### Config

Settings live in `config/seers-disposal/config.yml` (see `config.dist.yml` next to it for every
setting, and their defaults). They're only the text players see, so a server can reword or
translate it.

| Setting               | Default                                   | Description                                         |
|-----------------------|-------------------------------------------|-----------------------------------------------------|
| `title`               | `Disposal`                                | The disposal inventory's title.                     |
| `messages.disposed`   | `Items disposed: ${count}`                | Shown when a player's disposed of items.            |
| `messages.spectating` | `You can't use Disposal while spectating` | Shown when a spectator tries to open the inventory. |

All of these can use any of [Text Placeholder API's formatting][1]. `${count}` is how many items
were disposed of, including what was inside them (e.g. a shulker box's or a bundle's items).

### Commands

| Command     | Description                   |
|-------------|-------------------------------|
| `/disposal` | Opens the disposal inventory. |

### Key Bindings (Client-side Only)

| Key Binding     | Category  | Description                   |
|-----------------|-----------|-------------------------------|
| `Open Disposal` | INVENTORY | Opens the disposal inventory. |

### Events

#### DISPOSED

Fired when items are disposed of via the disposal inventory. Only fires if at least one item was
actually destroyed (i.e. not just fired every time the inventory is closed).

```
dev.seeruk.bundle.disposal.api.DisposalEvents.DISPOSED
```

**Callback signature:**

```java
void onDisposed(Player player, List<ItemStack> items);
```

| Parameter | Description                   |
|-----------|-------------------------------|
| `player`  | The player who disposed items |
| `items`   | The items that were disposed  |

### Statistics

| Scoreboard Objective            | Description                                        |
|---------------------------------|----------------------------------------------------|
| `seers_disposal.items_disposed` | The total number of items a player has disposed of |

Items inside other items (e.g. in a shulker box or a bundle) count too, as well as the item
they're in.

Objectives can be removed while the server is running, but will be recreated on server restart.
Removing an objective will reset it for all players.

[1]: https://placeholders.pb4.eu/user/text-format/
