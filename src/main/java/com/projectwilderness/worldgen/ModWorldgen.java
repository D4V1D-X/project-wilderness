package com.projectwilderness.worldgen;

import com.projectwilderness.WildernessMod;
import java.util.List;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.placement.VegetationPlacements;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

public final class ModWorldgen {
    private ModWorldgen() {
    }

    public static final Feature<NoneFeatureConfiguration> FOREST_TREES = new ForestTreesFeature(NoneFeatureConfiguration.CODEC);
    public static final Feature<NoneFeatureConfiguration> FOREST_DEBRIS = new ForestDebrisFeature(NoneFeatureConfiguration.CODEC);
    public static final Feature<NoneFeatureConfiguration> FOREST_FLOOR = new ForestFloorFeature(NoneFeatureConfiguration.CODEC);

    public static final ResourceKey<PlacedFeature> PLACED_TREES = key("forest_trees");
    public static final ResourceKey<PlacedFeature> PLACED_DEBRIS = key("forest_debris");
    public static final ResourceKey<PlacedFeature> PLACED_FLOOR = key("forest_floor");

    /** Vanilla tree placements that our generator replaces in managed biomes. */
    private static final List<ResourceKey<PlacedFeature>> VANILLA_TREES = List.of(
            VegetationPlacements.TREES_PLAINS, VegetationPlacements.TREES_BIRCH_AND_OAK, VegetationPlacements.TREES_BIRCH,
            VegetationPlacements.BIRCH_TALL, VegetationPlacements.TREES_FLOWER_FOREST, VegetationPlacements.DARK_FOREST_VEGETATION,
            VegetationPlacements.TREES_TAIGA, VegetationPlacements.TREES_SNOWY, VegetationPlacements.TREES_OLD_GROWTH_PINE_TAIGA,
            VegetationPlacements.TREES_OLD_GROWTH_SPRUCE_TAIGA, VegetationPlacements.TREES_WINDSWEPT_FOREST,
            VegetationPlacements.TREES_WINDSWEPT_HILLS, VegetationPlacements.TREES_GROVE, VegetationPlacements.TREES_MEADOW,
            VegetationPlacements.TREES_SWAMP, VegetationPlacements.TREES_JUNGLE, VegetationPlacements.TREES_SPARSE_JUNGLE,
            VegetationPlacements.TREES_SAVANNA, VegetationPlacements.TREES_WINDSWEPT_SAVANNA, VegetationPlacements.TREES_BADLANDS,
            VegetationPlacements.TREES_MANGROVE, VegetationPlacements.TREES_CHERRY, VegetationPlacements.TREES_WATER);

    private static ResourceKey<PlacedFeature> key(String name) {
        return ResourceKey.create(Registries.PLACED_FEATURE, WildernessMod.id(name));
    }

    public static void init() {
        Registry.register(BuiltInRegistries.FEATURE, WildernessMod.id("forest_trees"), FOREST_TREES);
        Registry.register(BuiltInRegistries.FEATURE, WildernessMod.id("forest_debris"), FOREST_DEBRIS);
        Registry.register(BuiltInRegistries.FEATURE, WildernessMod.id("forest_floor"), FOREST_FLOOR);

        if (WildernessMod.CONFIG.replaceVanillaTrees) {
            BiomeModifications.create(WildernessMod.id("remove_vanilla_trees")).add(ModificationPhase.REMOVALS,
                    BiomeSelectors.includeByKey(ForestProfile.MANAGED), ctx -> {
                        for (ResourceKey<PlacedFeature> k : VANILLA_TREES) {
                            ctx.getGenerationSettings().removeFeature(GenerationStep.Decoration.VEGETAL_DECORATION, k);
                        }
                    });
        }
        // The same three features in the same order for every overworld biome keeps the feature order consistent.
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.VEGETAL_DECORATION, PLACED_TREES);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.VEGETAL_DECORATION, PLACED_FLOOR);
    }
}
