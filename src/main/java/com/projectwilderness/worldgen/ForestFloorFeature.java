package com.projectwilderness.worldgen;

import com.mojang.serialization.Codec;
import com.projectwilderness.WildernessMod;
import com.projectwilderness.block.BranchBlock;
import com.projectwilderness.block.FirTreeBlock;
import com.projectwilderness.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * Dresses every column of a forest chunk: replaces flat grass under the canopy with leaf/needle
 * litter, moss and soil patches, then scatters ferns, bushes, berries, mushrooms, sorrel, twigs,
 * pebbles and rocks according to canopy shade, moisture noise and biome. Open areas get varied grasses.
 */
public class ForestFloorFeature extends Feature<NoneFeatureConfiguration> {
    public ForestFloorFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        BlockPos origin = ctx.origin();
        int cx = origin.getX() >> 4 << 4;
        int cz = origin.getZ() >> 4 << 4;
        Noise2D n = ForestTreesFeature.noise(level, 3);
        double cover = WildernessMod.CONFIG.groundCoverDensity;
        if (cover <= 0) {
            return false;
        }
        boolean any = false;
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = cx + dx, z = cz + dz;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                mp.set(x, y - 1, z);
                BlockState ground = level.getBlockState(mp);
                if (!ground.is(Blocks.GRASS_BLOCK) && !ground.is(Blocks.PODZOL) && !ground.is(Blocks.DIRT) && !ground.is(Blocks.COARSE_DIRT)) {
                    continue;
                }
                ForestProfile p = ForestProfile.of(level.getBiome(mp));
                if (p == null) {
                    continue;
                }
                int shade = canopy(level, x, y, z);
                double moist = n.fbm(x / 22.0, z / 22.0, 3);
                double patchy = n.fbm(x / 7.0 + 300, z / 7.0, 2);
                double h = n.hash(x, z, 1);
                double h2 = n.hash(x, z, 2);
                boolean shaded = shade >= 2;
                boolean snowy = level.getBlockState(mp.above()).is(Blocks.SNOW);

                // ---- ground surface ----
                if (!snowy && p.floor() != ForestProfile.Floor.OPEN) {
                    BlockState floor = null;
                    if (p.floor() == ForestProfile.Floor.SWAMP && moist > 0.55) {
                        floor = ModBlocks.MUDDY_SOIL.defaultBlockState();
                    } else if (shaded || patchy > 0.62) {
                        boolean conifer = p.floor() == ForestProfile.Floor.CONIFER
                                || p.floor() == ForestProfile.Floor.MIXED && patchy > 0.5;
                        if (moist > 0.68) {
                            floor = ModBlocks.FOREST_MOSS.defaultBlockState();
                        } else if (patchy < 0.3) {
                            floor = ModBlocks.FOREST_SOIL.defaultBlockState();
                        } else {
                            floor = conifer ? ModBlocks.NEEDLE_LITTER.defaultBlockState() : ModBlocks.LEAF_LITTER.defaultBlockState();
                        }
                    }
                    if (floor != null && ground.is(Blocks.GRASS_BLOCK) || floor != null && ground.is(Blocks.DIRT)) {
                        level.setBlock(mp, floor, Block.UPDATE_CLIENTS);
                        any = true;
                    }
                }

