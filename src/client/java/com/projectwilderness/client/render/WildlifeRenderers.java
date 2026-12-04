package com.projectwilderness.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.projectwilderness.WildernessMod;
import com.projectwilderness.client.model.BearModel;
import com.projectwilderness.client.model.DeerModel;
import com.projectwilderness.entity.BearEntity;
import com.projectwilderness.entity.DeerEntity;
import com.projectwilderness.registry.ModEntities;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class WildlifeRenderers {
    private WildlifeRenderers() {
    }

    public static final ModelLayerLocation DEER_LAYER = new ModelLayerLocation(WildernessMod.id("deer"), "main");
    public static final ModelLayerLocation BEAR_LAYER = new ModelLayerLocation(WildernessMod.id("bear"), "main");

    public static void register() {
        EntityModelLayerRegistry.registerModelLayer(DEER_LAYER, DeerModel::createBodyLayer);
        EntityModelLayerRegistry.registerModelLayer(BEAR_LAYER, BearModel::createBodyLayer);
        EntityRendererRegistry.register(ModEntities.DEER, DeerRenderer::new);
        EntityRendererRegistry.register(ModEntities.BEAR, BearRenderer::new);
    }

    static class DeerRenderer extends MobRenderer<DeerEntity, DeerModel> {
        private static final ResourceLocation TEX = WildernessMod.id("textures/entity/deer.png");

        DeerRenderer(EntityRendererProvider.Context ctx) {
            super(ctx, new DeerModel(ctx.bakeLayer(DEER_LAYER)), 0.6f);
        }

        @Override
        public ResourceLocation getTextureLocation(DeerEntity entity) {
            return TEX;
        }

        @Override
        protected void scale(DeerEntity entity, PoseStack pose, float partialTick) {
            float s = entity.isBaby() ? 0.55f : (entity.isStag() ? 1.12f : 1.0f);
            pose.scale(s, s, s);
        }
    }

    static class BearRenderer extends MobRenderer<BearEntity, BearModel> {
        private static final ResourceLocation TEX = WildernessMod.id("textures/entity/bear.png");

        BearRenderer(EntityRendererProvider.Context ctx) {
            super(ctx, new BearModel(ctx.bakeLayer(BEAR_LAYER)), 1.0f);
        }

        @Override
        public ResourceLocation getTextureLocation(BearEntity entity) {
            return TEX;
        }

        @Override
        protected void scale(BearEntity entity, PoseStack pose, float partialTick) {
            pose.scale(1.15f, 1.15f, 1.15f);
        }
    }
}
