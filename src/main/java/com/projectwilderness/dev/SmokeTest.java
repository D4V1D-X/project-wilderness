package com.projectwilderness.dev;

import com.mojang.datafixers.util.Pair;
import com.projectwilderness.WildernessMod;
import com.projectwilderness.block.BranchBlock;
import com.projectwilderness.block.ForestFloorBlock;
import com.projectwilderness.block.ForestPlantBlock;
import com.projectwilderness.block.WildLeavesBlock;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Development-only headless test, enabled with -Dwilderness.smoketest=true (used by CI).
 * Finds several forest biomes, generates the chunks around them, verifies that the realistic
 * forest content was actually produced, writes camera spots for the screenshot test, then stops the server.
 */
public final class SmokeTest {
    private SmokeTest() {
    }

    private static final List<ResourceKey<Biome>> TARGETS = List.of(Biomes.FOREST, Biomes.OLD_GROWTH_SPRUCE_TAIGA,
            Biomes.TAIGA, Biomes.BIRCH_FOREST, Biomes.DARK_FOREST, Biomes.JUNGLE);

    public static void register() {
        if (!Boolean.getBoolean("wilderness.smoketest")) {
            return;
        }
        ServerLifecycleEvents.SERVER_STARTED.register(SmokeTest::run);
    }

    private static void run(MinecraftServer server) {
        ServerLevel level = server.overworld();
        List<String> spots = new ArrayList<>();
        boolean ok = true;
        try {
            for (ResourceKey<Biome> target : TARGETS) {
                long t0 = System.currentTimeMillis();
                Pair<BlockPos, Holder<Biome>> found = level.findClosestBiome3d(h -> h.is(target), BlockPos.ZERO.atY(80), 6400, 32, 64);
                if (found == null) {
                    WildernessMod.LOGGER.warn("[smoketest] biome {} not found", target.location());
                    continue;
                }
                BlockPos c = found.getFirst();
                Map<String, Integer> counts = new HashMap<>();
                int cx = c.getX() >> 4, cz = c.getZ() >> 4;
                for (int x = -3; x <= 3; x++) {
                    for (int z = -3; z <= 3; z++) {
                        LevelChunk chunk = level.getChunk(cx + x, cz + z);
                        if (Math.abs(x) <= 1 && Math.abs(z) <= 1) {
                            count(chunk, counts);
                        }
                    }
                }
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, c.getX(), c.getZ());
                spots.add(target.location().getPath() + " " + c.getX() + " " + y + " " + c.getZ());
                WildernessMod.LOGGER.info("[smoketest] {} at {} {} {} ({} ms): {}", target.location(), c.getX(), y, c.getZ(),
                        System.currentTimeMillis() - t0, counts);
                if (counts.getOrDefault("fir", 0) == 0) {
                    WildernessMod.LOGGER.error("[smoketest] no realistic trees generated in {}", target.location());
                    ok = false;
                }
            }
            Path out = FabricLoader.getInstance().getGameDir().resolve("wilderness_test_spots.txt");
            Files.write(out, spots);
        } catch (IOException | RuntimeException e) {
            WildernessMod.LOGGER.error("[smoketest] FAILED", e);
            ok = false;
        }
        WildernessMod.LOGGER.info(ok ? "[smoketest] RESULT OK" : "[smoketest] RESULT FAILED");
        server.halt(false);
    }

    private static void count(LevelChunk chunk, Map<String, Integer> counts) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int minY = chunk.getMinBuildHeight();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                for (int y = Math.max(minY, top - 70); y <= top; y++) {
                    BlockState s = chunk.getBlockState(m.set(x, y, z));
                    String key = null;
                    if (s.getBlock() instanceof com.projectwilderness.block.FirTreeBlock) {
                        key = "fir";
                    } else if (s.getBlock() instanceof BranchBlock) {
                        key = "branch";
                    } else if (s.getBlock() instanceof WildLeavesBlock) {
                        key = "leaves";
                    } else if (s.getBlock() instanceof ForestFloorBlock) {
                        key = "floor";
                    } else if (s.getBlock() instanceof ForestPlantBlock) {
                        key = "plants";
                    } else if (BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals(WildernessMod.MOD_ID)) {
                        key = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().endsWith("_log") ? "log" : "other";
                    } else if (s.is(net.minecraft.tags.BlockTags.LOGS)) {
                        key = "vanilla_log";
                    }
                    if (key != null) {
                        counts.merge(key, 1, Integer::sum);
                    }
                }
            }
        }
    }
}
