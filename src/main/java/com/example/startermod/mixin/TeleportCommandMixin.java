package com.example.startermod.mixin;

import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.commands.TeleportCommand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TeleportCommand.class)
public class TeleportCommandMixin {
    @Redirect(
            method = "register(Lcom/mojang/brigadier/CommandDispatcher;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/brigadier/builder/LiteralArgumentBuilder;requires(Ljava/util/function/Predicate;)Lcom/mojang/brigadier/builder/ArgumentBuilder;"
            )
    )
    private static ArgumentBuilder<CommandSourceStack, ?> startermod$allowTeleportParsing(
            LiteralArgumentBuilder<CommandSourceStack> builder,
            Predicate<CommandSourceStack> original
    ) {
        return builder.requires(source -> source.getPlayer() != null);
    }
}
