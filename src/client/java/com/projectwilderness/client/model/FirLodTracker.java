package com.projectwilderness.client.model;

import com.projectwilderness.WildernessMod;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;

/**
 * Distance-based level of detail for the 3D fir trees.
 * <p>Chunk meshes are static, so LOD is decided per 16x16x16 section when it is meshed, and this
 * tracker remembers which sections contain firs and at which LOD they were built. Twice a second it
 * compares that with the current camera distance and re-meshes only sections that changed band.
 * Bands (blocks, scaled by the 3D Tree Detail setting): LOD0 &lt; 24, LOD1 &lt; 56, LOD2 &lt; 112, LOD3 billboards beyond.</p>
 */
public final class FirLodTracker {
    private FirLodTracker() {
    }

    /** What kind of model asks: trees switch detail later than grass. */
    public enum Kind { TREE, GRASS }

    /** Section -> distance bucket it was meshed in (the union of all kinds' LOD thresholds). */
    private static final Map<Long, Integer> BUILT = new ConcurrentHashMap<>();
    private static final double[] TREE_BANDS = {24, 56, 112};
    private static final double[] GRASS_BANDS = {16, 36, 72};
    private static final double[] ALL_BANDS = {16, 24, 36, 56, 72, 112};
    private static volatile double camX, camY, camZ;
    private static int tick;

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FirLodTracker::tick);
    }

    private static double scale() {
        return switch (WildernessMod.CONFIG.treeModelLod) {
            case 0 -> 1.7;   // ultra
            case 1 -> 1.0;   // high
            default -> 0.55; // low
        };
    }

    private static int band(double dist, double[] bands) {
        double s = scale();
        for (int i = 0; i < bands.length; i++) {
            if (dist < bands[i] * s) {
                return i;
            }
        }
        return bands.length;
    }

    static int lodFor(double dist, Kind kind) {
        return band(dist, kind == Kind.GRASS ? GRASS_BANDS : TREE_BANDS);
    }

    static int bucketFor(double dist) {
        return band(dist, ALL_BANDS);
    }

    private static double distToSection(long section) {
        double cx = (SectionPos.x(section) << 4) + 8, cy = (SectionPos.y(section) << 4) + 8, cz = (SectionPos.z(section) << 4) + 8;
        double dx = cx - camX, dy = (cy - camY) * 0.5, dz = cz - camZ;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Called from chunk meshing threads for every fir block. */
    static int lodForBlock(BlockPos pos, Kind kind) {
        long section = SectionPos.asLong(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
        double d = distToSection(section);
        BUILT.put(section, bucketFor(d));
        return lodFor(d, kind);
    }

    /** Forces every fir section to re-mesh (after the detail setting changes). */
    public static void invalidateAll() {
        Minecraft mc = Minecraft.getInstance();
        for (long s : BUILT.keySet()) {
            mc.levelRenderer.setSectionDirty(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
        }
    }

    private static void tick(Minecraft mc) {
        Camera cam = mc.gameRenderer.getMainCamera();
        if (mc.level == null || cam == null) {
            BUILT.clear();
            return;
        }
        Vec3 p = cam.getPosition();
        camX = p.x;
        camY = p.y;
        camZ = p.z;
        if (++tick % 10 != 0) {
            return;
        }
        double forget = (mc.options.getEffectiveRenderDistance() + 3) * 16.0;
        Iterator<Map.Entry<Long, Integer>> it = BUILT.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, Integer> e = it.next();
            long s = e.getKey();
            double d = distToSection(s);
            if (d > forget) {
                it.remove();
                continue;
            }
            int want = bucketFor(d);
            if (want != e.getValue()) {
                e.setValue(want);
                mc.levelRenderer.setSectionDirty(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
            }
        }
    }
}
