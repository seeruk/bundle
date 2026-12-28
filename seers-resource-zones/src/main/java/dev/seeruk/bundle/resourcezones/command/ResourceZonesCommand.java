package dev.seeruk.bundle.resourcezones.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.seeruk.bundle.core.command.CommandExecutors;
import dev.seeruk.bundle.core.command.NamespacedCommands;
import dev.seeruk.bundle.resourcezones.ResourceZones;
import dev.seeruk.bundle.resourcezones.ResourceZonesConfig;
import dev.seeruk.bundle.resourcezones.SeersResourceZones;
import dev.seeruk.bundle.resourcezones.biome.BiomeFloodFill;
import dev.seeruk.bundle.resourcezones.biome.BiomeSampler;
import dev.seeruk.bundle.resourcezones.edit.EditMode;
import dev.seeruk.bundle.resourcezones.edit.ZoneEdit;
import dev.seeruk.bundle.resourcezones.edit.ZoneEditor;
import dev.seeruk.bundle.resourcezones.particles.ParticleIntensity;
import dev.seeruk.bundle.resourcezones.particles.ParticleSettings;
import dev.seeruk.bundle.resourcezones.particles.ParticleStyle;
import dev.seeruk.bundle.resourcezones.particles.ZoneParticles;
import dev.seeruk.bundle.resourcezones.scry.ZoneShape;
import dev.seeruk.bundle.text.TextParsers;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.commands.arguments.coordinates.ColumnPosArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

import static dev.seeruk.bundle.core.command.CommandReplies.fail;
import static dev.seeruk.bundle.core.command.CommandReplies.succeed;
import static dev.seeruk.bundle.core.command.CommandReplies.succeedAndBroadcast;

/**
 * {@code /resourcezones}: all resource-zone related commands. For admins, staging and committing
 * changes to resource zones by chunk, rectangle, biome flood-fill, connected zone removal, or by
 * flying over chunks; and for all players, to toggle borders and configure fallback particle
 * settings.
 */
public final class ResourceZonesCommand {
    static final String NAME = "resourcezones";
    static final int MAX_RECTANGLE_CHUNKS = 16_384;
    static final int DEFAULT_BIOME_RADIUS_CHUNKS = 32;
    static final int MAX_BIOME_RADIUS_CHUNKS = 128;
    static final int BIOME_TILE_SIZE = 2;
    static final int MAX_BIOME_VISITED_TILES = 16_384;

