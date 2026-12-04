package com.projectwilderness.registry;

import com.projectwilderness.WildernessMod;
import com.projectwilderness.block.BranchBlock;
import com.projectwilderness.block.ForestFloorBlock;
import com.projectwilderness.block.ForestPlantBlock;
import com.projectwilderness.block.WildLeavesBlock;
import com.projectwilderness.block.WildSaplingBlock;
import com.projectwilderness.tree.TreeSpecies;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

public final class ModBlocks {
    private ModBlocks() {
    }

    /** Every block in registration order, used for item registration, creative tab and render layers. */
    public static final Map<String, Block> ALL = new LinkedHashMap<>();
    /** Blocks that need the cutout render layer. */
    public static final List<Block> CUTOUT = new ArrayList<>();
    public static final List<Block> CUTOUT_MIPPED = new ArrayList<>();

    private static final Map<TreeSpecies, Block> LOGS = new EnumMap<>(TreeSpecies.class);
    private static final Map<TreeSpecies, Block> BRANCHES = new EnumMap<>(TreeSpecies.class);
    private static final Map<TreeSpecies, Block> LEAVES = new EnumMap<>(TreeSpecies.class);
    private static final Map<TreeSpecies, Block> SAPLINGS = new EnumMap<>(TreeSpecies.class);
    private static final Map<TreeSpecies, Block> PLANKS = new EnumMap<>(TreeSpecies.class);

    // forest floor
    public static Block LEAF_LITTER;
    public static Block NEEDLE_LITTER;
    public static Block FOREST_SOIL;
    public static Block FOREST_MOSS;
    public static Block MUDDY_SOIL;
    public static Block BOULDER;
    public static Block MOSSY_BOULDER;
    public static Block LEAF_LITTER_LAYER;
    public static Block NEEDLE_LITTER_LAYER;
    public static Block MOSS_LAYER;
    public static Block PEBBLES;
    // plants & props
    public static Block FERN_FROND;
    public static Block UNDERGROWTH_BUSH;
    public static Block BLUEBERRY_BUSH;
    public static Block BROWN_MUSHROOMS;
    public static Block FLY_AGARIC;
    public static Block CHANTERELLES;
    public static Block WOOD_SORREL;
    public static Block DRY_BRANCHES;
    public static Block SMALL_ROCK;

    /** 3D fir tree models (LOLIPOP fir pack), one block type per tree variant. */
    public static final List<com.projectwilderness.block.FirTreeBlock> FIR_TREES = new ArrayList<>();

    public static Block log(TreeSpecies s) {
        return LOGS.get(s);
    }

    public static Block branch(TreeSpecies s) {
        return BRANCHES.get(s);
    }

    public static Block leaves(TreeSpecies s) {
        return LEAVES.get(s);
    }

    public static Block sapling(TreeSpecies s) {
        return SAPLINGS.get(s);
    }

    public static Block planks(TreeSpecies s) {
        return PLANKS.get(s);
    }

    private static <T extends Block> T register(String name, T block) {
        Registry.register(BuiltInRegistries.BLOCK, WildernessMod.id(name), block);
        ALL.put(name, block);
        return block;
    }

