package com.projectwilderness.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.projectwilderness.WildernessMod;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/**
 * All user settings, saved to config/wilderness.json. World-generation values only affect newly
 * generated chunks. Shader quality presets (shadows, volumetrics, reflections) live in the Iris
 * shader options screen of the bundled "Wilderness Shaders" pack, using the same preset names.
 */
public class WildernessConfig {
    public enum Preset {
        LOW(0.6, 0.45, 0.25, 0.6, 0.55),
        MEDIUM(0.8, 0.7, 0.5, 0.8, 0.75),
        HIGH(1.0, 1.0, 1.0, 1.0, 1.0),
        ULTRA(1.0, 1.25, 1.35, 1.0, 1.0),
        CINEMATIC(1.15, 1.45, 1.7, 1.0, 1.15),
        CUSTOM(1, 1, 1, 1, 1);

        public final double trees, groundCover, leafParticles, ambient, fog;

        Preset(double trees, double groundCover, double leafParticles, double ambient, double fog) {
            this.trees = trees;
            this.groundCover = groundCover;
            this.leafParticles = leafParticles;
            this.ambient = ambient;
            this.fog = fog;
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public Preset preset = Preset.HIGH;
    // world generation
    public double treeDensity = 1.0;
    public double groundCoverDensity = 1.0;
    public boolean replaceVanillaTrees = true;
    /** 3D fir model detail: 0 = LOD0 (full), 1 = LOD1, 2 = LOD2. Applied on resource reload. */
    public int treeModelLod = 1;
    /** Share of conifer trees that use the full 3D fir models. */
    public double firModelShare = 0.4;
    // visuals
    public double leafParticles = 1.0;
    public boolean atmosphericFog = true;
    public double fogStrength = 1.0;
    public boolean installShaderPack = true;
    // audio
    public double ambientVolume = 1.0;
    // gameplay
    public boolean treeFelling = true;
    public boolean survival = true;
    public boolean thirst = true;
    public boolean temperature = true;
    public boolean fatigue = true;
    public boolean injuries = true;
    public boolean showSurvivalHud = true;
    public boolean wildlife = true;

    private transient Path path;

    public static WildernessConfig load() {
        Path p = FabricLoader.getInstance().getConfigDir().resolve("wilderness.json");
        WildernessConfig cfg = null;
        if (Files.exists(p)) {
            try (Reader r = Files.newBufferedReader(p)) {
                cfg = GSON.fromJson(r, WildernessConfig.class);
            } catch (Exception e) {
                WildernessMod.LOGGER.warn("Could not read {}, using defaults", p, e);
            }
        }
        if (cfg == null) {
            cfg = new WildernessConfig();
        }
        cfg.path = p;
        cfg.clamp();
        cfg.save();
        return cfg;
    }

    public void applyPreset(Preset p) {
        this.preset = p;
        if (p == Preset.CUSTOM) {
            return;
        }
        treeDensity = p.trees;
        groundCoverDensity = p.groundCover;
        leafParticles = p.leafParticles;
        ambientVolume = p.ambient;
        fogStrength = p.fog;
        treeModelLod = switch (p) {
            case LOW, MEDIUM -> 2;
            case HIGH -> 1;
            default -> 0;
        };
    }

    public void clamp() {
        if (preset == null) {
            preset = Preset.HIGH;
        }
        treeDensity = clamp(treeDensity, 0, 2);
        groundCoverDensity = clamp(groundCoverDensity, 0, 2);
        leafParticles = clamp(leafParticles, 0, 3);
        fogStrength = clamp(fogStrength, 0, 2);
        ambientVolume = clamp(ambientVolume, 0, 1);
        treeModelLod = Math.max(0, Math.min(2, treeModelLod));
        firModelShare = clamp(firModelShare, 0, 1);
    }

    private static double clamp(double v, double lo, double hi) {
        return Double.isNaN(v) ? lo : Math.max(lo, Math.min(hi, v));
    }

    public void save() {
        if (path == null) {
            return;
        }
        try {
            Files.createDirectories(path.getParent());
            try (Writer w = Files.newBufferedWriter(path)) {
                GSON.toJson(this, w);
            }
        } catch (IOException e) {
            WildernessMod.LOGGER.warn("Could not save config", e);
        }
    }

    public int firLod() {
        return treeModelLod;
    }

    /** Per-leaf-block chance per animate tick to emit a falling leaf. */
    public double leafParticleChance() {
        return 0.004 * leafParticles;
    }
}
