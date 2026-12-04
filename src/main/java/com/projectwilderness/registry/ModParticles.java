package com.projectwilderness.registry;

import com.projectwilderness.WildernessMod;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;

public final class ModParticles {
    private ModParticles() {
    }

    public static final SimpleParticleType LEAF_OAK = FabricParticleTypes.simple();
    public static final SimpleParticleType LEAF_BIRCH = FabricParticleTypes.simple();
    public static final SimpleParticleType LEAF_MAPLE = FabricParticleTypes.simple();
    public static final SimpleParticleType NEEDLE = FabricParticleTypes.simple();
    public static final SimpleParticleType WOOD_CHIP = FabricParticleTypes.simple();

    public static void init() {
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, WildernessMod.id("leaf_oak"), LEAF_OAK);
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, WildernessMod.id("leaf_birch"), LEAF_BIRCH);
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, WildernessMod.id("leaf_maple"), LEAF_MAPLE);
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, WildernessMod.id("needle"), NEEDLE);
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, WildernessMod.id("wood_chip"), WOOD_CHIP);
    }
}