    private static final Predicate<CommandSourceStack> ADMIN = Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);

    private ResourceZonesCommand() {}

    public static void register(
        CommandDispatcher<CommandSourceStack> dispatcher,
        ResourceZonesConfig.Messages messages
    ) {
        NamespacedCommands.register(
            dispatcher, SeersResourceZones.MOD_ID, NAME, name -> Commands.literal(name)
                .then(chunkCommand("add", true).requires(ADMIN))
                .then(chunkCommand("remove", false).requires(ADMIN))
                .then(Commands.literal("commit").requires(ADMIN)
                    .executes(CommandExecutors.logged(context -> commitEdit(context.getSource()))))
                .then(Commands.literal("discard").requires(ADMIN)
                    .executes(CommandExecutors.logged(context -> discardEdit(context.getSource()))))
                .then(editCommand().requires(ADMIN))
                .then(bordersCommand(messages.borders()))
        );
    }

    /**
     * Creates a subcommand that acts on the chunk at the given block column position, the inclusive
     * rectangle of chunks between two block column positions, or without either, the chunk the
     * entity running it is in. Without coordinates, it needs an entity, as the console runs
     * commands from the world spawn.
     */
    private static LiteralArgumentBuilder<CommandSourceStack> chunkCommand(String name, boolean adding) {
        final var command = Commands.literal(name)
            .executes(CommandExecutors.logged(context -> {
                final var source = context.getSource();
                final var chunk = source.getEntityOrException().chunkPosition();
                return change(source, chunk, chunk, adding);
            }))
            .then(biomeSubcommand(adding));

        if (!adding) {
            command.then(removeZoneSubcommand());
        }

        return command
            .then(Commands.argument("from", ColumnPosArgument.columnPos())
                .executes(CommandExecutors.logged(context -> {
                    final var chunk = ColumnPosArgument.getColumnPos(context, "from").toChunkPos();
                    return change(context.getSource(), chunk, chunk, adding);
                }))
                .then(Commands.argument("to", ColumnPosArgument.columnPos())
                    .executes(CommandExecutors.logged(context -> {
                        final var from = ColumnPosArgument.getColumnPos(context, "from").toChunkPos();
                        final var to = ColumnPosArgument.getColumnPos(context, "to").toChunkPos();
                        return change(context.getSource(), from, to, adding);
                    }))));
    }

    /**
     * {@code biome <biome> [radius] [x z]}: flood-fills contiguous snapped tiles matching
     * {@code biome} at any height, clamped to {@code radius} chunks around {@code x z} (or the
     * entity's current chunk).
     */
    private static LiteralArgumentBuilder<CommandSourceStack> biomeSubcommand(boolean adding) {
        return Commands.literal("biome")
            .then(Commands.argument("biome", ResourceArgument.resource(Registries.BIOME))
                .executes(CommandExecutors.logged(context -> {
                    final var source = context.getSource();
                    final var biome = ResourceArgument.getResource(context, "biome", Registries.BIOME);
                    final var start = source.getEntityOrException().chunkPosition();
                    return changeBiome(source, biome, DEFAULT_BIOME_RADIUS_CHUNKS, start, adding);
                }))
                .then(Commands.argument("radius", IntegerArgument.integer(0, MAX_BIOME_RADIUS_CHUNKS))
                    .executes(CommandExecutors.logged(context -> {
                        final var source = context.getSource();
                        final var biome = ResourceArgument.getResource(context, "biome", Registries.BIOME);
                        final var radius = IntegerArgument.getInteger(context, "radius");
                        final var start = source.getEntityOrException().chunkPosition();
                        return changeBiome(source, biome, radius, start, adding);
                    }))
                    .then(Commands.argument("from", ColumnPosArgument.columnPos())
                        .executes(CommandExecutors.logged(context -> {
                            final var biome = ResourceArgument.getResource(context, "biome", Registries.BIOME);
                            final var radius = IntegerArgument.getInteger(context, "radius");
                            final var start = ColumnPosArgument.getColumnPos(context, "from").toChunkPos();
                            return changeBiome(context.getSource(), biome, radius, start, adding);
                        })))));
    }

    /**
     * {@code remove zone [x z]}: removes the entire resource zone connected along chunk sides to
     * {@code x z} (or the entity's current chunk).
     */
    private static LiteralArgumentBuilder<CommandSourceStack> removeZoneSubcommand() {
        return Commands.literal("zone")
            .executes(CommandExecutors.logged(context -> {
                final var source = context.getSource();
                final var start = source.getEntityOrException().chunkPosition();
                return removeZone(source, start);
            }))
            .then(Commands.argument("from", ColumnPosArgument.columnPos())
                .executes(CommandExecutors.logged(context -> {
                    final var start = ColumnPosArgument.getColumnPos(context, "from").toChunkPos();
                    return removeZone(context.getSource(), start);
                })));
    }

    /**
     * The {@code edit} subcommand, which shows the player's edit, with subcommands to start adding
     * or removing chunks by flying over them, or to pause editing.
     */
    private static LiteralArgumentBuilder<CommandSourceStack> editCommand() {
        final var edit = Commands.literal("edit")
            .executes(CommandExecutors.logged(context -> describeEdit(context.getSource())));

        for (final var mode : List.of(EditMode.ADD, EditMode.REMOVE)) {
            edit.then(Commands.literal(mode == EditMode.ADD ? "add" : "remove")
                .executes(CommandExecutors.logged(context -> startEdit(context.getSource(), mode))));
        }

        return edit
            .then(Commands.literal("pause").executes(CommandExecutors.logged(context -> pauseEdit(context.getSource()))));
    }

    /**
     * The {@code borders} subcommand, which shows the player's border settings, with subcommands to
     * turn borders {@code on} or {@code off}, and a {@code particles} subcommand for fallback
     * particle intensity and style.
     */
    private static LiteralArgumentBuilder<CommandSourceStack> bordersCommand(
        ResourceZonesConfig.BorderMessages messages
    ) {
        return Commands.literal("borders")
            .executes(CommandExecutors.logged(context -> describeBorders(context.getSource(), messages)))
            .then(Commands.literal("on")
                .executes(CommandExecutors.logged(context -> changeParticles(
                    context.getSource(),
                    settings -> settings.withVisible(true),
                    messages.turnedOn().format(Map.of())
                ))))
            .then(Commands.literal("off")
                .executes(CommandExecutors.logged(context -> changeParticles(
                    context.getSource(),
                    settings -> settings.withVisible(false),
                    messages.turnedOff().format(Map.of())
                ))))
            .then(particlesCommand(messages.particles()));
    }

    /**
     * The {@code particles} subcommand under {@code borders}, which shows the player's fallback
     * particle settings, with a subcommand for each intensity and a {@code style} subcommand for
     * each style.
     */
    private static LiteralArgumentBuilder<CommandSourceStack> particlesCommand(
        ResourceZonesConfig.ParticleMessages messages
    ) {
        final var particles = Commands.literal("particles")
            .executes(CommandExecutors.logged(context -> describeParticles(context.getSource(), messages)));

        for (final var intensity : ParticleIntensity.values()) {
            particles.then(Commands.literal(intensity.getSerializedName())
                .executes(CommandExecutors.logged(context -> changeParticles(
                    context.getSource(),
                    settings -> settings.withIntensity(intensity),
                    messages.intensitySet().format(Map.of("intensity", Component.literal(intensity.getSerializedName())))
                ))));
        }

        final var style = Commands.literal("style");
        for (final var value : ParticleStyle.values()) {
            style.then(Commands.literal(value.getSerializedName())
                .executes(CommandExecutors.logged(context -> changeParticles(
                    context.getSource(),
                    settings -> settings.withStyle(value),
                    messages.styleSet().format(Map.of("style", Component.literal(value.getSerializedName())))
                ))));
        }

        return particles.then(style);
    }

    private static int change(CommandSourceStack source, ChunkPos from, ChunkPos to, boolean adding) {
        final var minX = Math.min(from.x(), to.x());
        final var maxX = Math.max(from.x(), to.x());
        final var minZ = Math.min(from.z(), to.z());
        final var maxZ = Math.max(from.z(), to.z());
        final var width = (long) maxX - minX + 1;
        final var height = (long) maxZ - minZ + 1;
        if (width > MAX_RECTANGLE_CHUNKS || height > MAX_RECTANGLE_CHUNKS / width) {
            return fail(
                source, TextParsers.parseAsTrusted(
                    "<red>Area is too large (%d×%d chunks); the limit is %d chunks</red>".formatted(
                        width,
                        height,
                        MAX_RECTANGLE_CHUNKS
                    )
                )
            );
        }

        final var chunks = HashSet.<ChunkPos>newHashSet((int) (width * height));
        for (var x = minX; x <= maxX; x++) {
            for (var z = minZ; z <= maxZ; z++) {
                chunks.add(new ChunkPos(x, z));
            }
        }

        final var northWest = new ChunkPos(minX, minZ);
        final var southEast = new ChunkPos(maxX, maxZ);
        final var player = source.getPlayer();
        if (player != null) {
            final var changed = ZoneEditor.stage(player, source.getLevel().dimension(), chunks, adding);
            return replyStaged(source, northWest, southEast, chunks.size(), changed, adding);
        }

        final var server = source.getServer();
        final var dimension = source.getLevel().dimension();
        final var saved = ResourceZones.chunks(server, dimension);
        final var changed = (int) chunks.stream().filter(chunk -> saved.contains(chunk) != adding).count();
        if (changed > 0) {
            ResourceZones.apply(server, dimension, adding ? chunks : Set.of(), adding ? Set.of() : chunks);
        }
        return replyApplied(source, northWest, southEast, chunks.size(), changed, adding);
    }

    private static int changeBiome(
        CommandSourceStack source,
        Holder.Reference<Biome> biome,
        int radiusChunks,
        ChunkPos start,
        boolean adding
    ) {
        final var server = source.getServer();
        final var level = source.getLevel();
        final var dimension = level.dimension();
        final var player = source.getPlayer();
        final var claimed = effectiveChunks(player, server, dimension);
        final var biomeName = biome.key().identifier().toString();

        final var result = BiomeFloodFill.fill(
            start,
            radiusChunks,
            BIOME_TILE_SIZE,
            MAX_RECTANGLE_CHUNKS,
            MAX_BIOME_VISITED_TILES,
            claimed,
            adding,
            BiomeSampler.matcher(level, biome)
        );

        final var chunks = result.chunks();
        if (chunks.isEmpty()) {
            final String message;
            if (result.hitVisitLimit()) {
                message = adding
                    ? "<yellow>Stopped after checking %d tiles from %s while crossing existing resource zones; move closer to an unclaimed edge</yellow>"
                        .formatted(MAX_BIOME_VISITED_TILES, describe(start))
                    : "<yellow>Stopped after checking %d tiles from %s without finding matching resource zone chunks</yellow>"
                        .formatted(MAX_BIOME_VISITED_TILES, describe(start));
            } else if (adding) {
                message = "<yellow>No unclaimed %s chunks found from %s within %d chunks</yellow>"
                    .formatted(biomeName, describe(start), radiusChunks);
            } else {
                message = "<yellow>No resource zone %s chunks found from %s within %d chunks</yellow>"
                    .formatted(biomeName, describe(start), radiusChunks);
            }
            return fail(source, TextParsers.parseAsTrusted(message));
        }

        final var limitNote = limitNote(result, adding);
        if (player != null) {
            final var changed = ZoneEditor.stage(player, dimension, chunks, adding);
            final var verb = adding ? "adding" : "removing";
            final var prep = adding ? "to" : "from";
            return succeed(
                source,
                TextParsers.parseAsTrusted(
                    "<green>Staged %s %d %s %s resource zones for %s (%d×%d tile snapping%s). Run /%s commit to save or /%s discard to cancel</green>"
                        .formatted(
                            verb,
                            changed,
                            changed == 1 ? "chunk" : "chunks",
                            prep,
                            biomeName,
                            BIOME_TILE_SIZE,
                            BIOME_TILE_SIZE,
                            limitNote,
                            NAME,
                            NAME
                        )
                )
            );
        }

        ResourceZones.apply(server, dimension, adding ? chunks : Set.of(), adding ? Set.of() : chunks);
        final var verb = adding ? "Added" : "Removed";
        final var prep = adding ? "to" : "from";
        return succeedAndBroadcast(
            source,
            TextParsers.parseAsTrusted(
                "<green>%s %d %s %s resource zones for %s (%d×%d tile snapping%s)</green>".formatted(
                    verb,
                    chunks.size(),
                    chunks.size() == 1 ? "chunk" : "chunks",
                    prep,
                    biomeName,
                    BIOME_TILE_SIZE,
                    BIOME_TILE_SIZE,
                    limitNote
                )
            )
        );
    }

    private static int removeZone(CommandSourceStack source, ChunkPos start) {
        final var server = source.getServer();
        final var dimension = source.getLevel().dimension();
        final var player = source.getPlayer();
        final var connected = ZoneShape.connected(effectiveChunks(player, server, dimension), start);
        if (connected.isEmpty()) {
            final var alreadyStaged = player != null && ResourceZones.contains(server, dimension, start);
            final var message = alreadyStaged
                ? "<yellow>Chunk %s is already staged to be removed</yellow>"
                : "<yellow>Chunk %s isn't in a resource zone</yellow>";
            return fail(source, TextParsers.parseAsTrusted(message.formatted(describe(start))));
        }

        if (player != null) {
            final var changed = ZoneEditor.stage(player, dimension, connected, false);
            return succeed(
                source,
                TextParsers.parseAsTrusted(
                    "<green>Staged removing %d %s from the zone at %s. Run /%s commit to save or /%s discard to cancel</green>"
                        .formatted(changed, changed == 1 ? "chunk" : "chunks", describe(start), NAME, NAME)
                )
            );
        }

        ResourceZones.apply(server, dimension, Set.of(), connected);
        return succeedAndBroadcast(
            source,
            TextParsers.parseAsTrusted(
                "<green>Removed %d %s from the zone at %s</green>".formatted(
                    connected.size(),
                    connected.size() == 1 ? "chunk" : "chunks",
                    describe(start)
                )
            )
        );
    }

    private static Set<ChunkPos> effectiveChunks(
        @Nullable ServerPlayer player,
        MinecraftServer server,
        ResourceKey<Level> dimension
    ) {
        final var saved = ResourceZones.chunks(server, dimension);
        if (player == null) {
            return saved;
        }
        final var edit = ZoneEditor.edit(player);
        if (edit.isEmpty()) {
            return saved;
        }
        final var pending = edit.get().in(dimension);
        if (pending.isEmpty()) {
            return saved;
        }

        final var effective = new HashSet<>(saved);
        pending.forEach((pos, added) -> {
            if (added) {
                effective.add(pos);
            } else {
                effective.remove(pos);
            }
        });
        return effective;
    }

    private static String limitNote(BiomeFloodFill.Result result, boolean adding) {
        if (result.hitChunkLimit()) {
            return adding
                ? "; hit %d chunk limit, move to an unclaimed area and run again to expand".formatted(MAX_RECTANGLE_CHUNKS)
                : "; hit %d chunk limit, run again to remove more".formatted(MAX_RECTANGLE_CHUNKS);
        }
        if (result.hitVisitLimit()) {
            return "; stopped after checking %d tiles".formatted(MAX_BIOME_VISITED_TILES);
        }
        return "";
    }

    private static int replyStaged(
        CommandSourceStack source,
        ChunkPos northWest,
        ChunkPos southEast,
        int total,
        int changed,
        boolean adding
    ) {
        final var single = total == 1;
        if (changed == 0) {
            final var message = single
                ? (adding
                    ? "<yellow>Chunk %s is already in a resource zone or staged to be added</yellow>"
                    : "<yellow>Chunk %s isn't in a resource zone or is already staged to be removed</yellow>")
                    .formatted(describe(northWest))
                : (adding
                    ? "<yellow>No chunks to add in %s to %s (all already in or staged for resource zones)</yellow>"
                    : "<yellow>No chunks to remove in %s to %s (none in resource zones, or already staged to be removed)</yellow>")
                    .formatted(describe(northWest), describe(southEast));
            return fail(source, TextParsers.parseAsTrusted(message));
        }

        final var verb = adding ? "adding" : "removing";
        final var prep = adding ? "to" : "from";
        final var body = single
            ? "Staged %s chunk %s %s resource zones".formatted(verb, describe(northWest), prep)
            : "Staged %s %d %s %s resource zones (%s to %s%s)".formatted(
                verb,
                changed,
                changed == 1 ? "chunk" : "chunks",
                prep,
                describe(northWest),
                describe(southEast),
                skippedNote(total - changed)
            );
        return succeed(
            source,
            TextParsers.parseAsTrusted(
                "<green>%s. Run /%s commit to save or /%s discard to cancel</green>".formatted(body, NAME, NAME)
            )
        );
    }

    private static int replyApplied(
        CommandSourceStack source,
        ChunkPos northWest,
        ChunkPos southEast,
        int total,
        int changed,
        boolean adding
    ) {
        final var single = total == 1;
        if (changed == 0) {
            final var message = single
                ? (adding
                    ? "<yellow>Chunk %s is already in a resource zone</yellow>"
                    : "<yellow>Chunk %s isn't in a resource zone</yellow>")
                    .formatted(describe(northWest))
                : (adding
                    ? "<yellow>No chunks to add in %s to %s (all already in resource zones)</yellow>"
                    : "<yellow>No chunks to remove in %s to %s (none in resource zones)</yellow>")
                    .formatted(describe(northWest), describe(southEast));
            return fail(source, TextParsers.parseAsTrusted(message));
        }

        final var verb = adding ? "Added" : "Removed";
        final var prep = adding ? "to" : "from";
        final var body = single
            ? "%s chunk %s %s resource zones".formatted(verb, describe(northWest), prep)
            : "%s %d %s %s resource zones (%s to %s%s)".formatted(
                verb,
                changed,
                changed == 1 ? "chunk" : "chunks",
                prep,
                describe(northWest),
                describe(southEast),
                skippedNote(total - changed)
            );
        return succeedAndBroadcast(source, TextParsers.parseAsTrusted("<green>%s</green>".formatted(body)));
    }

    private static String skippedNote(int skipped) {
        return skipped > 0 ? ", %d skipped".formatted(skipped) : "";
    }

    private static int describeEdit(CommandSourceStack source) throws CommandSyntaxException {
        final var edit = ZoneEditor.edit(source.getPlayerOrException());
        if (edit.isEmpty()) {
            return notEditing(source);
        }

        final var message = Component.literal("Editing resource zones: %s, %s".formatted(
            edit.get().mode().getSerializedName(),
            describe(edit.get())
        ));

        return succeed(source, message);
    }

    private static int startEdit(CommandSourceStack source, EditMode mode) throws CommandSyntaxException {
        ZoneEditor.start(source.getPlayerOrException(), mode);

        final var message = TextParsers.parseAsTrusted(mode == EditMode.ADD
            ? "<green>Adding chunks to resource zones</green>"
            : "<green>Removing chunks from resource zones</green>");

        return succeed(source, message);
    }

    private static int pauseEdit(CommandSourceStack source) throws CommandSyntaxException {
        if (ZoneEditor.pause(source.getPlayerOrException()).isEmpty()) {
            return notEditing(source);
        }

        final var message = TextParsers.parseAsTrusted("<green>Paused editing resource zones</green>");

        return succeed(source, message);
    }

    private static int commitEdit(CommandSourceStack source) throws CommandSyntaxException {
        final var edit = ZoneEditor.commit(source.getPlayerOrException());
        if (edit.isEmpty()) {
            return notEditing(source);
        }

        if (edit.get().pending().isEmpty()) {
            final var message = TextParsers.parseAsTrusted(
                "<green>Stopped editing resource zones, with nothing to commit</green>");
            return succeed(source, message);
        }

        final var message = TextParsers.parseAsTrusted(
            "<green>Committed changes to resource zones: %d added, %d removed</green>".formatted(
                edit.get().added(),
                edit.get().removed()
            )
        );

        return succeedAndBroadcast(source, message);
    }

    private static int discardEdit(CommandSourceStack source) throws CommandSyntaxException {
        final var edit = ZoneEditor.discard(source.getPlayerOrException());
        if (edit.isEmpty()) {
            return notEditing(source);
        }

        final var message = TextParsers.parseAsTrusted(
            "<green>Discarded changes to resource zones: %s</green>".formatted(describe(edit.get()))
        );

        return succeed(source, message);
    }

    private static int notEditing(CommandSourceStack source) {
        return fail(source, TextParsers.parseAsTrusted("<yellow>You're not editing resource zones</yellow>"));
    }

    private static int describeBorders(
        CommandSourceStack source,
        ResourceZonesConfig.BorderMessages messages
    ) throws CommandSyntaxException {
        final var settings = ZoneParticles.settings(source.getPlayerOrException());
        final var message = messages.status().format(Map.of(
            "state", Component.literal(settings.visible() ? "on" : "off"),
            "intensity", Component.literal(settings.intensity().getSerializedName()),
            "style", Component.literal(settings.style().getSerializedName())
        ));

        return succeed(source, message);
    }

    private static int describeParticles(
        CommandSourceStack source,
        ResourceZonesConfig.ParticleMessages messages
    ) throws CommandSyntaxException {
        final var settings = ZoneParticles.settings(source.getPlayerOrException());
        final var message = messages.settings().format(Map.of(
            "intensity", Component.literal(settings.intensity().getSerializedName()),
            "style", Component.literal(settings.style().getSerializedName())
        ));

        return succeed(source, message);
    }

    private static int changeParticles(
        CommandSourceStack source,
        UnaryOperator<ParticleSettings> update,
        Component message
    ) throws CommandSyntaxException {
        ZoneParticles.updateSettings(source.getPlayerOrException(), update);

        return succeed(source, message);
    }

    private static String describe(ZoneEdit edit) {
        return "%d to add, %d to remove".formatted(edit.added(), edit.removed());
    }

    private static String describe(ChunkPos pos) {
        return "[%d, %d]".formatted(pos.x(), pos.z());
    }
}
