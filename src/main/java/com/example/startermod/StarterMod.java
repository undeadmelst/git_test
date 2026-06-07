package com.example.startermod;

import com.mojang.logging.LogUtils;
import com.example.startermod.server.LanCommandGuard;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(StarterMod.MOD_ID)
public class StarterMod {
    public static final String MOD_ID = "startermod";
    public static final Logger LOGGER = LogUtils.getLogger();

    public StarterMod(IEventBus modEventBus) {
        modEventBus.addListener(this::commonSetup);
        NeoForge.EVENT_BUS.register(LanCommandGuard.class);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("Starter Mod initialized.");
    }
}
