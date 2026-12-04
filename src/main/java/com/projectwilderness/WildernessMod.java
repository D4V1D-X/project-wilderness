package com.projectwilderness;

import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class WildernessMod implements ModInitializer {
    public static final String MOD_ID = "wilderness";
    public static final Logger LOGGER = LoggerFactory.getLogger("Project Wilderness");

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        LOGGER.info("Project Wilderness initializing");
    }
}
