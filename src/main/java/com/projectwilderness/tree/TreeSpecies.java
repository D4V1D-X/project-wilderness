package com.projectwilderness.tree;

import java.util.Locale;

/**
 * Every realistic tree species in Project Wilderness. Each species owns its own bark, wood,
 * foliage, sapling and branch blocks (registered in {@link com.projectwilderness.registry.ModBlocks}).
 */
public enum TreeSpecies {
    OAK(true, false, 0x3F5F22),
    BIRCH(true, false, 0x7C9A33),
    MAPLE(true, false, 0x557A24),
    PINE(true, true, 0x2E4A24),
    SPRUCE(true, true, 0x22402E),
    CEDAR(true, true, 0x3B5A28),
    REDWOOD(true, true, 0x2C4A24),
    DEAD(false, false, 0x777066);

    private final boolean hasFoliage;
    private final boolean conifer;
    private final int foliageColor;

    TreeSpecies(boolean hasFoliage, boolean conifer, int foliageColor) {
        this.hasFoliage = hasFoliage;
        this.conifer = conifer;
        this.foliageColor = foliageColor;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean hasFoliage() {
        return hasFoliage;
    }

    public boolean isConifer() {
        return conifer;
    }

    public boolean hasSapling() {
        return hasFoliage;
    }

    /** Average foliage colour, used for falling-leaf particles and map colour. */
    public int foliageColor() {
        return foliageColor;
    }
}
