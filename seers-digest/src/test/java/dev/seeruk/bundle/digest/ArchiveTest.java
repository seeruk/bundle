package dev.seeruk.bundle.digest;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.component.WrittenBookContent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ArchiveTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void booksKeepTheirHoversAndPageLinksWhenSavedAndLoaded(@TempDir Path folder) throws IOException {
        final var name = Component.literal("Seer")
            .withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(Component.literal("Username: Alex"))));
        final var link = Component.literal("Headlines - 3")
            .withStyle(style -> style.withClickEvent(new ClickEvent.ChangePage(3)));
        final var book = new WrittenBookContent(
            Filterable.passThrough("Seer's Digest #1"),
            "The Editors",
            2,
            List.of(Filterable.passThrough(link), Filterable.passThrough(name)),
            true
        );

        // Saved as Minecraft saves the archive's books, compressed in their own file
        final var file = folder.resolve("1.dat");
        final var tag = new CompoundTag();
        tag.put("data", WrittenBookContent.CODEC.encodeStart(NbtOps.INSTANCE, book).getOrThrow());
        NbtIo.writeCompressed(tag, file);
        final var saved = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());

        assertEquals(book, WrittenBookContent.CODEC.parse(NbtOps.INSTANCE, saved.get("data")).getOrThrow());
    }
}
