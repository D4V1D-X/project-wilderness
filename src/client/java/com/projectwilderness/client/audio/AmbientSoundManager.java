package com.projectwilderness.client.audio;

import com.projectwilderness.WildernessMod;
import com.projectwilderness.block.BranchBlock;
import com.projectwilderness.registry.ModSounds;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Environment-aware forest soundscape. Samples the surroundings once a second (canopy density,
 * open sky, time, weather, water, depth) and cross-fades looping beds (wind in the trees, rain on
 * leaves, night insects), while scheduling positional one-shots in the trees around the player
 * (birdsong by day, owls at night, creaking trunks and snapping branches in wind).
 */
public final class AmbientSoundManager {
    private AmbientSoundManager() {
    }

    private static Loop wind;
    private static Loop rain;
    private static Loop crickets;
    private static float forest;
    private static float openSky;
    private static int nextBird = 60;
    private static int nextOwl = 200;
    private static int nextCreak = 120;
    private static int tick;

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(AmbientSoundManager::tick);
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        Level level = mc.level;
        RandomSource r = level.random;
        tick++;
        if (tick % 20 == 0) {
            sample(mc);
        }
        double vol = WildernessMod.CONFIG.ambientVolume;
        long time = level.getDayTime() % 24000L;
        boolean night = time > 13000 && time < 23000;
        boolean underwater = mc.player.isUnderWater();
        float rainLevel = level.getRainLevel(1f);
        float muffle = underwater ? 0.15f : 1f;

        float windTarget = (float) ((0.12f + forest * 0.55f + rainLevel * 0.35f) * openSky * vol * muffle);
        float rainTarget = (float) (rainLevel * (0.35f + forest * 0.65f) * openSky * vol * muffle);
        float cricketTarget = (float) ((night && rainLevel < 0.2f ? 0.45f * (0.4f + forest * 0.6f) : 0f) * openSky * vol * muffle);
        wind = drive(mc, wind, ModSounds.WIND_TREES, windTarget);
        rain = drive(mc, rain, ModSounds.RAIN_LEAVES, rainTarget);
        crickets = drive(mc, crickets, ModSounds.CRICKETS, cricketTarget);

        if (vol <= 0 || openSky < 0.2f || underwater) {
            return;
        }
        // daytime birdsong, mostly in the morning, silent in heavy rain
        if (!night && rainLevel < 0.5f && --nextBird <= 0) {
            float morning = time < 3000 ? 1.6f : 1f;
            nextBird = (int) ((60 + r.nextInt(200)) / (0.3f + forest * morning));
            playInTrees(mc, ModSounds.BIRD, 0.5f + r.nextFloat() * 0.4f, 0.9f + r.nextFloat() * 0.25f);
        }
        if (night && --nextOwl <= 0) {
            nextOwl = 500 + r.nextInt(900);
            if (forest > 0.25f) {
                playInTrees(mc, ModSounds.OWL, 0.6f, 0.95f + r.nextFloat() * 0.1f);
            }
        }
        if (--nextCreak <= 0) {
            float windy = 0.2f + rainLevel * 0.8f + (level.isThundering() ? 0.6f : 0f);
            nextCreak = (int) ((200 + r.nextInt(500)) / windy);
            if (forest > 0.35f) {
                playInTrees(mc, r.nextFloat() < 0.6f ? ModSounds.AMBIENT_CREAK : ModSounds.BRANCH_SNAP, 0.35f + windy * 0.3f,
                        0.8f + r.nextFloat() * 0.3f);
            }
        }
    }

    /** Estimates canopy density (0..1) and exposure to open sky (0..1) around the player. */
    private static void sample(Minecraft mc) {
        Level level = mc.level;
        BlockPos p = mc.player.blockPosition();
        RandomSource r = level.random;
        int hits = 0;
        int samples = 48;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < samples; i++) {
            m.set(p.getX() + r.nextInt(25) - 12, p.getY() + 2 + r.nextInt(22), p.getZ() + r.nextInt(25) - 12);
            BlockState s = level.getBlockState(m);
            if (s.getBlock() instanceof LeavesBlock || s.getBlock() instanceof BranchBlock || s.is(BlockTags.LOGS)) {
                hits++;
            }
        }
        // 3D fir trees: count trunks around the player (their canopy is a mesh, not blocks)
        int firs = 0;
        for (int dx = -12; dx <= 12; dx += 2) {
            for (int dz = -12; dz <= 12; dz += 2) {
                m.set(p.getX() + dx, p.getY() + 3, p.getZ() + dz);
                if (level.getBlockState(m).getBlock() instanceof com.projectwilderness.block.FirTreeBlock) {
                    firs++;
                }
            }
        }
        float target = Mth.clamp(hits / (samples * 0.22f) + firs / 10f, 0f, 1f);
        forest = Mth.lerp(0.35f, forest, target);
        int sky = level.getBrightness(LightLayer.SKY, p.above());
        openSky = Mth.lerp(0.4f, openSky, Mth.clamp((sky - 4) / 8f, 0f, 1f));
    }

    private static void playInTrees(Minecraft mc, SoundEvent event, float volume, float pitch) {
        RandomSource r = mc.level.random;
        double ang = r.nextDouble() * Math.PI * 2;
        double dist = 8 + r.nextDouble() * 22;
        double x = mc.player.getX() + Math.cos(ang) * dist;
        double z = mc.player.getZ() + Math.sin(ang) * dist;
        double y = mc.player.getY() + 4 + r.nextDouble() * 12;
        float v = (float) (volume * WildernessMod.CONFIG.ambientVolume);
        mc.getSoundManager().play(new SimpleSoundInstance(event, SoundSource.AMBIENT, v, pitch, r, x, y, z));
    }

    private static Loop drive(Minecraft mc, Loop loop, SoundEvent event, float target) {
        if (loop != null && loop.isStopped()) {
            loop = null;
        }
        if (loop == null) {
            if (target < 0.02f) {
                return null;
            }
            loop = new Loop(event);
            mc.getSoundManager().play(loop);
        }
        loop.target = target;
        return loop;
    }

    /** A looping, non-positional bed whose volume eases toward a target and stops itself when silent. */
    static final class Loop extends AbstractTickableSoundInstance {
        float target;

        Loop(SoundEvent event) {
            super(event, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01f;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        @Override
        public void tick() {
            volume = Mth.lerp(0.04f, volume, target);
            if (target < 0.02f && volume < 0.02f) {
                stop();
            }
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }
}
