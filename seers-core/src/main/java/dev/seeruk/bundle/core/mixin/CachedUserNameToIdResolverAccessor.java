package dev.seeruk.bundle.core.mixin;

import net.minecraft.server.players.CachedUserNameToIdResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/**
 * Gives access to the server's cache of players' profiles by username, which Vanilla only reads
 * through a lookup that asks Mojang for usernames it hasn't seen.
 */
@Mixin(CachedUserNameToIdResolver.class)
public interface CachedUserNameToIdResolverAccessor {
    /**
     * The cached profiles, by lower case username. Each is a {@link GameProfileInfoAccessor}.
     */
    @Accessor("profilesByName")
    Map<String, ?> getProfilesByName();
}
