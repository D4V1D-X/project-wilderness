package com.projectwilderness.worldgen;

import com.mojang.serialization.Codec;
import com.projectwilderness.WildernessMod;
import com.projectwilderness.tree.TreeGenerator;
import com.projectwilderness.tree.TreeSpecies;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Runs once per chunk. Places realistic trees with natural, irregular spacing:
 * a low-frequency density field creates dense stands, open woodland and clearings; a second field
 * groups species into groves; candidates are rejected if too close to an existing trunk.
 */
public class ForestTreesFeature extends Feature<NoneFeatureConfiguration> {
    public ForestTreesFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    public static BoundingBox writableBox(WorldGenLevel level, BlockPos chunkOrigin) {
        int cx = chunkOrigin.getX() >> 4 << 4;
        int cz = chunkOrigin.getZ() >> 4 << 4;
        return new BoundingBox(cx - 15, level.getMinBuildHeight(), cz - 15, cx + 30, level.getMaxBuildHeight() - 1, cz + 30);
    }

    public static Noise2D noise(WorldGenLevel level, int salt) {
        return new Noise2D(level.getSeed() + salt * 7919L);
    }

    /** Forest density at a column: 0 in clearings, ~1 typical, up to ~1.6 in thickets. */
    public static double density(Noise2D n, int x, int z, double clearingAmount) {
        double large = n.fbm(x / 140.0, z / 140.0, 3);
        double medium = n.fbm(x / 38.0 + 100, z / 38.0 - 50, 2);
        double d = large * 1.4 + medium * 0.6 - 0.35;
        // clearings: carve where the medium field dips
        double clearing = Math.max(0, (clearingAmount * 0.55) - medium) * 4.0;
        return Math.max(0, d - clearing);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        if (!WildernessMod.CONFIG.replaceVanillaTrees) {
            return false;
        }
        RandomSource random = ctx.random();
        BlockPos origin = ctx.origin();
        int cx = origin.getX() >> 4 << 4;
        int cz = origin.getZ() >> 4 << 4;
        Noise2D n = noise(level, 1);
        Noise2D speciesNoise = noise(level, 2);
        BoundingBox box = writableBox(level, origin);

        ForestProfile center = profileAt(level, cx + 8, cz + 8);
        if (center == null) {
            return false;
        }
        double dens = density(n, cx + 8, cz + 8, center.clearingAmount());
        double expected = center.treesPerChunk() * dens * WildernessMod.CONFIG.treeDensity;
        int attempts = (int) expected + (random.nextDouble() < expected - (int) expected ? 1 : 0);
        if (attempts <= 0) {
            return false;
        }
        List<BlockPos> placed = new ArrayList<>();
        boolean any = false;
        for (int i = 0; i < attempts * 3 && placed.size() < attempts; i++) {
            int x = cx + random.nextInt(16);
            int z = cz + random.nextInt(16);
            ForestProfile p = profileAt(level, x, z);
            if (p == null) {
                continue;
            }
            double local = density(n, x, z, p.clearingAmount());
            if (random.nextDouble() > Math.min(1.0, local)) {
                continue;
            }
            double patch = speciesNoise.fbm(x / 48.0, z / 48.0, 2);
            TreeSpecies species = p.pick(random, patch);
            double minDist = species.isConifer() ? 3.0 : 4.5;
            if (species == TreeSpecies.REDWOOD) {
                minDist = 7;
            }
            boolean crowded = false;
            for (BlockPos q : placed) {
                double dx = q.getX() - x, dz = q.getZ() - z;
                if (dx * dx + dz * dz < minDist * minDist) {
                    crowded = true;
                    break;
                }
            }
            if (crowded) {
                continue;
            }
            int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
            BlockPos base = new BlockPos(x, y, z);
            BlockState ground = level.getBlockState(base.below());
            if (!ground.is(BlockTags.DIRT) || !level.getFluidState(base).isEmpty()) {
                continue;
            }
            double roll = random.nextDouble();
            TreeGenerator.Form form;
            double scale = p.scale() * (0.85 + random.nextDouble() * 0.3);
            if (roll < p.snagChance()) {
                form = TreeGenerator.Form.SNAG;
            } else if (roll < p.snagChance() + 0.22) {
                form = TreeGenerator.Form.YOUNG;
                scale = 0.3 + random.nextDouble() * 0.3;
            } else {
                form = TreeGenerator.Form.MATURE;
            }
            if ((species == TreeSpecies.SPRUCE || species == TreeSpecies.PINE) && form != TreeGenerator.Form.SNAG
                    && random.nextDouble() < WildernessMod.CONFIG.firModelShare) {
                // full 3D fir model: large trees for mature picks, medium for young ones
                int idx = form == TreeGenerator.Form.YOUNG ? 3 + random.nextInt(3) : random.nextInt(3);
                if (com.projectwilderness.registry.ModBlocks.FIR_TREES.get(idx).placeTree(level, base, box)) {
                    placed.add(base);
                    any = true;
                    continue;
                }
            }
            if (TreeGenerator.place(level, base, species, random, scale, form, box) > 0) {
                placed.add(base);
                any = true;
            }
        }
        return any;
    }

    static ForestProfile profileAt(WorldGenLevel level, int x, int z) {
        int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
        return ForestProfile.of(level.getBiome(new BlockPos(x, y, z)));
    }
}
