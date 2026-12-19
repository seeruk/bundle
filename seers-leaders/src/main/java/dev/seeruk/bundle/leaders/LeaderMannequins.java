package dev.seeruk.bundle.leaders;

import dev.seeruk.bundle.core.names.PlayerNames;
import dev.seeruk.bundle.leaders.Leaderboard.Standing;
import dev.seeruk.bundle.leaders.LeadersConfig.Category;
import dev.seeruk.bundle.leaders.mixin.MannequinInvoker;
import dev.seeruk.bundle.text.TextTemplate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static dev.seeruk.bundle.leaders.SeersLeaders.LOGGER;

/**
 * Mannequins that show who's sitting in a {@link Seat}, with their skin, name, and total. Each one
 * only remembers its seat.
 */
public final class LeaderMannequins {
    private static final AttachmentType<Seat> SEAT = AttachmentRegistry.createPersistent(
        SeersLeaders.id("leader_mannequin"),
        Seat.CODEC
    );

    // How many ticks apart a player's uses of leader mannequins must be to count as separate
    // clicks. Vanilla repeats a use every 4 ticks while the use key's held.
    static final int HELD_USE_TICKS = 10;

    // The server tick each player last used a leader mannequin on, which isn't saved, as it's only
    // needed for a moment
    private static final AttachmentType<Integer> LAST_USE = AttachmentRegistry.create(
        SeersLeaders.id("last_leader_mannequin_use")
    );

    // How long a click is remembered for if it's never forgotten, in case a player's client doesn't
    // say when its ticks end. Their item uses would be refused for good otherwise.
    private static final int MAX_CLICK_TICKS = 40;

    // The server tick that a player's current click used a leader mannequin, if it has. It isn't
    // saved, as clicks are short.
    private static final AttachmentType<Integer> CLICKED = AttachmentRegistry.create(
        SeersLeaders.id("clicked_leader_mannequin")
    );

    // Leader mannequins that are loaded, by UUID. Concurrent, as it's shared across levels.
    private static final Map<UUID, Mannequin> LOADED = new ConcurrentHashMap<>();

    // Categories seats name that aren't in the config, so each is only warned about once
    private static final Set<String> UNKNOWN = ConcurrentHashMap.newKeySet();

    private LeaderMannequins() {}

    // Only here to make sure the class (and its attachments) is registered on mod initialization.
    public static void init() {}

    /**
     * Places a mannequin showing the seat on the block the player is looking at, facing them.
     */
    public static PlaceResult place(ServerPlayer player, LeadersConfig config, Seat seat) {
        if (config.category(seat.category()).isEmpty()) {
            return new PlaceResult.UnknownCategory(seat.category());
        }

        if (!(player.pick(player.blockInteractionRange(), 1, false) instanceof BlockHitResult hit)
            || hit.getType() == HitResult.Type.MISS) {
            return new PlaceResult.NoBlockInSight();
        }

        final var level = player.level();
        final var block = hit.getBlockPos();
        final var shape = level.getBlockState(block).getCollisionShape(level, block);
        final var x = block.getX() + 0.5;
        final var y = block.getY() + (shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y));
        final var z = block.getZ() + 0.5;

        if (!level.noCollision(EntityTypes.MANNEQUIN.getSpawnAABB(x, y, z))) {
            return new PlaceResult.Obstructed();
        }

