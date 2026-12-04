package com.projectwilderness.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Small ground plants (ferns, bushes, mushrooms, sorrel, dry branches...). Uses a configurable
 * selection box and random XZ offset so ground cover never lines up on the block grid.
 */
public class ForestPlantBlock extends BushBlock {
    public static final MapCodec<ForestPlantBlock> CODEC = simpleCodec(p -> new ForestPlantBlock(p, 12));

    private final VoxelShape shape;

    public ForestPlantBlock(Properties properties, int height) {
        super(properties);
        this.shape = box(2, 0, 2, 14, height, 14);
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        Vec3 off = state.getOffset(level, pos);
        return shape.move(off.x, off.y, off.z);
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.LOGS) || state.getBlock() instanceof ForestFloorBlock
                || state.is(net.minecraft.world.level.block.Blocks.MOSS_BLOCK) || state.is(BlockTags.BASE_STONE_OVERWORLD);
    }
}
