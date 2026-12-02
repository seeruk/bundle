package dev.seeruk.bundle.digest;

import dev.seeruk.bundle.core.benchmark.Benchmark;
import dev.seeruk.bundle.core.benchmark.BenchmarkTest;
import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.digest.api.Issue;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;

import java.util.List;
import java.util.stream.IntStream;

public class ArchiveBenchmark {
    // Times what's encoded for saving after an issue's published, as an autosave does on the server
    // thread, for archives of a year and two years of busy weekly issues. Only the new issue is
    // saved, with what's shown about every issue.

    private static DigestConfig config;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        config = DistConfigs.read(SeersDigest.MOD_ID, ModConfig.CONFIG, DigestConfig.CODEC);
    }

    @BenchmarkTest
    void savingAfterPublishing() {
        for (final var count : List.of(52, 104)) {
            final var issues = IntStream.rangeClosed(1, count).mapToObj(number -> SyntheticIssues.busy(config, number)).toList();
            final var summaries = issues.stream().map(IssueSummary::of).toList();
            Benchmark.time("digest.archive.save_on_publish." + count + "_issues", () -> List.of(
                Issue.CODEC.encodeStart(NbtOps.INSTANCE, issues.getLast()).getOrThrow(),
                IssueSummary.CODEC.listOf().encodeStart(NbtOps.INSTANCE, summaries).getOrThrow()
            ));
        }
    }
}
