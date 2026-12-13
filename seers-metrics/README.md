# Seer's Metrics

Serves metrics about the server's health, with Grafana dashboards to show them.

## Features

- **Ticks**: How many there are, how long each one takes, and how late each one starts.
- **Players**: How many are online in each dimension, how many are AFK, and their pings.
- **World**: Entities by type, block entities, chunks, how long saving takes, the world's size, and
  free disk space.
- **Seer's mods**: How long their regular work takes, whether it's failing, and whether
  [Discord][6]'s bot is connected.
- **Java**: Memory (on and off the heap), garbage collection pauses, threads, and CPU usage.
- **Dashboards**: Four for Grafana, ready to import.

## Usage

This mod is server-side, and only for dedicated servers. It's safe to have installed in
singleplayer, but it doesn't serve anything there.

The mod only has the latest numbers, so something else needs to collect them (e.g.
[VictoriaMetrics][1] or [Prometheus][2]), and [Grafana][3] shows them.

### Config

Settings live in `config/seers-metrics/config.yml` (see `config.dist.yml` next to it for every
setting, and their defaults).

| Setting | Default     | Description                                                       |
|---------|-------------|-------------------------------------------------------------------|
| `host`  | `127.0.0.1` | The address to serve metrics on. `0.0.0.0` is all of them.        |
| `port`  | `25590`     | The port to serve metrics on. It must be different to the game's. |

There's no login, so by default only programs on the same machine can read the metrics. To collect
them from another machine, set `host` to `0.0.0.0`, and use your firewall to keep everyone else out.

To check it's working, open `http://127.0.0.1:25590/metrics` on the server's machine, or run:

```bash
curl http://127.0.0.1:25590/metrics
```

### Collecting Metrics

VictoriaMetrics and Prometheus both use the same config for this, e.g. in a `scrape.yml`:

```yaml
scrape_configs:
  - job_name: minecraft
    scrape_interval: 15s
    static_configs:
      - targets: ["127.0.0.1:25590"]
```

For VictoriaMetrics, pass it that file when you start it. It only keeps a month of metrics unless
you tell it otherwise, so set `-retentionPeriod` too if you want to look further back:

```bash
victoria-metrics -promscrape.config=scrape.yml -retentionPeriod=1y
```

You can collect from several servers by adding each one to `targets`. The dashboards have a menu for
picking between them.

### How It Works

