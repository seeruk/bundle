# Seer's Digest

A periodic server digest, published as a Vanilla book, highlighting what players have been up to!

Every day, week, or month, a new issue is published covering everything since the last one: who 
played, who's new, what happened for the first time on the server, advancements, deaths, and who did
the most of whatever you choose to track. Players pick issues up from lecterns, or buy them from 
villagers.

## Features

- **Scheduled Issues**: Published daily, weekly, or monthly, at a time you choose.
- **Configurable Stats**: Track any Vanilla stats or scoreboard objectives, added up, with support
  for wildcards and exclusions.
- **Moments**: Server firsts, advancements, and deaths, as the game announced them.
- **Templated Book**: Every line of the book is configurable, with several ways to write most of
  them, so issues don't all read the same.
- **Comparisons**: Totals can be compared with real-world things, e.g. how far it is to the moon,
  or with the last issue (and also non-real-world things, you can define them!)
- **Lecterns**: Admins can set up lecterns where players read the latest issue, and take a copy.
- **Shops**: Villagers can sell the latest issues and back issues, with older issues costing more.

## Usage

This mod is server-side.

Start by looking over `config.dist.yml`, `book.dist.yml`, and `distribution.dist.yml` (see
[Config](#config)). They explain every setting, and the defaults are a full digest that should work
for most servers as they are. When the server starts, every template in the book is checked, and
one that could never be shown (e.g. a typo in a placeholder) stops it starting, saying where it is.

When an issue's due, every player's stats are added up into the configured groups, whether they're
online or not, and compared with where they were at the last issue. Any moments since then are
added to it, and the issue is saved with the world, forever. If nobody's been active, nothing is
published, and the next issue starts from then. An issue due while the server's stopped is
published when it next starts.

Vanilla pauses a server once it's been empty for a while (60 seconds, by default), and nothing's
checked while it's paused. If an issue comes due while the server is paused, it'll be published as a
player next joins. Stats can't change while nobody's online, so the issue's the same, just late (as
is its announcement). If more than one was due, only one is published, covering all of that time. To
always publish issues on time, set `pause-when-empty-seconds=-1` in `server.properties`.

Each issue's book is written once, when the issue's published, and saved with the world, so every
copy of an issue is the same, whenever it's picked up. A collector's copy bought months later is
just like one picked up on the day. Players are shown by the name they had then (or nickname, with
[Seer's Nicks][1], and their username on hover). Changes to the book's config only apply to issues
published after them, and `/digest book` shows what the next issue would look like now.

Moments only count what the game announced in chat, so deaths need the `show_death_messages` game
rule on. Firsts are seeded from players' advancements and stats when Digest is first added to a
world, so old advancements aren't reported as firsts. Vanilla doesn't keep what players died of
though, so each way of dying can still be a first once after adding it.

### Getting issues to players

There's no command for players to get an issue, they have to go and pick one up, so a new issue
feels like it's been published.

To set up a lectern, look at an empty one and run `/digest lectern add`. It shows a blank book, and
opening it shows the latest issue. Taking the book gives the player a copy, up to
`copies_per_player` copies of each issue. Copies can't be copied again, and lost copies aren't
replaced, so they're worth looking after!

To set up a shop, look at a villager and run `/digest shop add <id>`, with a shop from
`distribution.yml`. The villager wears the shop's profession's outfit, keeps its job, and sells the
shop's range of issues. Each older issue costs more, so old issues become collector's copies. Shop
villagers otherwise go about their day as usual (and stay shops if they're zombified and cured).
Like any villager, they can be named with a name tag, make a baby villager when used with a
villager spawn egg, and don't trade while they're asleep.

An announcement is sent to everyone online when an issue's published. It's worth changing it to say
where issues can be picked up, if players won't know.

### Config

Settings are split over three files in `config/seers-digest/`, each with a `.dist.yml` next to it
showing every setting and their defaults. Settings that hold a list (e.g. `groups` or `sections`)
replace the whole list, so copy any of the defaults you want to keep.

#### config.yml

| Setting            | Default               | Description                                                   |
|--------------------|-----------------------|---------------------------------------------------------------|
| `timezone`         | `UTC`                 | The time zone for the schedule and night hours.               |
| `schedule`         | Sunday at 18:00       | When issues are published (`every`, `on`, and `at`).          |
| `night_hours`      | `00:00` to `06:00`    | When time played counts towards `seers_digest.night_ticks`.   |
| `excluded_players` | `[]`                  | Players who are left out of issues (see below).               |
| `groups`           | See `config.dist.yml` | The stats each issue adds up, named for the book (see below). |
| `comparisons`      | See `config.dist.yml` | Things the book can compare totals with (see below).          |

`schedule.every` is `day`, `week`, or `month`. `on` is a day of the week, or a day of the month
(`1` to `31`, or `last`), and `at` is a time, e.g. `"18:00"`. Changing `schedule` or `timezone`
starts the current issue again from nothing.

#### Excluded Players

Players in `excluded_players` don't count in issues, e.g. an admin account used to set the server
up. While a player's on the list, nothing they've done is included in new issues, even from before
they were added: their stats, deaths, and advancements are left out, and they're not listed as new
or active players. They don't use up firsts either, so the first other player to do something still
gets the credit. If they kill someone, that player's death is still included, and can name them.

Each can be a UUID or a username (ignoring case). UUIDs are safer, as a username stops matching if
the player changes it, or if Vanilla's profile cache forgets them.

```yaml
excluded_players:
- "27388006-09f1-4489-b652-29f691c36466"
- "SeerUK"
```

If a player's taken off the list, their stats since the current issue started count again, including
from while they were on it. Their deaths and advancements from that time don't, as they weren't
recorded.

If only excluded players have been active when an issue's due, nothing's published, and the next
issue starts from then.

Issues that are already published never change. Any firsts a player made before they were added to
the list stay used up, even if they hadn't been published yet.

#### Groups

| Setting | Description                                                                  |
|---------|------------------------------------------------------------------------------|
| `id`    | The group's name in the book's templates, e.g. `miner` for `${miner.total}`. |
| `unit`  | `count` (the default), `distance` (shown in blocks), or `duration` (hours).  |
| `stats` | The stats added up for each player.                                          |

Vanilla stats use their scoreboard criterion names (e.g. `minecraft.mined:minecraft.stone`), and
scoreboard objectives are `scoreboard:<objective>`. A `*` matches anything, and a pattern starting
with `!` leaves out whatever it matches. Each stat is only counted once, however many patterns match
it. Any mod's scoreboard objectives can be used, e.g. messages sent, from [Seer's Chat][2].

Issues count stats much like Prometheus counts counters. A stat that goes down keeps what it
counted in the issue, and counts on from its new value. That's a Vanilla stat that goes down (e.g.
`time_since_death`, when the player dies), or a scoreboard score that's set lower, or removed (with
its objective, or with `/scoreboard players reset`), which counts on from 0. A stat that goes down
without the server seeing it (e.g. a file edited while it's stopped) counts up from 0, and what it
counted before is lost.

The default groups include stats from my other mods: [Seer's AFK][4], [Chat][2], [Disposal][5],
[Item Text][6], [Nicks][1], [PropSwap][7], and [Resource Zones][8]. You don't need them installed. A
group for a mod that isn't installed is counted as 0, so the default book leaves it out. Shortly
after the server starts, a warning is logged for any exact name (without a `*`) that isn't a stat
or objective, e.g. a typo, or an objective from a mod that isn't installed.

#### Comparisons

| Setting  | Description                                                                 |
|----------|-----------------------------------------------------------------------------|
| `id`     | The comparison's name in the book's templates, e.g. `per:moon`.             |
| `unit`   | The kind of total it can be compared with: `count`, `distance`, `duration`. |
| `amount` | How big it is: blocks for a distance, seconds for a duration.               |

#### book.yml

| Setting       | Default             | Description                                                    |
|---------------|---------------------|----------------------------------------------------------------|
| `title`       | `Seer's Digest`     | The book's name, at most 25 characters.                        |
| `author`      | `The Editors`       | Who the book is by.                                            |
| `date_format` | `d MMM yyyy`        | How dates are shown, as a Java date pattern.                   |
| `cover`       | See `book.dist.yml` | The cover page's template, and whether it's centred.           |
| `contents`    | See `book.dist.yml` | The contents page's title, and each section's clickable entry. |
| `continued`   | ` (cont.)`          | Added to a section's title on each page it carries on to.      |
| `name_hover`  | See `book.dist.yml` | A nicknamed player's tooltip, with `${username}`.              |
| `sections`    | See `book.dist.yml` | The book's sections, in order (see below).                     |

Templates use placeholders like `${issue.number}` or `${miner.total}`, and filters after a `|` to
format them, e.g. `${explorer.total|per:moon|percent}` for how far everyone travelled as a
percentage of the way to the moon. Most lines can be a list of formats, and one is picked at random
from those that read well (e.g. not showing 0, or a leader when there isn't one). `book.dist.yml`
lists every placeholder and filter, with examples.

#### Sections

Every section has an `id`, a `title`, and optionally `max_pages`. Entries that don't fit are left
out, and the book has to fit in 100 pages, so later sections are left out first.

| Setting   | Description                                                                  |
|-----------|------------------------------------------------------------------------------|
| `entries` | For a fixed section, its entries in order, each with its `formats`.          |
| `list`    | For a list section, the list it shows an entry for each item of (see below). |
| `ranking` | Instead of `list`, a group, to list its players highest first.               |
| `limit`   | The most items a list section shows.                                         |
| `intro`   | What a list section says before its items.                                   |
| `entry`   | How each item is written, which can differ by key in lists that have them.   |
| `more`    | What a list section says after its items, if any were left out.              |

| List           | Items                                                                   |
|----------------|-------------------------------------------------------------------------|
| `deaths`       | Each kind of death each player had, most times first.                   |
| `advancements` | Each advancement earned, with everyone who earned it, challenges first. |
| `firsts`       | Each thing done for the first time on the server, challenges first.     |
| `new_players`  | Each player who's new this issue.                                       |
| `leaders`      | Each group's leader.                                                    |

#### distribution.yml

| Setting             | Default                     | Description                                                  |
|---------------------|-----------------------------|--------------------------------------------------------------|
| `announcement`      | See `distribution.dist.yml` | Sent to everyone online when an issue's published.           |
| `copies_per_player` | `1`                         | Copies of each issue a player can take, or `0` for no limit. |
| `messages`          | See `distribution.dist.yml` | What players are told at lecterns and shops.                 |
| `shops`             | See `distribution.dist.yml` | Villager shops that sell issues (see below).                 |

Messages can use any of [Text Placeholder API's formatting][3].

#### Shops

| Setting           | Description                                                               |
|-------------------|---------------------------------------------------------------------------|
| `id`              | The shop's name in `/digest shop add`.                                    |
| `title`           | The title of the shop's trading screen.                                   |
| `profession`      | The Vanilla profession whose outfit its villagers wear, e.g. `librarian`. |
| `issues.newest`   | The newest issue it sells, counted back from the latest, which is 0.      |
| `issues.oldest`   | The oldest issue it sells. A shop can sell at most 30 issues.             |
| `price.item`      | What issues are paid for with, e.g. `minecraft:emerald`.                  |
| `price.base`      | How many of the item the shop's newest issue costs.                       |
| `price.per_issue` | How many more each older issue costs, up to two stacks.                   |

A villager whose shop is removed from the config loses its job.

### Commands

Commands are only for admins (permission level 2).

| Command                  | Description                                                                               |
|--------------------------|-------------------------------------------------------------------------------------------|
| `/digest publish`        | Publishes the current issue now. The next one covers from now.                            |
| `/digest list [page]`    | Lists issues, 10 a page, newest first, with their dates and how many players were active. |
| `/digest book [number]`  | Gives you an issue's book, or without a number, a preview of the next.                    |
| `/digest lectern add`    | Makes the empty lectern you're looking at show the latest issue.                          |
| `/digest lectern remove` | Makes the lectern you're looking at an ordinary lectern again.                            |
| `/digest shop add <id>`  | Makes the villager you're looking at sell issues for the shop.                            |
| `/digest shop remove`    | Makes the shop villager you're looking at an ordinary villager again.                     |

### Events

#### DigestEvents.PUBLISHED

Fired when an issue is published, once the next issue has started. It's not fired if nobody was
active, as nothing is published.

```
dev.seeruk.bundle.digest.api.DigestEvents.PUBLISHED
```

**Callback signature:**

```java
void onPublished(MinecraftServer server, Issue issue);
```

| Parameter | Description                                                                      |
|-----------|----------------------------------------------------------------------------------|
| `server`  | The server it was published on.                                                  |
| `issue`   | The issue: its number, title, dates, each group's results, players, and moments. |

### Statistics

| Scoreboard Objective         | Description                                                                                         |
|------------------------------|-----------------------------------------------------------------------------------------------------|
| `seers_digest.night_ticks`   | The number of ticks a player has played during `night_hours`.                                       |
| `seers_digest.nether_visits` | The number of times a player has gone to the Nether.                                                |
| `seers_digest.end_visits`    | The number of times a player has gone to the End.                                                   |
| `seers_digest.xp_picked_up`  | The experience a player has picked up in orbs, including any that went into repairing their items. |

Objectives can be removed while the server is running, but will be recreated on server restart.
Removing an objective will reset it for all players.

[1]: ../seers-nicks
[2]: ../seers-chat
[3]: https://placeholders.pb4.eu/user/text-format/
[4]: ../seers-afk
[5]: ../seers-disposal
[6]: ../seers-item-text
[7]: ../seers-propswap
[8]: ../seers-resource-zones
