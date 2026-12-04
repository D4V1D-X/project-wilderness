package com.projectwilderness.worldgen;

import com.mojang.serialization.Codec;
import com.projectwilderness.WildernessMod;
import com.projectwilderness.registry.ModBlocks;
import com.projectwilderness.tree.TreeGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Fallen trunks and half-buried, moss-covered boulders. */
public class ForestDebrisFeature extends Feature<NoneFeatureConfiguration> {
    public ForestDebrisFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource random = ctx.random();
        BlockPos origin = ctx.origin();
        int cx = origin.getX() >> 4 << 4;
        int cz = origin.getZ() >> 4 << 4;
        ForestProfile p = ForestTreesFeature.profileAt(level, cx + 8, cz + 8);
        if (p == null) {
            return false;
        }
        BoundingBox box = ForestTreesFeature.writableBox(level, origin);
        double mult = WildernessMod.CONFIG.groundCoverDensity;
        boolean any = false;

        double logs = p.fallenLogsPerChunk() * mult;
        while (logs > 0) {
            if (random.nextDouble() < logs) {
                int x = cx + random.nextInt(16), z = cz + random.nextInt(16);
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                BlockPos base = new BlockPos(x, y, z);
                if (level.getBlockState(base.below()).is(BlockTags.DIRT) || level.getBlockState(base.below()).getBlock() instanceof com.projectwilderness.block.ForestFloorBlock) {
                    var sp = p.pick(random, random.nextDouble());
                    any |= TreeGenerator.place(level, base, sp, random, 1, TreeGenerator.Form.FALLEN, box) > 0;
                }
            }
            logs -= 1;
        }

        double rocks = p.bouldersPerChunk() * mult;
        while (rocks > 0) {
            if (random.nextDouble() < rocks) {
                int x = cx + random.nextInt(16), z = cz + random.nextInt(16);
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                any |= boulder(level, new BlockPos(x, y, z), random, box);
            }
            rocks -= 1;
        }
        return any;
    }

    private static boolean boulder(WorldGenLevel level, BlockPos center, RandomSource random, BoundingBox box) {
        BlockState below = level.getBlockState(center.below());
        if (!below.is(BlockTags.DIRT) && !below.is(BlockTags.BASE_STONE_OVERWORLD) && !(below.getBlock() instanceof com.projectwilderness.block.ForestFloorBlock)) {
            return false;
        }
        double rx = 1.0 + random.nextDouble() * 1.6;
        double ry = 0.8 + random.nextDouble() * 1.2;
        double rz = 1.0 + random.nextDouble() * 1.6;
        double sink = ry * (0.3 + random.nextDouble() * 0.35);
        double cxp = center.getX() + 0.5, cyp = center.getY() - sink, czp = center.getZ() + 0.5;
        Noise2D n = new Noise2D(center.asLong());
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int x = (int) Math.floor(cxp - rx - 1); x <= cxp + rx + 1; x++) {
            for (int y = (int) Math.floor(cyp - ry - 1); y <= cyp + ry + 1; y++) {
                for (int z = (int) Math.floor(czp - rz - 1); z <= czp + rz + 1; z++) {
                    double dx = (x + 0.5 - cxp) / rx, dy = (y + 0.5 - cyp) / ry, dz = (z + 0.5 - czp) / rz;
                    double d = dx * dx + dy * dy + dz * dz;
                    double bump = 0.85 + n.hash(x, z, y) * 0.3;
                    if (d > bump) {
                        continue;
                    }
                    m.set(x, y, z);
                    if (!box.isInside(m)) {
                        continue;
                    }
                    BlockState cur = level.getBlockState(m);
                    if (!cur.isAir() && !cur.canBeReplaced() && !cur.is(BlockTags.DIRT)
                            && !(cur.getBlock() instanceof com.projectwilderness.block.ForestFloorBlock)) {
                        continue;
                    }
                    // moss grows on top surfaces
                    boolean top = dy > 0.15 && n.hash(x, z, y + 99) < 0.75;
                    level.setBlock(m, (top ? ModBlocks.MOSSY_BOULDER : ModBlocks.BOULDER).defaultBlockState(), Block.UPDATE_CLIENTS);
                    any = true;
                }
            }
        }
        return any;
    }
}
