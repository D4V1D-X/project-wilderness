package com.projectwilderness.client.dev;

import com.projectwilderness.WildernessMod;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.MinecraftServer;

/**
 * Development-only visual test, enabled with -Dwilderness.autoshot=true (used by CI under a virtual display).
 * Visits the forest spots found by the server smoke test and captures screenshots from the ground
 * and from above, at midday and at sunset, then closes the game.
 */
public final class AutoScreenshot {
    private AutoScreenshot() {
    }

    private record Shot(String name, String[] commands) {
    }

    private static final List<Shot> SHOTS = new ArrayList<>();
    private static int index = -1;
    private static long nextAt = 0;
    private static boolean started;

    public static void register() {
        if (!Boolean.getBoolean("wilderness.autoshot")) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(AutoScreenshot::tick);
    }

    private static void plan() {
        Path spots = FabricLoader.getInstance().getGameDir().resolve("wilderness_test_spots.txt");
        List<String> lines;
        try {
            lines = Files.readAllLines(spots);
        } catch (IOException e) {
            lines = List.of("spawn 0 80 0");
        }
        int maxSpots = Integer.getInteger("wilderness.autoshot.spots", 4);
        for (int i = 0; i < Math.min(maxSpots, lines.size()); i++) {
            String[] p = lines.get(i).trim().split(" ");
            String name = p[0];
            int x = Integer.parseInt(p[1]), y = Integer.parseInt(p[2]), z = Integer.parseInt(p[3]);
            SHOTS.add(new Shot(name + "_ground", new String[]{
                    "time set 5000", "weather clear",
                    String.format("tp @a %d %.1f %d 30 -4", x, y + 1.6, z)}));
            SHOTS.add(new Shot(name + "_ground_back", new String[]{
                    String.format("tp @a %d %.1f %d 210 -10", x, y + 1.6, z)}));
            SHOTS.add(new Shot(name + "_above", new String[]{
                    String.format("tp @a %d %d %d 45 25", x - 20, y + 28, z - 20)}));
            if (i == 0) {
                SHOTS.add(new Shot(name + "_sunset", new String[]{"time set 12400",
                        String.format("tp @a %d %.1f %d 270 -6", x, y + 1.6, z)}));
                SHOTS.add(new Shot(name + "_rain", new String[]{"time set 6000", "weather rain",
                        String.format("tp @a %d %.1f %d 120 -5", x, y + 1.6, z)}));
            }
        }
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (!started) {
            started = true;
            plan();
            mc.options.hideGui = true;
            run(server, "gamemode spectator @a", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
                    "gamerule doMobSpawning false");
            nextAt = now + 20_000;
            return;
        }
        if (now < nextAt) {
            return;
        }
        if (index >= 0 && index < SHOTS.size()) {
            String file = "wilderness_" + String.format("%02d", index) + "_" + SHOTS.get(index).name() + ".png";
            Screenshot.grab(mc.gameDirectory, file, mc.getMainRenderTarget(), msg -> WildernessMod.LOGGER.info("[autoshot] {}", msg.getString()));
        }
        index++;
        if (index >= SHOTS.size()) {
            WildernessMod.LOGGER.info("[autoshot] done");
            mc.stop();
            return;
        }
        run(server, SHOTS.get(index).commands());
        nextAt = now + Long.getLong("wilderness.autoshot.wait", 45_000L);
    }

    private static void run(MinecraftServer server, String... commands) {
        for (String c : commands) {
            server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c));
        }
    }
}
