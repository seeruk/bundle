package dev.seeruk.bundle.core.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Gives access to the server a scoreboard belongs to, as Vanilla keeps it to itself.
 */
@Mixin(ServerScoreboard.class)
public interface ServerScoreboardAccessor {
    @Accessor("server")
    MinecraftServer getServer();
}
