package com.example.startermod.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import java.lang.reflect.Field;
import java.util.Locale;
import java.util.function.Predicate;

import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.example.startermod.StarterMod;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class LanCommandGuard {
    private static final String TP_COMMAND = "tp";
    private static final String TELEPORT_COMMAND = "teleport";
    private static final String EXECUTE_COMMAND = "execute";
    private static final Predicate<CommandSourceStack> ANY_PLAYER = source -> source.getPlayer() != null;
    private static final String PLAYER_NAME_PATTERN = "[A-Za-z0-9_]{1,16}";
    private static final String NUMBER_PATTERN = "-?(?:\\d+(?:\\.\\d*)?|\\.\\d+)";
    private static final String COORDINATE_PATTERN = "(?:[~^](?:" + NUMBER_PATTERN + ")?|" + NUMBER_PATTERN + ")";
    private static final String ROTATION_PATTERN = "(?:~(?:" + NUMBER_PATTERN + ")?|" + NUMBER_PATTERN + ")";
    private static final String DIMENSION_PATTERN = "[a-z0-9_.-]+:[a-z0-9_./-]+";

    private LanCommandGuard() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        CommandNode<CommandSourceStack> root = dispatcher.getRoot();

        relaxPlayerCommandRoot(dispatcher, root, TP_COMMAND);
        relaxPlayerCommandRoot(dispatcher, root, TELEPORT_COMMAND);
        relaxPlayerCommandRoot(dispatcher, root, EXECUTE_COMMAND);
    }

    @SubscribeEvent
    public static void onCommand(CommandEvent event) {
        ParseResults<CommandSourceStack> parseResults = event.getParseResults();
        ServerPlayer player = parseResults.getContext().getSource().getPlayer();

        if (player == null || isLanOwner(player) || isAllowedLimitedTeleport(parseResults, player)) {
            return;
        }

        event.setCanceled(true);
        parseResults.getContext().getSource().sendFailure(Component.literal("Non-host players can only teleport themselves to players or coordinates."));
    }

    @SubscribeEvent
    public static void onPlayerChangeGameMode(PlayerEvent.PlayerChangeGameModeEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || isLanOwner(player)) {
            return;
        }

        if (event.getNewGameMode() == GameType.CREATIVE || event.getNewGameMode() == GameType.SPECTATOR) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || isLanOwner(player)) {
            return;
        }

        GameType gameType = player.gameMode.getGameModeForPlayer();
        if (gameType == GameType.CREATIVE || gameType == GameType.SPECTATOR) {
            player.setGameMode(GameType.SURVIVAL);
        }
    }

    private static void relaxPlayerCommandRoot(
            CommandDispatcher<CommandSourceStack> dispatcher,
            CommandNode<CommandSourceStack> root,
            String name
    ) {
        CommandNode<CommandSourceStack> existing = root.getChild(name);
        if (existing instanceof LiteralCommandNode<CommandSourceStack> literal) {
            setRequirement(literal, ANY_PLAYER);
            StarterMod.LOGGER.debug("Relaxed root permission for /{}; execution remains guarded by {}.", name, StarterMod.MOD_ID);
            return;
        }

        dispatcher.register(net.minecraft.commands.Commands.literal(name).requires(ANY_PLAYER));
    }

    private static boolean isAllowedLimitedTeleport(ParseResults<CommandSourceStack> parseResults, ServerPlayer player) {
        String command = parseResults.getReader().getString().trim();
        if (command.startsWith("/")) {
            command = command.substring(1).trim();
        }

        if (command.isEmpty()) {
            return false;
        }

        String[] parts = command.split("\\s+");
        String root = parts[0].toLowerCase(Locale.ROOT);
        if (TP_COMMAND.equals(root) || TELEPORT_COMMAND.equals(root)) {
            return isAllowedTeleportCommand(parts, 0, player);
        }

        return EXECUTE_COMMAND.equals(root) && isAllowedExecuteTeleportCommand(parts, player);
    }

    private static boolean isAllowedExecuteTeleportCommand(String[] parts, ServerPlayer player) {
        if (parts.length < 8
                || !"in".equalsIgnoreCase(parts[1])
                || !parts[2].matches(DIMENSION_PATTERN)
                || !"run".equalsIgnoreCase(parts[3])) {
            return false;
        }

        String nestedRoot = parts[4].toLowerCase(Locale.ROOT);
        return (TP_COMMAND.equals(nestedRoot) || TELEPORT_COMMAND.equals(nestedRoot))
                && isAllowedTeleportCommand(parts, 4, player);
    }

    private static boolean isAllowedTeleportCommand(String[] parts, int rootIndex, ServerPlayer player) {
        int argumentStart = rootIndex + 1;
        int argumentCount = parts.length - argumentStart;

        return switch (argumentCount) {
            case 1 -> isPlayerTarget(parts[argumentStart]);
            case 2 -> isSelfTarget(parts[argumentStart], player) && isPlayerTarget(parts[argumentStart + 1]);
            case 3 -> areCoordinates(parts, argumentStart);
            case 4 -> isSelfTarget(parts[argumentStart], player) && areCoordinates(parts, argumentStart + 1);
            case 6 -> isSelfTarget(parts[argumentStart], player)
                    && areCoordinates(parts, argumentStart + 1)
                    && isRotation(parts[argumentStart + 4])
                    && isRotation(parts[argumentStart + 5]);
            default -> false;
        };
    }

    private static boolean areCoordinates(String[] parts, int start) {
        return isCoordinate(parts[start]) && isCoordinate(parts[start + 1]) && isCoordinate(parts[start + 2]);
    }

    private static boolean isCoordinate(String value) {
        return value.matches(COORDINATE_PATTERN);
    }

    private static boolean isRotation(String value) {
        return value.matches(ROTATION_PATTERN);
    }

    private static boolean isPlayerTarget(String value) {
        return "@s".equals(value) || value.matches(PLAYER_NAME_PATTERN);
    }

    private static boolean isSelfTarget(String value, ServerPlayer player) {
        return "@s".equals(value) || value.equalsIgnoreCase(player.getGameProfile().getName());
    }

    private static boolean isLanOwner(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        return server != null && server.isSingleplayerOwner(player.getGameProfile());
    }

    private static void setRequirement(CommandNode<CommandSourceStack> node, Predicate<CommandSourceStack> requirement) {
        try {
            Field field = CommandNode.class.getDeclaredField("requirement");
            field.setAccessible(true);
            field.set(node, requirement);
        } catch (ReflectiveOperationException exception) {
            StarterMod.LOGGER.error("Unable to relax /{} permission. Non-host /tp may remain unavailable.", node.getName(), exception);
        }
    }
}
