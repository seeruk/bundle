package dev.seeruk.bundle.digest.book;

import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * What a book says, ready to be laid out into pages (see {@link BookLayout}).
 *
 * @param cover        The cover page.
 * @param centredCover Whether each of the cover's lines is centred.
 * @param sections     The sections with something to say, in order.
 * @param wording      The words the layout adds around the sections.
 */
public record WrittenBook(
    Component cover,
    boolean centredCover,
    List<BookSection> sections,
    BookLayout.Wording wording
) {}
