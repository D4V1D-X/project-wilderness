package com.projectwilderness.client.screen;

import com.projectwilderness.WildernessMod;
import com.projectwilderness.config.WildernessConfig;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * In-game settings (default key: O). Presets LOW..CINEMATIC set every slider at once; touching a
 * slider switches to CUSTOM. Shader quality is configured in Iris' shader options, which offer
 * the same preset names.
 */
public class WildernessSettingsScreen extends Screen {
    private final Screen parent;
    private final WildernessConfig cfg = WildernessMod.CONFIG;
    private final int lodAtOpen = WildernessMod.CONFIG.treeModelLod;

    public WildernessSettingsScreen(Screen parent) {
        super(Component.translatable("screen.wilderness.settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int colW = 200;
        int left = width / 2 - colW - 5;
        int rightX = width / 2 + 5;
        int y = 42;
        addRenderableWidget(CycleButton.<WildernessConfig.Preset>builder(p -> Component.translatable("preset.wilderness." + p.name().toLowerCase()))
                .withValues(WildernessConfig.Preset.values())
                .withInitialValue(cfg.preset)
                .create(width / 2 - 100, y - 24, 200, 20, Component.translatable("option.wilderness.preset"), (b, v) -> {
                    cfg.applyPreset(v);
                    rebuildWidgets();
                }));

        int ly = y;
        ly = slider(left, ly, colW, "tree_density", 0, 2, () -> cfg.treeDensity, v -> cfg.treeDensity = v);
        ly = slider(left, ly, colW, "ground_cover", 0, 2, () -> cfg.groundCoverDensity, v -> cfg.groundCoverDensity = v);
        ly = slider(left, ly, colW, "leaf_particles", 0, 3, () -> cfg.leafParticles, v -> cfg.leafParticles = v);
        ly = slider(left, ly, colW, "fog_strength", 0, 2, () -> cfg.fogStrength, v -> cfg.fogStrength = v);
        ly = slider(left, ly, colW, "ambient_volume", 0, 1, () -> cfg.ambientVolume, v -> cfg.ambientVolume = v);
        addRenderableWidget(CycleButton.<Integer>builder(v -> Component.translatable("option.wilderness.tree_quality." + v))
                .withValues(2, 1, 0).withInitialValue(cfg.treeModelLod)
                .create(left, ly, colW, 20, Component.translatable("option.wilderness.tree_quality"), (b, v) -> {
                    cfg.treeModelLod = v;
                    cfg.preset = WildernessConfig.Preset.CUSTOM;
                }));
        ly += 24;
        ly = slider(left, ly, colW, "fir_share", 0, 1, () -> cfg.firModelShare, v -> cfg.firModelShare = v);
        ly = toggle(left, ly, colW, "replace_vanilla_trees", () -> cfg.replaceVanillaTrees, v -> cfg.replaceVanillaTrees = v);
        ly = toggle(left, ly, colW, "install_shaders", () -> cfg.installShaderPack, v -> cfg.installShaderPack = v);

        int ry = y;
        ry = toggle(rightX, ry, colW, "tree_felling", () -> cfg.treeFelling, v -> cfg.treeFelling = v);
        ry = toggle(rightX, ry, colW, "survival", () -> cfg.survival, v -> cfg.survival = v);
        ry = toggle(rightX, ry, colW, "thirst", () -> cfg.thirst, v -> cfg.thirst = v);
        ry = toggle(rightX, ry, colW, "temperature", () -> cfg.temperature, v -> cfg.temperature = v);
        ry = toggle(rightX, ry, colW, "fatigue", () -> cfg.fatigue, v -> cfg.fatigue = v);
        ry = toggle(rightX, ry, colW, "injuries", () -> cfg.injuries, v -> cfg.injuries = v);
        ry = toggle(rightX, ry, colW, "survival_hud", () -> cfg.showSurvivalHud, v -> cfg.showSurvivalHud = v);
        ry = toggle(rightX, ry, colW, "wildlife", () -> cfg.wildlife, v -> cfg.wildlife = v);

        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(width / 2 - 100, Math.max(ly, ry) + 16, 200, 20).build());
    }

    private int slider(int x, int y, int w, String key, double min, double max, Supplier<Double> get, Consumer<Double> set) {
        double initial = (get.get() - min) / (max - min);
        addRenderableWidget(new AbstractSliderButton(x, y, w, 20, Component.empty(), initial) {
            {
                updateMessage();
            }

            @Override
            protected void updateMessage() {
                double v = min + value * (max - min);
                setMessage(Component.translatable("option.wilderness." + key).append(": " + Math.round(v * 100) + "%"));
            }

            @Override
            protected void applyValue() {
                set.accept(min + value * (max - min));
                cfg.preset = WildernessConfig.Preset.CUSTOM;
            }
        });
        return y + 24;
    }

    private int toggle(int x, int y, int w, String key, Supplier<Boolean> get, Consumer<Boolean> set) {
        addRenderableWidget(CycleButton.onOffBuilder(get.get()).create(x, y, w, 20, Component.translatable("option.wilderness." + key),
                (b, v) -> set.accept(v)));
        return y + 24;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 6, 0xFFFFFF);
        g.drawCenteredString(font, Component.translatable("screen.wilderness.note"), width / 2, height - 14, 0xA0A0A0);
    }

    @Override
    public void onClose() {
        cfg.clamp();
        cfg.save();
        minecraft.setScreen(parent);
        if (cfg.treeModelLod != lodAtOpen) {
            minecraft.reloadResourcePacks();
        }
    }
}