    public static void init() {
        for (TreeSpecies s : TreeSpecies.values()) {
            MapColor bark = switch (s) {
                case BIRCH -> MapColor.QUARTZ;
                case REDWOOD, CEDAR -> MapColor.TERRACOTTA_RED;
                case PINE -> MapColor.TERRACOTTA_BROWN;
                case DEAD -> MapColor.COLOR_LIGHT_GRAY;
                default -> MapColor.PODZOL;
            };
            LOGS.put(s, register(s.id() + "_log", new RotatedPillarBlock(BlockBehaviour.Properties.of()
                    .mapColor(bark).instrument(NoteBlockInstrument.BASS).strength(2.0f).sound(SoundType.WOOD).ignitedByLava())));
            BRANCHES.put(s, register(s.id() + "_branch", new BranchBlock(s, BlockBehaviour.Properties.of()
                    .mapColor(bark).instrument(NoteBlockInstrument.BASS).strength(1.2f).sound(SoundType.WOOD)
                    .noOcclusion().ignitedByLava().dynamicShape())));
            PLANKS.put(s, register(s.id() + "_planks", new Block(BlockBehaviour.Properties.of()
                    .mapColor(bark).instrument(NoteBlockInstrument.BASS).strength(2.0f, 3.0f).sound(SoundType.WOOD).ignitedByLava())));
            if (s.hasFoliage()) {
                Block leaves = register(s.id() + "_leaves", new WildLeavesBlock(s, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES)
                        .mapColor(MapColor.PLANT).sound(s.isConifer() ? SoundType.AZALEA_LEAVES : SoundType.GRASS)));
                LEAVES.put(s, leaves);
                CUTOUT_MIPPED.add(leaves);
                Block sapling = register(s.id() + "_sapling", new WildSaplingBlock(s, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_SAPLING)));
                SAPLINGS.put(s, sapling);
                CUTOUT.add(sapling);
            }
            CUTOUT_MIPPED.add(BRANCHES.get(s));
        }

        LEAF_LITTER = register("leaf_litter", new ForestFloorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.PODZOL).sound(SoundType.AZALEA_LEAVES)));
        NEEDLE_LITTER = register("needle_litter", new ForestFloorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.PODZOL)));
        FOREST_SOIL = register("forest_soil", new ForestFloorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COARSE_DIRT)));
        FOREST_MOSS = register("forest_moss", new ForestFloorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.MOSS_BLOCK)));
        MUDDY_SOIL = register("muddy_soil", new ForestFloorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.MUD)));
        BOULDER = register("boulder", new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)));
        MOSSY_BOULDER = register("mossy_boulder", new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.MOSSY_COBBLESTONE)));

        LEAF_LITTER_LAYER = register("leaf_litter_layer", new CarpetBlock(carpet(MapColor.COLOR_BROWN, SoundType.AZALEA_LEAVES)));
        NEEDLE_LITTER_LAYER = register("needle_litter_layer", new CarpetBlock(carpet(MapColor.TERRACOTTA_BROWN, SoundType.AZALEA_LEAVES)));
        MOSS_LAYER = register("moss_layer", new CarpetBlock(carpet(MapColor.COLOR_GREEN, SoundType.MOSS_CARPET)));
        PEBBLES = register("pebbles", new CarpetBlock(carpet(MapColor.STONE, SoundType.STONE)));
        CUTOUT.add(PEBBLES);

        FERN_FROND = plant("fern_frond", 13, SoundType.GRASS);
        UNDERGROWTH_BUSH = plant("undergrowth_bush", 16, SoundType.AZALEA_LEAVES);
        BLUEBERRY_BUSH = plant("blueberry_bush", 10, SoundType.SWEET_BERRY_BUSH);
        BROWN_MUSHROOMS = plant("brown_mushrooms", 6, SoundType.FUNGUS);
        FLY_AGARIC = plant("fly_agaric", 8, SoundType.FUNGUS);
        CHANTERELLES = plant("chanterelles", 5, SoundType.FUNGUS);
        WOOD_SORREL = plant("wood_sorrel", 5, SoundType.GRASS);
        DRY_BRANCHES = plant("dry_branches", 3, SoundType.WOOD);
        SMALL_ROCK = plant("small_rock", 5, SoundType.STONE);

        for (int i = 0; i < com.projectwilderness.tree.FirTreeData.TREES; i++) {
            var fir = new com.projectwilderness.block.FirTreeBlock(i, BlockBehaviour.Properties.of().mapColor(MapColor.PODZOL)
                    .instrument(NoteBlockInstrument.BASS).strength(2.0f).sound(SoundType.WOOD).noOcclusion().ignitedByLava()
                    .dynamicShape().pushReaction(PushReaction.BLOCK));
            Registry.register(BuiltInRegistries.BLOCK, WildernessMod.id("fir_tree_" + i), fir);
            FIR_TREES.add(fir);
            CUTOUT_MIPPED.add(fir);
        }

        for (Map.Entry<String, Block> e : ALL.entrySet()) {
            Registry.register(BuiltInRegistries.ITEM, WildernessMod.id(e.getKey()), new BlockItem(e.getValue(), new Item.Properties()));
        }
    }

    private static BlockBehaviour.Properties carpet(MapColor color, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(0.1f).sound(sound).noOcclusion()
                .pushReaction(PushReaction.DESTROY).replaceable();
    }

    private static Block plant(String name, int height, SoundType sound) {
        Block b = register(name, new ForestPlantBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission()
                .instabreak().sound(sound).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY)
                .replaceable(), height));
        CUTOUT_MIPPED.add(b);
        return b;
    }
}
