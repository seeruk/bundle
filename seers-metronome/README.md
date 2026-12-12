# Seer's Metronome

Keeps server ticks on time on macOS.

## Features

- **Steady Ticks**: Each tick starts when it's meant to, not when macOS gets around to it.
- **Vanilla Behaviour**: Only how promptly the server wakes up changes. Tick rates, catching up,
  sprinting, freezing, and tasks all work as they do in Vanilla.
- **Nothing to Set Up**: No config, system-wide settings, or root access.

## Usage

This mod is server-side, and only does anything on macOS. On any other system it leaves everything
to Vanilla, so it's safe to have installed. It works in singleplayer too.

Put it in your `mods` folder, and look for `(seers-metronome) Initialized` in the log when the
server starts. If it can't set up its timer, there's a warning there instead, and ticks are timed
as they are in Vanilla.

### Why Ticks Are Late on macOS

Between ticks, the server sleeps until the next one is due. To save power, macOS wakes programs up
late, so that it can wake several at once (called timer coalescing). How late depends on how the
server was started. The most it adds is about 5ms from a terminal, but 75ms for anything run by
`launchd` with its default settings. That includes servers run by something that `launchd` started,
like Supervisor.

A tick is only 50ms, so a server that's 75ms late misses the next tick too, and then has to run two
in a row. It still averages 20 ticks a second, so this doesn't show up as low TPS or high MSPT, but
players get their updates in bursts.

These are how late the server woke up from its waits between ticks, over a minute each, with an
empty server on an Apple Silicon MacBook Pro. `Interactive` is one of the options for `ProcessType`
in a `launchd` job's settings.

| Started by                        | Mod | Median | 99% are within |
|-----------------------------------|-----|-------:|---------------:|
| `launchd`                         | No  | 71.3ms |         75.1ms |
| `launchd`                         | Yes |  0.1ms |          2.1ms |
| `launchd`, as `Interactive`       | No  |  2.6ms |          6.6ms |
| `launchd`, as `Interactive`       | Yes |  0.1ms |          2.3ms |
| `launchd`, with every core in use | No  | 73.6ms |         77.5ms |
| `launchd`, with every core in use | Yes |  0.2ms |          5.7ms |

### How It Works

macOS lets programs mark a timer as critical, so that it isn't delayed, but Java has no way to ask
for one. Before the server sleeps, the mod sets a critical timer of its own (using `kqueue`), and a
small thread that waits for that timer wakes the server up.

The server still sleeps as it does in Vanilla, so new tasks wake it up early as usual, and if the
mod's timer ever fails, the server still wakes up by itself, just late.

This isn't a real-time guarantee. Ticks can still start late if the system is busy, or if the last
one took too long.

With this mod, there's no need to turn off timer coalescing for the whole system (i.e. with
`sysctl -w kern.timer.coalescing_enabled=0`).

### Native Access

The mod calls macOS directly, which Java warns about unless it's been allowed. Vanilla does this
too, so you might already see the warning. To allow it, add this to your server's Java arguments,
before `-jar`:

```
--enable-native-access=ALL-UNNAMED
```

It works without this on Java 25, but a later version of Java might need it.
