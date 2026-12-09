package dev.seeruk.bundle.core.mixin;

import net.minecraft.server.players.NameAndId;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Gives access to a profile in the server's cache of players' profiles, as Vanilla keeps the
 * type to itself.
 */
@Mixin(targets = "net.minecraft.server.players.CachedUserNameToIdResolver$GameProfileInfo")
public interface GameProfileInfoAccessor {
    @Accessor("nameAndId")
    NameAndId getNameAndId();
}
