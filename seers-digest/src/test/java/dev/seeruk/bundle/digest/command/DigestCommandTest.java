package dev.seeruk.bundle.digest.command;

import dev.seeruk.bundle.digest.IssueSummary;
import dev.seeruk.bundle.digest.api.Issue;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DigestCommandTest {
    private static final UUID SEER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID ALEX = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Test
    void describesIssuesWithTheirDatesAsTheBookWritesThem() {
        final var issue = new Issue(
            3,
            "Seer's Digest",
            "The Editors",
            Instant.parse("2026-11-16T18:00:00Z"),
            Instant.parse("2026-11-23T18:00:00Z"),
            Map.of(),
            List.of(SEER, ALEX),
            List.of(ALEX),
            Issue.Moments.EMPTY
        );

        final var described = DigestCommand.describe(IssueSummary.of(issue), ZoneOffset.UTC);

        assertTrue(described.contains("16 to 23 Nov 2026"), "Dates aren't as the book writes them: " + described);
    }

    @Test
    void pagesListTheNewestIssuesFirst() {
        final var issues = IntStream.rangeClosed(1, DigestCommand.PAGE_SIZE + 3)
            .mapToObj(DigestCommandTest::summary)
            .toList();

        assertEquals(
            IntStream.iterate(DigestCommand.PAGE_SIZE + 3, number -> number - 1).limit(DigestCommand.PAGE_SIZE).boxed().toList(),
            numbers(DigestCommand.page(issues, 1)),
            "first page"
        );
        assertEquals(List.of(3, 2, 1), numbers(DigestCommand.page(issues, 2)), "last page");
    }

    private static IssueSummary summary(int number) {
        return IssueSummary.of(new Issue(
            number,
            "Seer's Digest",
            "The Editors",
            Instant.parse("2026-11-16T18:00:00Z"),
            Instant.parse("2026-11-23T18:00:00Z"),
            Map.of(),
            List.of(),
            List.of(),
            Issue.Moments.EMPTY
        ));
    }

    private static List<Integer> numbers(List<IssueSummary> issues) {
        return issues.stream().map(IssueSummary::number).toList();
    }
}
