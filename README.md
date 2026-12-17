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

## Releases

Each mod has its own version, and is released on its own, on the [releases page][releases], with
its changes listed in its `CHANGELOG.md`. Its jar is built by the release workflow, from the
commit the release's tag (e.g. `seers-core/0.2.0+26.4`) points at, with an attestation saying so,
which can be checked via the GitHub CLI like so:

```bash
gh attestation verify seers-core-0.2.0+26.4.jar --repo seeruk/bundle \
  --signer-workflow seeruk/bundle/.github/workflows/release.yml
```

To release mods, run `tools/bump-version.sh release <mod>...`, then commit and push. Each mod at a
released version with no tag yet is then built, tagged, and released.

## License

Mozilla Public License 2.0 (MPL 2.0)

[releases]: https://github.com/seeruk/bundle/releases
