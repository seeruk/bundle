# bundle

A bundle of my Minecraft mods for the Fabric mod loader.

## TODO

- Keep a world-scoped record of player usernames so Leaders and Digest can look up
  [offline scoreboard stats](seers-core/README.md#offline-scoreboard-stats) after the Vanilla
  profile cache forgets a player.
- Move the player-facing messages in Nicks, Item Text, PropSwap, and Disposal into their configs,
  like Digest's and Leaders', so they can be reworded or translated. That's command results and
  refusals, Item Text's lore dialog, PropSwap's swap messages, and Disposal's title.
- An admin shops mod? Based on the logic used in Digest for custom villagers.
- More metrics in Seer's Metrics: timings of the mods' own work, regular jobs that are failing, and
  whether Discord is connected.
- More timing logs

## Benchmarks

Benchmarks are tests marked with core's `@BenchmarkTest`, which time code with `Benchmark.time`.
They're left out of the usual test run, and each mod runs its own with its `benchmark` task, or
every mod's with `./gradlew benchmark`, e.g.:

```bash
./gradlew :seers-leaders:benchmark
```

Each result is shown with the last run's, from the mod's `build/benchmarks` folder, so the effect
of a change shows straight away.

## License

Mozilla Public License 2.0 (MPL 2.0)
