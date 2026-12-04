package com.projectwilderness.registry;

import com.projectwilderness.WildernessMod;
import com.projectwilderness.entity.BearEntity;
import com.projectwilderness.entity.DeerEntity;
import com.projectwilderness.entity.FallingTreeEntity;
import java.util.List;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;

public final class ModEntities {
    private ModEntities() {
    }

    public static final EntityType<FallingTreeEntity> FALLING_TREE = EntityType.Builder.<FallingTreeEntity>of(FallingTreeEntity::new, MobCategory.MISC)
            .sized(1.0f, 1.0f).clientTrackingRange(16).updateInterval(20).noSummon().build("falling_tree");
    public static final EntityType<DeerEntity> DEER = EntityType.Builder.of(DeerEntity::new, MobCategory.CREATURE)
            .sized(0.9f, 1.6f).clientTrackingRange(10).build("deer");
    public static final EntityType<BearEntity> BEAR = EntityType.Builder.of(BearEntity::new, MobCategory.CREATURE)
            .sized(1.4f, 1.4f).clientTrackingRange(10).build("bear");

    public static void init() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE, WildernessMod.id("falling_tree"), FALLING_TREE);
        Registry.register(BuiltInRegistries.ENTITY_TYPE, WildernessMod.id("deer"), DEER);
        Registry.register(BuiltInRegistries.ENTITY_TYPE, WildernessMod.id("bear"), BEAR);
        FabricDefaultAttributeRegistry.register(DEER, DeerEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(BEAR, BearEntity.createAttributes());
        SpawnPlacements.register(DEER, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Animal::checkAnimalSpawnRules);
        SpawnPlacements.register(BEAR, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Animal::checkAnimalSpawnRules);

        if (WildernessMod.CONFIG.wildlife) {
            BiomeModifications.addSpawn(BiomeSelectors.includeByKey(List.of(Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.OLD_GROWTH_BIRCH_FOREST,
                    Biomes.DARK_FOREST, Biomes.TAIGA, Biomes.OLD_GROWTH_PINE_TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA, Biomes.FLOWER_FOREST,
                    Biomes.MEADOW, Biomes.WINDSWEPT_FOREST, Biomes.PLAINS)), MobCategory.CREATURE, DEER, 12, 2, 4);
            BiomeModifications.addSpawn(BiomeSelectors.includeByKey(List.of(Biomes.TAIGA, Biomes.OLD_GROWTH_PINE_TAIGA,
                    Biomes.OLD_GROWTH_SPRUCE_TAIGA, Biomes.DARK_FOREST, Biomes.FOREST, Biomes.WINDSWEPT_FOREST)), MobCategory.CREATURE, BEAR, 3, 1, 1);
        }
    }
}