        final var mannequin = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.COMMAND);
        if (mannequin == null) {
            return new PlaceResult.Obstructed(); // Only if mannequins are disabled in the world
        }

        mannequin.snapTo(x, y, z);
        turnTowards(mannequin, player);
        mannequin.setPermanentlyInvulnerable(true);
        ((MannequinInvoker) mannequin).invokeSetImmovable(true);
        mannequin.setAttached(SEAT, seat);
        show(mannequin, seat, config);

        level.addFreshEntity(mannequin);
        return new PlaceResult.Placed(mannequin, seat);
    }

    /**
     * Removes the leader mannequin the player is looking at.
     */
    public static RemoveResult remove(ServerPlayer player) {
        final var lookedAt = lookedAt(player);
        if (lookedAt.isEmpty()) {
            return new RemoveResult.NotLookingAtLeaderMannequin();
        }

        final var mannequin = lookedAt.get();
        final var seat = mannequin.getAttached(SEAT);
        mannequin.discard();
        return new RemoveResult.Removed(seat);
    }

    /**
     * Changes the seat shown by the leader mannequin the player is looking at, keeping where it
     * stands and which way it faces.
     */
    public static SetResult set(ServerPlayer player, LeadersConfig config, Seat seat) {
        if (config.category(seat.category()).isEmpty()) {
            return new SetResult.UnknownCategory(seat.category());
        }

        final var lookedAt = lookedAt(player);
        if (lookedAt.isEmpty()) {
            return new SetResult.NotLookingAtLeaderMannequin();
        }

        final var mannequin = lookedAt.get();
        final var before = mannequin.getAttached(SEAT);
        mannequin.setAttached(SEAT, seat);
        show(mannequin, seat, config);
        return new SetResult.Set(before, seat);
    }

    /**
     * Turns the leader mannequin the player is looking at to face them.
     */
    public static FaceResult face(ServerPlayer player) {
        final var lookedAt = lookedAt(player);
        if (lookedAt.isEmpty()) {
            return new FaceResult.NotLookingAtLeaderMannequin();
        }

        final var mannequin = lookedAt.get();
        turnTowards(mannequin, player);
        return new FaceResult.Turned(mannequin.getAttached(SEAT));
    }

    /**
     * Whether the player's use of a leader mannequin now carries on from their last one, i.e.
     * they're holding the use key, rather than clicking again.
     */
    public static boolean isHeldUse(ServerPlayer player) {
        final var last = player.getAttached(LAST_USE);
        return last != null && player.level().getServer().getTickCount() - last < HELD_USE_TICKS;
    }

    /**
     * Records that the player's used a leader mannequin now (see {@link #isHeldUse}).
     */
    public static void recordUse(ServerPlayer player) {
        player.setAttached(LAST_USE, player.level().getServer().getTickCount());
    }

    /**
     * Remembers that the player's current click used a leader mannequin, with either hand.
     */
    public static void rememberClick(ServerPlayer player) {
        player.setAttached(CLICKED, player.level().getServer().getTickCount());
    }

    /**
     * Forgets whether the player's click used a leader mannequin.
     */
    public static void forgetClick(ServerPlayer player) {
        player.removeAttached(CLICKED);
    }

    /**
     * Whether the player's current click has used a leader mannequin.
     */
    public static boolean clickUsedLeaderMannequin(ServerPlayer player) {
        final var clickedAt = player.getAttached(CLICKED);
        return clickedAt != null && player.level().getServer().getTickCount() - clickedAt <= MAX_CLICK_TICKS;
    }

    /**
     * The seat a mannequin shows, if it's a leader mannequin.
     */
    public static Optional<Seat> seat(Entity entity) {
        return Optional.ofNullable(entity.getAttached(SEAT));
    }

    /**
     * If the entity's a leader mannequin, keeps it up to date with who's in its seat, from now on.
     */
    public static void track(Entity entity, LeadersConfig config) {
        if (entity instanceof Mannequin mannequin && mannequin.hasAttached(SEAT)) {
            LOADED.put(mannequin.getUUID(), mannequin);
            show(mannequin, mannequin.getAttached(SEAT), config);
        }
    }

    /**
     * Stops keeping the entity up to date, e.g. as it's unloaded.
     */
    public static void untrack(Entity entity) {
        LOADED.remove(entity.getUUID());
    }

    /**
     * Brings every loaded leader mannequin up to date with who's in its seat.
     */
    public static void showAll(LeadersConfig config) {
        LOADED.values().forEach(mannequin -> show(mannequin, mannequin.getAttached(SEAT), config));
    }

    public static void clear() {
        LOADED.clear();
        UNKNOWN.clear();
    }

    // The leader mannequin the player is looking at, if there's one within reach
    private static Optional<Mannequin> lookedAt(ServerPlayer player) {
        final var hit = ProjectileUtil.getHitResultOnViewVector(
            player,
            entity -> entity instanceof Mannequin && entity.hasAttached(SEAT),
            player.entityInteractionRange()
        );
        if (!(hit instanceof EntityHitResult entityHit)) {
            return Optional.empty();
        }
        return Optional.of((Mannequin) entityHit.getEntity());
    }

    // Turns the mannequin back towards the player, snapped to the nearest 45°
    private static void turnTowards(Mannequin mannequin, ServerPlayer player) {
        final var yaw = Mth.wrapDegrees(Math.round((player.getYRot() + 180) / 45) * 45f);
        mannequin.snapTo(mannequin.getX(), mannequin.getY(), mannequin.getZ(), yaw, 0);
        mannequin.setYBodyRot(yaw);
        mannequin.setYHeadRot(yaw);
    }

    private static void show(Mannequin mannequin, Seat seat, LeadersConfig config) {
        final var category = config.category(seat.category());
        if (category.isEmpty()) {
            if (UNKNOWN.add(seat.category())) {
                LOGGER.warn(
                    "A leader mannequin shows category '{}', which isn't in the config, so it's left as it is",
                    seat.category()
                );
            }
            return;
        }

        final var standing = Leaders.standing(seat);
        final var previous = previousIfEmpty(mannequin.level().getServer(), seat, category.get(), standing);
        showText(mannequin, seat, category.get(), standing, previous);
        showLook(mannequin, category.get(), standing.or(() -> previous));
    }

    // Who held the seat when its category's last period ended, if nobody holds it now and the
    // category has a `previousDescription`
    private static Optional<Standing> previousIfEmpty(
        MinecraftServer server,
        Seat seat,
        Category category,
        Optional<Standing> standing
    ) {
        if (standing.isPresent() || category.previousDescription().isEmpty()) {
            return Optional.empty();
        }
        return Leaders.previous(server, seat);
    }

    // Its name and description, for whoever's in the seat, or for an empty seat, naming
    // `previous`'s player if there is one
    private static void showText(
        Mannequin mannequin,
        Seat seat,
        Category category,
        Optional<Standing> standing,
        Optional<Standing> previous
    ) {
        final TextTemplate name;
        final TextTemplate description;
        if (standing.isPresent()) {
            name = category.name();
            description = category.description();
        } else {
            name = category.emptyName();
            description = previous.isPresent() ? category.previousDescription().get() : category.emptyDescription();
        }

        final var values = values(mannequin, seat, category, standing.or(() -> previous));
        mannequin.setCustomName(name.format(values));
        mannequin.setCustomNameVisible(true);
        ((MannequinInvoker) mannequin).invokeSetDescription(description.format(values));
    }

    // Its skin and held item, for whoever it shows, or the default skin if it shows nobody. Each is
    // only changed when it's different, so a skin isn't looked up again on every refresh.
    private static void showLook(Mannequin mannequin, Category category, Optional<Standing> shown) {
        final var profile = shown
            .map(found -> ResolvableProfile.createUnresolved(found.player()))
            .orElse(Mannequin.DEFAULT_PROFILE);
        if (!profile.partialProfile().id().equals(mannequin.getProfile().partialProfile().id())) {
            mannequin.setComponent(DataComponents.PROFILE, profile);
        }

        final var item = category.item().map(ItemStack::new).orElse(ItemStack.EMPTY);
        if (!mannequin.getMainHandItem().is(item.getItem())) {
            mannequin.setItemSlot(EquipmentSlot.MAINHAND, item);
        }
    }

    private static Map<String, Component> values(
        Mannequin mannequin,
        Seat seat,
        Category category,
        Optional<Standing> standing
    ) {
        final var values = new HashMap<String, Component>();
        values.put("rank", Component.literal(String.valueOf(seat.rank())));
        values.put("category", category.displayTitle());
        standing.ifPresent(found -> {
            values.put("player", PlayerNames.displayName(mannequin.level().getServer(), found.player()));
            values.put("value", Component.literal(category.unit().format(found.value())));
        });
        return values;
    }
}
