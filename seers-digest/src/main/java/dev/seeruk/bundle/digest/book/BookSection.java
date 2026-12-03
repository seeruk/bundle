package dev.seeruk.bundle.digest.book;

import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Optional;
import java.util.function.IntFunction;

/**
 * A titled part of a book, starting on a new page, made of entries (e.g. one for each death). An
 * entry can have its own line breaks, and lines too wide for a page are wrapped to fit.
 *
 * @param id       The section's ID in the book's config.
 * @param title    The section's displayed title.
 * @param entries  What the section says, in order.
 * @param maxPages The most pages the section can take, or 0 for as many as it needs.
 * @param more     Given how many entries didn't fit in its pages, the entry that ends the section
 *                 in their place, if any (e.g. "…and 12 more").
 */
public record BookSection(
    String id,
    Component title,
    List<Component> entries,
    int maxPages,
    IntFunction<Optional<Component>> more
) {}
