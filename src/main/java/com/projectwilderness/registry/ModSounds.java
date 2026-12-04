package com.projectwilderness.registry;

import com.projectwilderness.WildernessMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

public final class ModSounds {
    private ModSounds() {
    }

    public static final SoundEvent WIND_TREES = create("ambient.wind_trees");
    public static final SoundEvent RAIN_LEAVES = create("ambient.rain_leaves");
    public static final SoundEvent CRICKETS = create("ambient.crickets");
    public static final SoundEvent BIRD = create("ambient.bird");
    public static final SoundEvent OWL = create("ambient.owl");
    public static final SoundEvent AMBIENT_CREAK = create("ambient.tree_creak");
    public static final SoundEvent BRANCH_SNAP = create("ambient.branch_snap");
    public static final SoundEvent TREE_CHOP = create("tree.chop");
    public static final SoundEvent TREE_CREAK = create("tree.creak");
    public static final SoundEvent TREE_FALL = create("tree.fall");
    public static final SoundEvent DEER_AMBIENT = create("entity.deer.ambient");
    public static final SoundEvent DEER_HURT = create("entity.deer.hurt");
    public static final SoundEvent BEAR_AMBIENT = create("entity.bear.ambient");
    public static final SoundEvent BEAR_ANGRY = create("entity.bear.angry");
    public static final SoundEvent DRINK = create("player.drink");

    private static SoundEvent create(String name) {
        return SoundEvent.createVariableRangeEvent(WildernessMod.id(name));
    }

    public static void init() {
        for (SoundEvent e : new SoundEvent[]{WIND_TREES, RAIN_LEAVES, CRICKETS, BIRD, OWL, AMBIENT_CREAK, BRANCH_SNAP, TREE_CHOP,
                TREE_CREAK, TREE_FALL, DEER_AMBIENT, DEER_HURT, BEAR_AMBIENT, BEAR_ANGRY, DRINK}) {
            Registry.register(BuiltInRegistries.SOUND_EVENT, e.getLocation(), e);
        }
    }
}
