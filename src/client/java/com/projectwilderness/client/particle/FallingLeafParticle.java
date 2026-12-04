package com.projectwilderness.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/**
 * A leaf (or needle) that tumbles down with a pendulum flutter, drifts with the wind
 * and settles on the ground for a moment before fading.
 */
public class FallingLeafParticle extends TextureSheetParticle {
    private final float spinSpeed;
    private final double swayPhase;
    private final double swayAmp;
    private int groundTicks;

    protected FallingLeafParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites, int color, boolean needle) {
        super(level, x, y, z);
        pickSprite(sprites);
        float shade = 0.8f + random.nextFloat() * 0.35f;
        rCol = ((color >> 16) & 255) / 255f * shade;
        gCol = ((color >> 8) & 255) / 255f * shade;
        bCol = (color & 255) / 255f * shade;
        quadSize = needle ? 0.06f + random.nextFloat() * 0.03f : 0.09f + random.nextFloat() * 0.05f;
        lifetime = 300 + random.nextInt(200);
        gravity = needle ? 0.012f : 0.006f;
        spinSpeed = (random.nextFloat() - 0.5f) * 0.25f;
        swayPhase = random.nextDouble() * Math.PI * 2;
        swayAmp = needle ? 0.01 : 0.035;
        roll = random.nextFloat() * Mth.TWO_PI;
        hasPhysics = true;
        friction = 0.96f;
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        oRoll = roll;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        if (onGround) {
            groundTicks++;
            if (groundTicks > 120) {
                alpha = Math.max(0, alpha - 0.02f);
                if (alpha <= 0) {
                    remove();
                }
            }
            return;
        }
        double wind = 0.012 + (level.isRaining() ? 0.02 : 0) + level.getRainLevel(1f) * 0.02;
        double t = age * 0.12 + swayPhase;
        xd += Math.cos(t) * swayAmp + wind * 0.15;
        zd += Math.sin(t * 0.7) * swayAmp * 0.6 + wind * 0.05;
        yd -= gravity;
        roll += spinSpeed * (float) Math.cos(t);
        move(xd, yd, zd);
        xd *= friction * 0.9;
        yd *= 0.88;
        zd *= friction * 0.9;
        if (level.getFluidState(BlockPos.containing(x, y, z)).isEmpty() == false) {
            yd = 0;
            xd *= 0.5;
            zd *= 0.5;
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;
        private final int color;
        private final boolean needle;

        public Provider(SpriteSet sprites, int color, boolean needle) {
            this.sprites = sprites;
            this.color = color;
            this.needle = needle;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double vx, double vy, double vz) {
            return new FallingLeafParticle(level, x, y, z, sprites, color, needle);
        }
    }
}
