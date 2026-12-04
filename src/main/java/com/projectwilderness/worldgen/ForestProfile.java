package com.projectwilderness.worldgen;

import com.projectwilderness.tree.TreeSpecies;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

/**
 * How a biome's forest looks: which species grow there and in which proportions, how dense the
 * canopy is, how much undergrowth, debris and rock there is, and what litter covers the ground.
 */
public record ForestProfile(double treesPerChunk, double scale, List<Weighted> species, double snagChance,
                            double fallenLogsPerChunk, double bouldersPerChunk, double undergrowth, Floor floor,
                            double clearingAmount) {

    public record Weighted(TreeSpecies species, int weight) {
    }

    public enum Floor { BROADLEAF, CONIFER, MIXED, SWAMP, OPEN }

    private static final Map<ResourceKey<Biome>, ForestProfile> PROFILES = new java.util.HashMap<>();

    public static final List<ResourceKey<Biome>> MANAGED;

    static {
        put(Biomes.FOREST, new ForestProfile(9, 1.0, List.of(w(TreeSpecies.OAK, 45), w(TreeSpecies.BIRCH, 22), w(TreeSpecies.MAPLE, 33)),
                0.05, 0.45, 0.10, 1.0, Floor.BROADLEAF, 0.30));
        put(Biomes.FLOWER_FOREST, new ForestProfile(6, 0.95, List.of(w(TreeSpecies.OAK, 35), w(TreeSpecies.BIRCH, 35), w(TreeSpecies.MAPLE, 30)),
                0.03, 0.3, 0.05, 0.6, Floor.BROADLEAF, 0.45));
        put(Biomes.BIRCH_FOREST, new ForestProfile(9, 1.0, List.of(w(TreeSpecies.BIRCH, 85), w(TreeSpecies.MAPLE, 15)),
                0.04, 0.35, 0.05, 0.8, Floor.BROADLEAF, 0.25));
        put(Biomes.OLD_GROWTH_BIRCH_FOREST, new ForestProfile(10, 1.15, List.of(w(TreeSpecies.BIRCH, 80), w(TreeSpecies.MAPLE, 20)),
                0.05, 0.5, 0.05, 0.9, Floor.BROADLEAF, 0.2));
        put(Biomes.DARK_FOREST, new ForestProfile(12, 1.1, List.of(w(TreeSpecies.OAK, 55), w(TreeSpecies.MAPLE, 45)),
                0.12, 0.8, 0.15, 1.3, Floor.MIXED, 0.1));
        put(Biomes.TAIGA, new ForestProfile(10, 1.0, List.of(w(TreeSpecies.SPRUCE, 50), w(TreeSpecies.PINE, 40), w(TreeSpecies.BIRCH, 10)),
                0.06, 0.6, 0.25, 0.9, Floor.CONIFER, 0.25));
        put(Biomes.SNOWY_TAIGA, new ForestProfile(8, 0.95, List.of(w(TreeSpecies.SPRUCE, 70), w(TreeSpecies.PINE, 30)),
                0.06, 0.4, 0.25, 0.4, Floor.CONIFER, 0.3));
        put(Biomes.OLD_GROWTH_PINE_TAIGA, new ForestProfile(9, 1.1, List.of(w(TreeSpecies.PINE, 55), w(TreeSpecies.REDWOOD, 25), w(TreeSpecies.SPRUCE, 20)),
                0.08, 0.9, 0.35, 1.1, Floor.CONIFER, 0.2));
        put(Biomes.OLD_GROWTH_SPRUCE_TAIGA, new ForestProfile(8, 1.1, List.of(w(TreeSpecies.REDWOOD, 45), w(TreeSpecies.SPRUCE, 35), w(TreeSpecies.CEDAR, 20)),
                0.08, 1.0, 0.35, 1.2, Floor.CONIFER, 0.15));
        put(Biomes.WINDSWEPT_FOREST, new ForestProfile(7, 0.95, List.of(w(TreeSpecies.PINE, 50), w(TreeSpecies.CEDAR, 30), w(TreeSpecies.SPRUCE, 20)),
                0.08, 0.5, 0.6, 0.7, Floor.CONIFER, 0.35));
        put(Biomes.WINDSWEPT_HILLS, new ForestProfile(0.8, 0.9, List.of(w(TreeSpecies.PINE, 50), w(TreeSpecies.SPRUCE, 30), w(TreeSpecies.CEDAR, 20)),
                0.1, 0.1, 0.6, 0.3, Floor.OPEN, 0.7));
        put(Biomes.GROVE, new ForestProfile(5, 0.9, List.of(w(TreeSpecies.SPRUCE, 80), w(TreeSpecies.PINE, 20)),
                0.05, 0.2, 0.2, 0.3, Floor.CONIFER, 0.4));
        put(Biomes.PLAINS, new ForestProfile(0.25, 1.0, List.of(w(TreeSpecies.OAK, 60), w(TreeSpecies.BIRCH, 20), w(TreeSpecies.MAPLE, 20)),
                0.08, 0.05, 0.05, 0.2, Floor.OPEN, 0.9));
        put(Biomes.SUNFLOWER_PLAINS, new ForestProfile(0.2, 1.0, List.of(w(TreeSpecies.OAK, 60), w(TreeSpecies.MAPLE, 40)),
                0.05, 0.03, 0.03, 0.2, Floor.OPEN, 0.9));
        put(Biomes.MEADOW, new ForestProfile(0.4, 0.9, List.of(w(TreeSpecies.BIRCH, 50), w(TreeSpecies.OAK, 50)),
                0.05, 0.05, 0.1, 0.2, Floor.OPEN, 0.85));
        put(Biomes.SWAMP, new ForestProfile(3.5, 0.95, List.of(w(TreeSpecies.OAK, 70), w(TreeSpecies.MAPLE, 30)),
                0.35, 0.5, 0.0, 0.8, Floor.SWAMP, 0.3));
        put(Biomes.SNOWY_PLAINS, new ForestProfile(0.15, 0.9, List.of(w(TreeSpecies.SPRUCE, 100)),
                0.1, 0.02, 0.05, 0.1, Floor.OPEN, 0.9));
        // until model packs for these biomes exist, they get (sparser) fir woodland instead of cube trees
        put(Biomes.JUNGLE, new ForestProfile(7, 1.0, List.of(w(TreeSpecies.SPRUCE, 1)), 0, 0, 0, 1.3, Floor.MIXED, 0.15));
        put(Biomes.SPARSE_JUNGLE, new ForestProfile(3, 1.0, List.of(w(TreeSpecies.SPRUCE, 1)), 0, 0, 0, 1.0, Floor.MIXED, 0.4));
        put(Biomes.SAVANNA, new ForestProfile(0.6, 1.0, List.of(w(TreeSpecies.SPRUCE, 1)), 0, 0, 0, 0.2, Floor.OPEN, 0.8));
        put(Biomes.SAVANNA_PLATEAU, new ForestProfile(0.6, 1.0, List.of(w(TreeSpecies.SPRUCE, 1)), 0, 0, 0, 0.2, Floor.OPEN, 0.8));
        put(Biomes.WINDSWEPT_SAVANNA, new ForestProfile(0.5, 1.0, List.of(w(TreeSpecies.SPRUCE, 1)), 0, 0, 0, 0.2, Floor.OPEN, 0.8));
        put(Biomes.WOODED_BADLANDS, new ForestProfile(1.5, 1.0, List.of(w(TreeSpecies.SPRUCE, 1)), 0, 0, 0, 0.2, Floor.OPEN, 0.6));
        put(Biomes.MANGROVE_SWAMP, new ForestProfile(3, 1.0, List.of(w(TreeSpecies.SPRUCE, 1)), 0, 0, 0, 0.6, Floor.SWAMP, 0.3));
        put(Biomes.CHERRY_GROVE, new ForestProfile(4, 1.0, List.of(w(TreeSpecies.SPRUCE, 1)), 0, 0, 0, 0.6, Floor.BROADLEAF, 0.4));
        put(Biomes.RIVER, new ForestProfile(0.3, 1.0, List.of(w(TreeSpecies.SPRUCE, 1)), 0, 0, 0, 0.3, Floor.OPEN, 0.8));
        MANAGED = List.copyOf(PROFILES.keySet());
    }

    private static Weighted w(TreeSpecies s, int weight) {
        return new Weighted(s, weight);
    }

    private static void put(ResourceKey<Biome> key, ForestProfile p) {
        PROFILES.put(key, p);
    }

    private static final Map<Biome, ForestProfile> CACHE = java.util.Collections.synchronizedMap(new IdentityHashMap<>());

    /** Profile for a biome holder, or null if the biome is not managed by Project Wilderness. */
    public static ForestProfile of(Holder<Biome> biome) {
        return biome.unwrapKey().map(PROFILES::get).orElse(null);
    }

    /**
     * Pick a species. patch in [0,1] comes from low-frequency noise so neighbouring trees tend to
     * be the same species (natural groves and soft transitions) instead of uniform randomness.
     */
    public TreeSpecies pick(RandomSource random, double patch) {
        int total = 0;
        for (Weighted w : species) {
            total += w.weight();
        }
        // bias: 65% of the time use the patch value, otherwise pure random
        double roll = random.nextFloat() < 0.65 ? patch : random.nextDouble();
        double acc = 0;
        for (Weighted w : species) {
            acc += (double) w.weight() / total;
            if (roll <= acc) {
                return w.species();
            }
        }
        return species.get(species.size() - 1).species();
    }
}