                // ---- surface plants ----
                mp.set(x, y, z);
                BlockState above = level.getBlockState(mp);
                if (!above.isAir() || snowy) {
                    continue;
                }
                BlockState plant = choosePlant(p, shade, moist, patchy, h, h2, cover);
                if (plant == null) {
                    continue;
                }
                if (plant.is(ModBlocks.UNDERGROWTH_BUSH) || plant.is(ModBlocks.BLUEBERRY_BUSH)) {
                    // bushes are the small 3D fir models
                    if (FirTreeBlock.pick(FirTreeBlock.SMALL, ctx.random()).placeTree(level, mp.immutable(), null, ctx.random().nextInt(4))) {
                        any = true;
                    }
                    continue;
                }
                if (plant.getBlock() instanceof DoublePlantBlock) {
                    if (level.getBlockState(mp.above()).isAir()) {
                        level.setBlock(mp, plant.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER), Block.UPDATE_CLIENTS);
                        level.setBlock(mp.above(), plant.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
                        any = true;
                    }
                } else if (plant.canSurvive(level, mp)) {
                    level.setBlock(mp, plant, Block.UPDATE_CLIENTS);
                    any = true;
                }
            }
        }
        return any;
    }

    private static BlockState choosePlant(ForestProfile p, int shade, double moist, double patchy, double h, double h2, double cover) {
        double und = p.undergrowth() * cover;
        boolean open = shade <= 1;
        if (open) {
            // sunny ground: lush grass with variety
            double grass = (0.55 + patchy * 0.4) * Math.min(1.4, cover);
            if (h < grass * 0.62) {
                return Blocks.SHORT_GRASS.defaultBlockState();
            }
            if (h < grass * 0.78) {
                return Blocks.TALL_GRASS.defaultBlockState();
            }
            if (h < grass * 0.86 && p.floor() != ForestProfile.Floor.OPEN) {
                return ModBlocks.FERN_FROND.defaultBlockState();
            }
            if (h < grass * 0.9 && p.floor() != ForestProfile.Floor.OPEN) {
                return ModBlocks.UNDERGROWTH_BUSH.defaultBlockState();
            }
            if (h2 < 0.01 * cover) {
                return ModBlocks.SMALL_ROCK.defaultBlockState();
            }
            return null;
        }
        // shaded forest floor
        double t = h / Math.max(0.05, und);
        if (t < 0.10 + moist * 0.12) {
            return ModBlocks.FERN_FROND.defaultBlockState();
        }
        if (t < 0.17 + moist * 0.12) {
            return moist > 0.55 ? Blocks.LARGE_FERN.defaultBlockState() : ModBlocks.UNDERGROWTH_BUSH.defaultBlockState();
        }
        if (t < 0.22) {
            return p.floor() == ForestProfile.Floor.CONIFER ? ModBlocks.BLUEBERRY_BUSH.defaultBlockState() : ModBlocks.WOOD_SORREL.defaultBlockState();
        }
        if (t < 0.26) {
            return ModBlocks.DRY_BRANCHES.defaultBlockState();
        }
        if (t < 0.29) {
            return p.floor() == ForestProfile.Floor.CONIFER ? ModBlocks.NEEDLE_LITTER_LAYER.defaultBlockState() : ModBlocks.LEAF_LITTER_LAYER.defaultBlockState();
        }
        if (moist > 0.6 && t < 0.31) {
            return h2 < 0.33 ? ModBlocks.CHANTERELLES.defaultBlockState()
                    : h2 < 0.55 ? ModBlocks.FLY_AGARIC.defaultBlockState() : ModBlocks.BROWN_MUSHROOMS.defaultBlockState();
        }
        if (t < 0.40 && shade < 4) {
            return Blocks.SHORT_GRASS.defaultBlockState();
        }
        if (h2 < 0.012 * cover) {
            return ModBlocks.SMALL_ROCK.defaultBlockState();
        }
        if (h2 > 0.985) {
            return ModBlocks.PEBBLES.defaultBlockState();
        }
        return null;
    }

    /** Counts tree material directly above a column (0 = open sky, 4+ = deep shade). */
    static int canopy(WorldGenLevel level, int x, int y, int z) {
        int count = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, y, z);
        for (int i = 0; i < 40 && count < 6; i++) {
            m.move(Direction.UP);
            BlockState s = level.getBlockState(m);
            if (s.getBlock() instanceof LeavesBlock || s.getBlock() instanceof BranchBlock || s.is(BlockTags.LOGS)) {
                count++;
            }
        }
        // 3D fir trees: their canopy is mesh, not blocks, so count nearby fir trunks instead
        for (int dx = -4; dx <= 4; dx += 2) {
            for (int dz = -4; dz <= 4; dz += 2) {
                m.set(x + dx, y + 2, z + dz);
                BlockState s = level.getBlockState(m);
                if (s.getBlock() instanceof FirTreeBlock fir && fir.slices() > 2) {
                    count += (Math.abs(dx) + Math.abs(dz) <= 4) ? 3 : 2;
                }
            }
        }
        // also look slightly to the sides so edges of crowns count as shade
        for (int[] o : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) {
            m.set(x + o[0], y, z + o[1]);
            for (int i = 0; i < 24; i++) {
                m.move(Direction.UP);
                if (level.getBlockState(m).getBlock() instanceof LeavesBlock) {
                    count++;
                    break;
                }
            }
        }
        return count;
    }
}
