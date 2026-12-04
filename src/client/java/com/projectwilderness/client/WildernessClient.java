package com.projectwilderness.client;

import com.projectwilderness.client.particle.FallingLeafParticle;
import com.projectwilderness.registry.ModBlocks;
import com.projectwilderness.registry.ModParticles;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.Block;

public class WildernessClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        for (Block b : ModBlocks.CUTOUT) {
            BlockRenderLayerMap.INSTANCE.putBlock(b, RenderType.cutout());
        }
        for (Block b : ModBlocks.CUTOUT_MIPPED) {
            BlockRenderLayerMap.INSTANCE.putBlock(b, RenderType.cutoutMipped());
        }
        com.projectwilderness.client.dev.AutoScreenshot.register();
        ParticleFactoryRegistry pf = ParticleFactoryRegistry.getInstance();
        pf.register(ModParticles.LEAF_OAK, s -> new FallingLeafParticle.Provider(s, 0x8A7A2E, false));
        pf.register(ModParticles.LEAF_BIRCH, s -> new FallingLeafParticle.Provider(s, 0xC8B848, false));
        pf.register(ModParticles.LEAF_MAPLE, s -> new FallingLeafParticle.Provider(s, 0xC0602A, false));
        pf.register(ModParticles.NEEDLE, s -> new FallingLeafParticle.Provider(s, 0x8C6238, true));
        pf.register(ModParticles.WOOD_CHIP, s -> new FallingLeafParticle.Provider(s, 0xB08860, true));
    }
}
