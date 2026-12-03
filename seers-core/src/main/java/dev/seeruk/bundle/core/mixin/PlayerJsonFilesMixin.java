package dev.seeruk.bundle.core.mixin;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.stream.JsonWriter;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.seeruk.bundle.core.storage.AtomicFiles;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.stats.ServerStatsCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;

/**
 * Saves players' stats and advancements files whole (see {@link AtomicFiles}), as Vanilla writes
 * over the old file in place, so a crash while saving can leave a file that can't be read, which
 * Vanilla then treats as the player having none.
 */
@Mixin({ServerStatsCounter.class, PlayerAdvancements.class})
abstract class PlayerJsonFilesMixin {
    // Both save by opening a writer on the file, then writing their JSON to it. The writer's opened
    // on nothing instead, so the file's left alone, and the JSON is written to a file of its own,
    // which is moved into place once it's been written in full.

    @WrapOperation(
        method = "save",
        at = @At(
            value = "INVOKE",
            target = "Ljava/nio/file/Files;newBufferedWriter(Ljava/nio/file/Path;Ljava/nio/charset/Charset;[Ljava/nio/file/OpenOption;)Ljava/io/BufferedWriter;"
        )
    )
    private BufferedWriter core$openNothing(
        Path file,
        Charset charset,
        OpenOption[] options,
        Operation<BufferedWriter> original,
        @Share("file") LocalRef<Path> sharedFile,
        @Share("charset") LocalRef<Charset> sharedCharset
    ) {
        sharedFile.set(file);
        sharedCharset.set(charset);
        return new BufferedWriter(Writer.nullWriter());
    }

    @WrapOperation(
        method = "save",
        at = @At(
            value = "INVOKE",
            target = "Lcom/google/gson/Gson;toJson(Lcom/google/gson/JsonElement;Lcom/google/gson/stream/JsonWriter;)V"
        )
    )
    private void core$writeWhole(
        Gson gson,
        JsonElement json,
        JsonWriter writer,
        Operation<Void> original,
        @Share("file") LocalRef<Path> sharedFile,
        @Share("charset") LocalRef<Charset> sharedCharset
    ) throws IOException {
        final var file = sharedFile.get();
        // Another mod opened the writer in place of `core$openNothing`, so the JSON's written to
        // it, as Vanilla writes it
        if (file == null) {
            original.call(gson, json, writer);
            return;
        }

        AtomicFiles.replace(file, temp -> {
            try (final var tempWriter = Files.newBufferedWriter(temp, sharedCharset.get())) {
                original.call(gson, json, gson.newJsonWriter(tempWriter));
            }
        });
    }
}
