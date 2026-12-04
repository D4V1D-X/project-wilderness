package com.projectwilderness.worldgen;

/** Small, deterministic, seedable 2D gradient noise with fBm helper (no allocation per sample). */
public final class Noise2D {
    private final long seed;

    public Noise2D(long seed) {
        this.seed = seed * 0x9E3779B97F4A7C15L + 0x632BE59BD9B4E019L;
    }

    private double grad(int ix, int iy, double dx, double dy) {
        long h = seed ^ (ix * 0x8DA6B343L) ^ (iy * 0xD8163841L);
        h = (h ^ (h >>> 29)) * 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        double a = (h & 0xFFFF) / 65536.0 * Math.PI * 2;
        return Math.cos(a) * dx + Math.sin(a) * dy;
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    /** Gradient noise in roughly [-1, 1]. */
    public double sample(double x, double y) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        double fx = x - x0, fy = y - y0;
        double u = fade(fx), v = fade(fy);
        double n00 = grad(x0, y0, fx, fy);
        double n10 = grad(x0 + 1, y0, fx - 1, fy);
        double n01 = grad(x0, y0 + 1, fx, fy - 1);
        double n11 = grad(x0 + 1, y0 + 1, fx - 1, fy - 1);
        double a = n00 + u * (n10 - n00);
        double b = n01 + u * (n11 - n01);
        return (a + v * (b - a)) * 1.414;
    }

    /** Fractal noise mapped to [0, 1]. */
    public double fbm(double x, double y, int octaves) {
        double sum = 0, amp = 1, norm = 0, f = 1;
        for (int i = 0; i < octaves; i++) {
            sum += sample(x * f + i * 17.3, y * f - i * 9.1) * amp;
            norm += amp;
            amp *= 0.5;
            f *= 2.03;
        }
        return Math.max(0, Math.min(1, sum / norm * 0.5 + 0.5));
    }

    /** Hash in [0,1) for a block column, for cheap per-column randomness. */
    public double hash(int x, int z, int salt) {
        long h = seed + x * 0x27D4EB2F165667C5L + z * 0x165667B19E3779F9L + salt * 0x94D049BB133111EBL;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (h >>> 11) * 0x1.0p-53;
    }
}