Ticks are timed as they happen, and everything in the world is counted every 20 ticks (so once a
second, unless the server's lagging). Collecting the metrics only reads the latest counts, so it
doesn't wait for the server, and barely affects it. It works while the server's stuck too, which is
when you need it most.

While the server's paused, TPS is 0, and the world's counts stay as they were.

### Dashboards

The dashboards are in the [`dashboards`](dashboards) folder:

- **Overview**: Whether the server's healthy right now, and has been lately. Start here.
- **World**: What's loaded in each dimension, for finding what's slowing the server down.
- **Mods**: Whether Seer's mods are working, and how long their regular work takes.
- **JVM**: Java's memory, garbage collection, and threads.

To set them up in Grafana:

1. Add a Prometheus data source, with the URL of wherever your metrics are collected (e.g.
   `http://127.0.0.1:8428` for VictoriaMetrics, which works as one too). If you changed
   `scrape_interval`, set the data source's scrape interval to match.
2. Go to Dashboards, then New, then Import, and upload each file.

Each panel has an "i" next to its title that explains what it shows. The dashboards use your
browser's time zone, and link to each other at the top.

### What to Look For

- **Tick time** is the best sign of lag. A tick is due every 50ms, so the server can't keep up if
  they often take longer than that. TPS only drops once it's already falling behind.
- **Late ticks** are ones that started late. If they're late when tick times are low, something
  between ticks is holding the server up. That can be loading chunks (see the World dashboard), or
  something outside of the game, e.g. the machine being busy.
- **Memory** is what was still in use after the last garbage collection, as that's close to what
  the server really needs. Heap usage goes up and down all the time, so it doesn't say much alone.
- **Pause lengths** show when garbage collection stopped the game. If a lag spike lines up with one,
  that's probably what caused it.
- **World saves** hold the server up too, every 5 minutes. If lag spikes line up with them, saving
  is taking too long, e.g. because the disk's slow.
- **Failing work** is something one of Seer's mods does regularly that isn't working. It's only
  logged when it starts failing, so check the log from then.

These tell you when something's wrong, and roughly where. To find out exactly what's taking up tick
time, use a profiler, like [Spark][4].

### Metrics

Everything below is served at `/metrics`. Counts ending in `_total` start again from 0 when the
server restarts, which `rate` and `increase` queries allow for.

#### Ticks

| Metric                            | Description                                                                                                               |
|-----------------------------------|---------------------------------------------------------------------------------------------------------------------------|
| `minecraft_tick_duration_seconds` | How long ticks took (a histogram). The rate of its `_count` is TPS.                                                       |
| `minecraft_tick_delay_seconds`    | How long after they were due ticks started (a histogram).                                                                 |
| `minecraft_last_tick_age_seconds` | How long it's been since the server last started a tick. It keeps going up if the server's stuck, but not if it's paused. |
| `minecraft_paused`                | 1 if the server's paused because it's empty, or 0 if not.                                                                 |

#### Players

| Metric                          | Labels      | Description                                                                                    |
|---------------------------------|-------------|------------------------------------------------------------------------------------------------|
| `minecraft_players`             | `dimension` | How many players are online.                                                                   |
| `minecraft_player_joins_total`  |             | How many times players have joined.                                                            |
| `minecraft_player_leaves_total` |             | How many times players have left.                                                              |
| `minecraft_player_ping_seconds` |             | Online players' pings, each recorded every 20 ticks (a histogram). Any under 4ms are left out. |
| `seers_afk_players`             |             | How many players are AFK. Needs Seer's AFK.                                                    |

#### World

| Metric                             | Labels                          | Description                                                                                                |
|------------------------------------|---------------------------------|------------------------------------------------------------------------------------------------------------|
| `minecraft_entities`               | `dimension`, `type`, `category` | How many entities are loaded.                                                                              |
| `minecraft_ticking_block_entities` | `dimension`                     | How many block entities are ticking.                                                                       |
| `minecraft_loaded_chunks`          | `dimension`                     | How many chunks are ready to use.                                                                          |
| `minecraft_ticking_chunks`         | `dimension`                     | How many loaded chunks have their entities ticking.                                                        |
| `minecraft_waiting_chunks`         | `dimension`                     | How many chunks are needed, but haven't finished loading.                                                  |
| `minecraft_chunk_loads_total`      | `dimension`, `generated`        | How many chunks have finished loading. `generated` is `true` for new ones, and `false` for ones from disk. |
| `minecraft_save_duration_seconds`  |                                 | How long saving the world held the server up, e.g. for an autosave (a histogram).                          |
| `minecraft_world_size_bytes`       |                                 | How much space the world takes up, measured every 10 minutes.                                              |
| `minecraft_world_disk_free_bytes`  |                                 | How much space is left on the world's disk.                                                                |

#### Seer's Mods

| Metric                                | Labels        | Description                                                                                    |
|---------------------------------------|---------------|------------------------------------------------------------------------------------------------|
| `seers_work_duration_seconds`         | `mod`, `name` | How long the mods' regular work (e.g. this mod's counting) took each time (a histogram).       |
| `seers_work_failing`                  | `mod`, `name` | 1 if the work failed the last time it was done, or 0 if not.                                   |
| `seers_discord_connected`             |               | 1 if the bot's connected to Discord, and can send messages, or 0 if not. Needs Seer's Discord. |
| `seers_discord_unsent_messages_total` |               | How many messages couldn't be sent to Discord. Needs Seer's Discord.                           |

`mod` is the mod's short name (e.g. `metrics`), and `name` is what the work is.

#### Java and the System

| Metric                      | Labels        | Description                                                                             |
|-----------------------------|---------------|-----------------------------------------------------------------------------------------|
| `jvm_allocated_bytes_total` |               | How much memory has been allocated to new objects.                                      |
| `jvm_gc_pause_seconds`      | `gc`          | How long garbage collection paused everything for (a histogram).                        |
| `jvm_gc_pauses_total`       | `gc`, `cause` | How many times garbage collection has paused everything, and why, as Java describes it. |
| `jvm_heap_after_gc_bytes`   |               | How much heap was still in use after the last garbage collection.                       |
| `system_cpu_usage_ratio`    |               | How much of the machine's CPU is in use by everything on it, from 0 to 1.               |
| `system_cpus`               |               | How many CPU cores Java can use.                                                        |

The rest of the `jvm_*` and `process_*` metrics are the standard ones from the
[Prometheus Java library][5].

Garbage collection pauses are timed to the millisecond, as that's all Java gives, so ones from ZGC
(which are far shorter) show as 0. On macOS, there's no metric for how much memory the server uses
altogether, only for the parts that Java keeps track of.

[1]: https://docs.victoriametrics.com/victoriametrics/single-server-victoriametrics/
[2]: https://prometheus.io/
[3]: https://grafana.com/oss/grafana/
[4]: https://spark.lucko.me/
[5]: https://prometheus.github.io/client_java/instrumentation/jvm/
[6]: ../seers-discord
