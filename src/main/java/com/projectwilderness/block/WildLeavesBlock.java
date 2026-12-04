package com.projectwilderness.block;

import com.projectwilderness.WildernessMod;
import com.projectwilderness.registry.ModParticles;
import com.projectwilderness.tree.TreeSpecies;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Foliage block rendered as several overlapping leaf-cluster planes that spill past the block
 * boundary, so canopies read as soft volumes rather than cubes. Extends vanilla leaves so decay,
 * persistence, shears and fire behaviour all work as players expect.
 */
public class WildLeavesBlock extends LeavesBlock {
    private final TreeSpecies species;

    public WildLeavesBlock(TreeSpecies species, Properties properties) {
        super(properties);
        this.species = species;
    }

    public TreeSpecies species() {
        return species;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        super.animateTick(state, level, pos, random);
        double chance = WildernessMod.CONFIG.leafParticleChance();
        if (level.isRaining()) {
            chance *= 2.5;
        }
        if (random.nextDouble() >= chance) {
            return;
        }
        BlockPos below = pos.below();
        BlockState belowState = level.getBlockState(below);
        if (belowState.isFaceSturdy(level, below, Direction.UP) || belowState.getBlock() instanceof LeavesBlock) {
            return;
        }
        SimpleParticleType type = switch (species) {
            case BIRCH -> ModParticles.LEAF_BIRCH;
            case MAPLE -> ModParticles.LEAF_MAPLE;
            case OAK -> ModParticles.LEAF_OAK;
            default -> ModParticles.NEEDLE;
        };
        level.addParticle(type, pos.getX() + random.nextDouble(), pos.getY() - 0.05, pos.getZ() + random.nextDouble(), 0, 0, 0);
    }
}
