package com.projectwilderness.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.projectwilderness.entity.FallingTreeEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LightLayer;

/** Renders every block of a felled tree rotated about the hinge at the cut. */
public class FallingTreeRenderer extends EntityRenderer<FallingTreeEntity> {
    private final BlockRenderDispatcher blocks;

    public FallingTreeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.blocks = ctx.getBlockRenderDispatcher();
        this.shadowRadius = 0;
    }

    @Override
    public boolean shouldRender(FallingTreeEntity entity, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(FallingTreeEntity tree, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        var parts = tree.parts();
        if (parts.isEmpty()) {
            return;
        }
        Direction fall = tree.fallDirection();
        float angle = tree.angle(partialTick);
        BlockPos hinge = tree.hinge();
        var level = Minecraft.getInstance().level;
        int sky = level == null ? 15 : level.getBrightness(LightLayer.SKY, hinge.above());
        int packed = (sky << 20) | (Math.max(0, light & 0xFFFF));
        pose.pushPose();
        // entity origin is the hinge block centre at its base; pivot about the edge facing the fall direction
        pose.translate(fall.getStepX() * 0.5, 0, fall.getStepZ() * 0.5);
        switch (fall) {
            case NORTH -> pose.mulPose(Axis.XN.rotation(angle));
            case SOUTH -> pose.mulPose(Axis.XP.rotation(angle));
            case EAST -> pose.mulPose(Axis.ZN.rotation(angle));
            case WEST -> pose.mulPose(Axis.ZP.rotation(angle));
            default -> {
            }
        }
        pose.translate(-fall.getStepX() * 0.5 - 0.5, 0, -fall.getStepZ() * 0.5 - 0.5);
        for (FallingTreeEntity.Part p : parts) {
            pose.pushPose();
            pose.translate(p.rel().getX(), p.rel().getY(), p.rel().getZ());
            blocks.renderSingleBlock(p.state(), pose, buffers, packed, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        pose.popPose();
        super.render(tree, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(FallingTreeEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
