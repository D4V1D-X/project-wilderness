package com.projectwilderness.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.projectwilderness.client.audio.AmbientSoundManager;
import com.projectwilderness.client.hud.ClientSurvival;
import com.projectwilderness.client.hud.SurvivalHud;
import com.projectwilderness.client.particle.FallingLeafParticle;
import com.projectwilderness.client.render.FallingTreeRenderer;
import com.projectwilderness.client.render.WildlifeRenderers;
import com.projectwilderness.client.screen.WildernessSettingsScreen;
import com.projectwilderness.registry.ModBlocks;
import com.projectwilderness.registry.ModEntities;
import com.projectwilderness.registry.ModParticles;
import com.projectwilderness.survival.SurvivalPayloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class WildernessClient implements ClientModInitializer {
    private static KeyMapping settingsKey;
    private static int drinkCooldown;

    @Override
    public void onInitializeClient() {
        for (Block b : ModBlocks.CUTOUT) {
            BlockRenderLayerMap.INSTANCE.putBlock(b, RenderType.cutout());
        }
        for (Block b : ModBlocks.CUTOUT_MIPPED) {
            BlockRenderLayerMap.INSTANCE.putBlock(b, RenderType.cutoutMipped());
        }
        com.projectwilderness.client.dev.AutoScreenshot.register();
        EntityRendererRegistry.register(ModEntities.FALLING_TREE, FallingTreeRenderer::new);
        WildlifeRenderers.register();
        com.projectwilderness.client.model.FirModelPlugin.register();
        com.projectwilderness.client.model.FirLodTracker.register();

        ParticleFactoryRegistry pf = ParticleFactoryRegistry.getInstance();
        pf.register(ModParticles.LEAF_OAK, s -> new FallingLeafParticle.Provider(s, 0x8A7A2E, false));
        pf.register(ModParticles.LEAF_BIRCH, s -> new FallingLeafParticle.Provider(s, 0xC8B848, false));
        pf.register(ModParticles.LEAF_MAPLE, s -> new FallingLeafParticle.Provider(s, 0xC0602A, false));
        pf.register(ModParticles.NEEDLE, s -> new FallingLeafParticle.Provider(s, 0x8C6238, true));
        pf.register(ModParticles.WOOD_CHIP, s -> new FallingLeafParticle.Provider(s, 0xB08860, true));

        AmbientSoundManager.register();
        SurvivalHud.register();
        ClientPlayNetworking.registerGlobalReceiver(SurvivalPayloads.Sync.TYPE, (payload, ctx) -> {
            ClientSurvival.thirst = payload.thirst();
            ClientSurvival.bodyTemp = payload.bodyTemp();
            ClientSurvival.fatigue = payload.fatigue();
            ClientSurvival.bleeding = payload.bleeding();
            ClientSurvival.ambient = payload.ambient();
            ClientSurvival.received = true;
        });

        settingsKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.wilderness.settings", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_O, "key.categories.wilderness"));
        ClientTickEvents.END_CLIENT_TICK.register(WildernessClient::tick);
    }

    private static void tick(Minecraft mc) {
        while (settingsKey.consumeClick()) {
            mc.setScreen(new WildernessSettingsScreen(mc.screen));
        }
        if (drinkCooldown > 0) {
            drinkCooldown--;
        }
        // drink from water: use key with an empty hand while looking at water
        if (mc.player != null && mc.screen == null && drinkCooldown == 0 && mc.options.keyUse.isDown()
                && mc.player.getMainHandItem().isEmpty()) {
            Vec3 eye = mc.player.getEyePosition();
            Vec3 end = eye.add(mc.player.getLookAngle().scale(4.5));
            BlockHitResult hit = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.SOURCE_ONLY, mc.player));
            if (hit.getType() == HitResult.Type.BLOCK && mc.level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) {
                ClientPlayNetworking.send(new SurvivalPayloads.Drink());
                mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                drinkCooldown = 16;
            }
        }
    }
}
