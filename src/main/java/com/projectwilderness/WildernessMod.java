package com.projectwilderness;

import com.projectwilderness.config.WildernessConfig;
import com.projectwilderness.registry.ModBlocks;
import com.projectwilderness.registry.ModCreativeTab;
import com.projectwilderness.registry.ModParticles;
import com.projectwilderness.worldgen.ModWorldgen;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class WildernessMod implements ModInitializer {
    public static final String MOD_ID = "wilderness";
    public static final Logger LOGGER = LoggerFactory.getLogger("Project Wilderness");
    public static WildernessConfig CONFIG = new WildernessConfig();

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        CONFIG = WildernessConfig.load();
        ModBlocks.init();
        ModParticles.init();
        ModCreativeTab.init();
        ModWorldgen.init();
        com.projectwilderness.dev.SmokeTest.register();
        LOGGER.info("Project Wilderness initialized");
    }
}
