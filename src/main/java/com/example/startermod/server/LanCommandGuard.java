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
    private static final Predicate<CommandSourceStack> ANY_PLAYER = source -> source.getPlayer() != null;
    private static final String PLAYER_NAME_PATTERN = "[A-Za-z0-9_]{1,16}";

    private LanCommandGuard() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        CommandNode<CommandSourceStack> root = dispatcher.getRoot();

        relaxPlayerCommandRoot(dispatcher, root, TP_COMMAND);
        relaxPlayerCommandRoot(dispatcher, root, TELEPORT_COMMAND);
    }

    @SubscribeEvent
    public static void onCommand(CommandEvent event) {
        ParseResults<CommandSourceStack> parseResults = event.getParseResults();
        ServerPlayer player = parseResults.getContext().getSource().getPlayer();

        if (player == null || isLanOwner(player) || isAllowedLimitedTeleport(parseResults, player)) {
            return;
        }

        event.setCanceled(true);
        parseResults.getContext().getSource().sendFailure(Component.literal("Only player-to-player /tp is allowed for non-host players."));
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

        String[] parts = command.split("\\s+");
        String root = parts[0].toLowerCase(Locale.ROOT);
        if (parts.length < 2 || parts.length > 3 || (!TP_COMMAND.equals(root) && !TELEPORT_COMMAND.equals(root))) {
            return false;
        }

        for (int i = 1; i < parts.length; i++) {
            if (!parts[i].matches(PLAYER_NAME_PATTERN)) {
                return false;
            }
        }

        return parts.length == 2 || parts[1].equalsIgnoreCase(player.getGameProfile().getName());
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
