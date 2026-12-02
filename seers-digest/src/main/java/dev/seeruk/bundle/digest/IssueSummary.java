package dev.seeruk.bundle.digest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.core.time.TimeCodecs;
import dev.seeruk.bundle.digest.api.Issue;

import java.time.Instant;

/**
 * What's shown about a published issue without its stats and moments, e.g. in a list of issues.
 *
 * @param number        Which issue it is, from 1.
 * @param title         The digest's title it was published under.
 * @param author        Who it was published by.
 * @param started       When the time it covers started.
 * @param ended         When the time it covers ended, i.e. when it was published.
 * @param activePlayers How many players were active in that time.
 * @param newPlayers    How many of them were new.
 */
public record IssueSummary(
    int number,
    String title,
    String author,
    Instant started,
    Instant ended,
    int activePlayers,
    int newPlayers
) {
    public static final Codec<IssueSummary> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.INT.fieldOf("number").forGetter(IssueSummary::number),
        Codec.STRING.fieldOf("title").forGetter(IssueSummary::title),
        Codec.STRING.fieldOf("author").forGetter(IssueSummary::author),
        TimeCodecs.INSTANT.fieldOf("started").forGetter(IssueSummary::started),
        TimeCodecs.INSTANT.fieldOf("ended").forGetter(IssueSummary::ended),
        Codec.INT.fieldOf("active_players").forGetter(IssueSummary::activePlayers),
        Codec.INT.fieldOf("new_players").forGetter(IssueSummary::newPlayers)
    ).apply(instance, IssueSummary::new));

    public static IssueSummary of(Issue issue) {
        return new IssueSummary(
            issue.number(),
            issue.title(),
            issue.author(),
            issue.started(),
            issue.ended(),
            issue.activePlayers().size(),
            issue.newPlayers().size()
        );
    }
}
