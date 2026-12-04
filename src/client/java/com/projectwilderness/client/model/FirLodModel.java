package com.projectwilderness.client.model;

import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * One fir slice with all four LODs baked. When a chunk section is meshed, the LOD is chosen from the
 * camera's distance to that section ({@link FirLodTracker}); the tracker re-meshes sections when
 * the camera moves them into another distance band. Without the Fabric renderer path (vanilla
 * getQuads callers such as entity rendering) LOD1 is used.
 */
public class FirLodModel implements BakedModel {
    private final BakedModel[] lods;
    private final FirLodTracker.Kind kind;

    public FirLodModel(BakedModel[] lods, FirLodTracker.Kind kind) {
        this.lods = lods;
        this.kind = kind;
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter blockView, BlockState state, BlockPos pos, Supplier<RandomSource> randomSupplier,
                               RenderContext context) {
        int lod = FirLodTracker.lodForBlock(pos, kind);
        context.bakedModelConsumer().accept(lods[Math.min(lod, lods.length - 1)], state);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
        return lods[Math.min(1, lods.length - 1)].getQuads(state, side, random);
    }

    @Override
    public boolean useAmbientOcclusion() {
        return false;
    }

    @Override
    public boolean isGui3d() {
        return false;
    }

    @Override
    public boolean usesBlockLight() {
        return true;
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return lods[0].getParticleIcon();
    }

    @Override
    public ItemTransforms getTransforms() {
        return ItemTransforms.NO_TRANSFORMS;
    }

    @Override
    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY;
    }
}
