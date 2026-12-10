package dev.seeruk.bundle.core.testing;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ExecutionCommandSource;
import net.minecraft.commands.ParseContext;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;

/**
 * A utility for running commands as a player in GameTests, so command tests don't each need their
 * own copy of the dispatcher boilerplate.
 */
public final class TestCommands {
    private TestCommands() {}

    /**
     * Runs the given command (without a leading {@code /}) as the player, with feedback suppressed
     * so it doesn't clutter the test logs.
     *
     * @return The command's result, i.e. what its executor returned.
     */
    public static int execute(GameTestHelper helper, ServerPlayer player, String command) throws CommandSyntaxException {
        final var source = player.createCommandSourceStack().withSuppressedOutput();
        return run(helper.getLevel().getServer(), command, source);
    }

    /**
     * Like {@link #execute}, but as the given player with admin (game master) permissions.
     */
    public static int executeAsAdmin(GameTestHelper helper, ServerPlayer player, String command) throws CommandSyntaxException {
        final var source = adminSource(player).withSuppressedOutput();
        return run(helper.getLevel().getServer(), command, source);
    }

    /**
     * The given player's command source with admin (game master) permissions.
     */
    public static CommandSourceStack adminSource(ServerPlayer player) {
        return player.createCommandSourceStack().withPermission(LevelBasedPermissionSet.GAMEMASTER);
    }

    /**
     * A dispatcher with every command a GameTest server has, registered the way the server
     * registers them, so mods' commands are included. Vanilla doesn't keep its own once it has
     * built the trees it parses and suggests commands with. Its {@code execute(String, source)}
     * runs commands through the server, as some arguments (e.g. messages) can only be parsed by
     * the server.
     */
    public static CommandDispatcher<CommandSourceStack> dispatcher(MinecraftServer server) {
        final var dispatcher = new ServerDispatcher(server);
        final var context = CommandBuildContext.simple(server.getWorldData().enabledFeatures());
        // GameTest servers register commands as dedicated, though they don't say they're dedicated
        Commands.registerVanillaCommands(dispatcher, Commands.CommandSelection.DEDICATED, context);
        return dispatcher;
    }

    // Parses the command with the server's commands and runs it, throwing if it can't be parsed
    // (e.g. the source isn't allowed to use it) or it fails
    private static int run(MinecraftServer server, String command, CommandSourceStack source) throws CommandSyntaxException {
        final var parsed = server.getCommands().parseBox().parse(command, ParseContext.of(source));
        return parsed.unpack().executeAll(source, ExecutionCommandSource.resultConsumer());
    }

    // A dispatcher whose commands are run by the server
    private static final class ServerDispatcher extends CommandDispatcher<CommandSourceStack> {
        private final MinecraftServer server;

        private ServerDispatcher(MinecraftServer server) {
            this.server = server;
        }

        @Override
        public int execute(String input, CommandSourceStack source) throws CommandSyntaxException {
            return run(server, input, source);
        }
    }
}
