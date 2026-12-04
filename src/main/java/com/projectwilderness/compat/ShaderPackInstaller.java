package com.projectwilderness.compat;

import com.projectwilderness.WildernessMod;
import com.projectwilderness.config.WildernessConfig;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Optional;
import java.util.Properties;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/**
 * Runs before any mod initialises. If Iris is installed, copies the bundled "WildernessShaders"
 * pack into the shaderpacks folder (refreshing it when the mod version changes) and, on the very
 * first install only, selects it in Iris' config so the realistic lighting is active immediately.
 * A shader pack the player chose themselves is never replaced.
 */
public class ShaderPackInstaller implements PreLaunchEntrypoint {
    public static final String PACK = "WildernessShaders";

    @Override
    public void onPreLaunch() {
        FabricLoader loader = FabricLoader.getInstance();
        if (loader.getEnvironmentType() != EnvType.CLIENT || !loader.isModLoaded("iris")) {
            return;
        }
        WildernessConfig cfg = WildernessConfig.load();
        if (!cfg.installShaderPack) {
            return;
        }
        try {
            install(loader);
        } catch (IOException | RuntimeException e) {
            WildernessMod.LOGGER.warn("Could not install the Wilderness shader pack", e);
        }
    }

    private static void install(FabricLoader loader) throws IOException {
        Optional<ModContainer> mod = loader.getModContainer(WildernessMod.MOD_ID);
        if (mod.isEmpty()) {
            return;
        }
        Optional<Path> src = mod.get().findPath("shaderpacks/" + PACK);
        if (src.isEmpty()) {
            WildernessMod.LOGGER.warn("Bundled shader pack not found in mod resources");
            return;
        }
        String version = mod.get().getMetadata().getVersion().getFriendlyString();
        Path target = loader.getGameDir().resolve("shaderpacks").resolve(PACK);
        Path marker = target.resolve(".wilderness-version");
        boolean firstInstall = !Files.exists(target);
        boolean outdated = !firstInstall && (!Files.exists(marker) || !Files.readString(marker).trim().equals(version));
        if (firstInstall || outdated || Boolean.getBoolean("wilderness.forceShaderInstall")) {
            copyTree(src.get(), target);
            Files.writeString(marker, version);
            WildernessMod.LOGGER.info("Installed Wilderness Shaders {} to {}", version, target);
        }
        if (firstInstall) {
            selectInIris(loader.getConfigDir().resolve("iris.properties"));
        }
    }

    private static void selectInIris(Path irisConfig) throws IOException {
        Properties p = new Properties();
        if (Files.exists(irisConfig)) {
            try (Reader r = Files.newBufferedReader(irisConfig)) {
                p.load(r);
            }
        }
        String current = p.getProperty("shaderPack", "");
        if (!current.isEmpty() && !current.equals(PACK)) {
            return; // respect an existing choice
        }
        p.setProperty("shaderPack", PACK);
        p.setProperty("enableShaders", "true");
        Files.createDirectories(irisConfig.getParent());
        try (Writer w = Files.newBufferedWriter(irisConfig)) {
            p.store(w, "Updated by Project Wilderness (first install of Wilderness Shaders)");
        }
        WildernessMod.LOGGER.info("Selected Wilderness Shaders in Iris");
    }

    private static void copyTree(Path src, Path dst) throws IOException {
        Files.walkFileTree(src, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                Files.createDirectories(dst.resolve(src.relativize(dir).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.copy(file, dst.resolve(src.relativize(file).toString()), StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
