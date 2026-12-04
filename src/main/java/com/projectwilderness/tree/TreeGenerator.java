package com.projectwilderness.tree;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

/**
 * Procedural tree shapes. Every species has its own growth algorithm (trunk taper, fork height,
 * limb angles, whorls, droop, crown silhouette, roots, foliage distribution). Trees are grown as
 * continuous polylines with per-step wander and gravity/phototropism, then voxelised by {@link TreeBuilder}.
 */
public final class TreeGenerator {
    private TreeGenerator() {
    }

    /** One node along a grown limb. */
    public record Node(Vec3 pos, Vec3 dir, double radius, double t) {
    }

    public enum Form { MATURE, YOUNG, SNAG, FALLEN }

    // ------------------------------------------------------------------------------------
    // Entry points
    // ------------------------------------------------------------------------------------

    /** Grows a tree from a sapling or command. scale 1 = mature, ~0.4 = young. */
    public static boolean growTree(LevelAccessor level, BlockPos base, TreeSpecies species, RandomSource random, double scale) {
        TreeBuilder b = build(species, base, random, scale, scale < 0.7 ? Form.YOUNG : Form.MATURE);
        if (!b.hasRoomAt(level, base, Math.max(3, (int) (6 * scale)))) {
            return false;
        }
        BlockState ground = level.getBlockState(base.below());
        if (!ground.is(BlockTags.DIRT) && !ground.is(BlockTags.SAND)) {
            return false;
        }
        return b.place(level, null) > 0;
    }

    public static int place(LevelAccessor level, BlockPos base, TreeSpecies species, RandomSource random, double scale, Form form,
                            BoundingBox writable) {
        TreeBuilder b = form == Form.FALLEN ? buildFallen(level, species, base, random) : build(species, base, random, scale, form);
        if (b == null) {
            return 0;
        }
        return b.place(level, writable);
    }

    public static TreeBuilder build(TreeSpecies species, BlockPos base, RandomSource r, double scale, Form form) {
        TreeSpecies woodSpecies = species;
        TreeBuilder b = new TreeBuilder(form == Form.SNAG ? TreeSpecies.DEAD : woodSpecies);
        b.setOrigin(base, r.nextDouble() * Math.PI * 2);
        Vec3 o = new Vec3(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
        if (form == Form.SNAG) {
            snag(b, o, r, scale);
            return b;
        }
        switch (species) {
            case OAK -> broadleaf(b, o, r, scale, BroadParams.OAK);
            case MAPLE -> broadleaf(b, o, r, scale, BroadParams.MAPLE);
            case BIRCH -> birch(b, o, r, scale);
            case PINE -> pine(b, o, r, scale);
            case SPRUCE -> spruce(b, o, r, scale);
            case CEDAR -> cedar(b, o, r, scale);
            case REDWOOD -> redwood(b, o, r, scale);
            case DEAD -> snag(b, o, r, scale);
        }
        return b;
    }

    // ------------------------------------------------------------------------------------
    // Limb growth primitive
    // ------------------------------------------------------------------------------------

    /**
     * Grows a limb as a polyline. wander: random direction change per block; gravity: positive droops,
     * negative bends upward towards light. Returns the nodes so children can sprout from them.
     */
    static List<Node> limb(TreeBuilder b, Vec3 start, Vec3 dir, double length, double r0, double r1,
                           double wander, double gravity, RandomSource r) {
        return limb(b, start, dir, length, r0, r1, wander, gravity, r, false);
    }

    static List<Node> limb(TreeBuilder b, Vec3 start, Vec3 dir, double length, double r0, double r1,
                           double wander, double gravity, RandomSource r, boolean root) {
        List<Node> nodes = new ArrayList<>();
        Vec3 p = start;
        Vec3 d = dir.normalize();
        double step = 0.8;
        int steps = Math.max(1, (int) Math.ceil(length / step));
        nodes.add(new Node(p, d, r0, 0));
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            d = d.add(randomUnit(r).scale(wander)).add(0, -gravity, 0).normalize();
            Vec3 np = p.add(d.scale(length / steps));
            double ra = Mth.lerp((double) (i - 1) / steps, r0, r1);
            double rb = Mth.lerp(t, r0, r1);
            b.segment(p, np, ra, rb, root);
            p = np;
            nodes.add(new Node(p, d, rb, t));
        }
        return nodes;
    }

    static Vec3 randomUnit(RandomSource r) {
        double z = r.nextDouble() * 2 - 1;
        double a = r.nextDouble() * Math.PI * 2;
        double s = Math.sqrt(1 - z * z);
        return new Vec3(Math.cos(a) * s, z, Math.sin(a) * s);
    }

    /** Direction with the given azimuth and angle away from vertical (radians). */
    static Vec3 polar(double azimuth, double tilt) {
        return new Vec3(Math.cos(azimuth) * Math.sin(tilt), Math.cos(tilt), Math.sin(azimuth) * Math.sin(tilt));
    }

    static double range(RandomSource r, double a, double b) {
        return a + r.nextDouble() * (b - a);
    }

    static void roots(TreeBuilder b, Vec3 o, RandomSource r, double trunkR, int count) {
        if (trunkR < 0.3) {
            return;
        }
        double a0 = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < count; i++) {
            double az = a0 + i * (Math.PI * 2 / count) + range(r, -0.3, 0.3);
            Vec3 dir = new Vec3(Math.cos(az), -0.28, Math.sin(az));
            double len = trunkR * range(r, 3.0, 5.5) + 1.0;
            Vec3 start = o.add(Math.cos(az) * trunkR * 0.4, range(r, 0.3, 0.8), Math.sin(az) * trunkR * 0.4);
            limb(b, start, dir, len, trunkR * range(r, 0.5, 0.65), 0.05, 0.18, 0.12, r, true);
        }
    }

    /** Small dead stubs / twigs along the bare lower trunk. */
    static void stubs(TreeBuilder b, Vec3 base, double fromY, double toY, double trunkR, RandomSource r, int count) {
        for (int i = 0; i < count; i++) {
            double y = range(r, fromY, toY);
            double az = r.nextDouble() * Math.PI * 2;
            Vec3 s = base.add(0, y, 0);
            limb(b, s, polar(az, range(r, 1.2, 1.7)), trunkR + range(r, 0.6, 1.6), 0.07, 0.04, 0.2, 0.05, r);
        }
    }

    // ------------------------------------------------------------------------------------
    // Broadleaf: oak / maple
    // ------------------------------------------------------------------------------------

    enum BroadParams {
        //       height       trunkR        fork        tilt(deg)   limbs  crown blob   wander
        OAK(9, 16, 0.50, 0.95, 0.30, 0.48, 38, 68, 3, 5, 2.2, 3.0, 0.22),
        MAPLE(12, 19, 0.42, 0.78, 0.45, 0.60, 22, 45, 3, 5, 2.5, 3.2, 0.16);

        final double hMin, hMax, rMin, rMax, forkMin, forkMax, tiltMin, tiltMax, blobMin, blobMax, wander;
        final int limbsMin, limbsMax;

        BroadParams(double hMin, double hMax, double rMin, double rMax, double forkMin, double forkMax, double tiltMin,
                    double tiltMax, int limbsMin, int limbsMax, double blobMin, double blobMax, double wander) {
            this.hMin = hMin;
            this.hMax = hMax;
            this.rMin = rMin;
            this.rMax = rMax;
            this.forkMin = forkMin;
            this.forkMax = forkMax;
            this.tiltMin = Math.toRadians(tiltMin);
            this.tiltMax = Math.toRadians(tiltMax);
            this.limbsMin = limbsMin;
            this.limbsMax = limbsMax;
            this.blobMin = blobMin;
            this.blobMax = blobMax;
            this.wander = wander;
        }
    }

    static void broadleaf(TreeBuilder b, Vec3 o, RandomSource r, double s, BroadParams p) {
        double h = range(r, p.hMin, p.hMax) * s;
        double trunkR = Math.max(0.12, range(r, p.rMin, p.rMax) * s);
        // occasionally an ancient giant with a multi-block trunk
        if (s >= 0.95 && r.nextFloat() < 0.12) {
            h *= 1.3;
            trunkR *= 1.7;
        }
        double fork = h * range(r, p.forkMin, p.forkMax);
        Vec3 lean = new Vec3(range(r, -0.12, 0.12), 1, range(r, -0.12, 0.12));
        List<Node> trunk = limb(b, o, lean, fork, trunkR * 1.12, trunkR * 0.82, 0.05, -0.02, r);
        Vec3 top = trunk.get(trunk.size() - 1).pos();
        roots(b, o, r, trunkR, 4 + r.nextInt(3));
        stubs(b, o, 1.5, fork * 0.9, trunkR, r, s > 0.7 ? 2 + r.nextInt(3) : 0);

        int limbs = p.limbsMin + r.nextInt(p.limbsMax - p.limbsMin + 1);
        double az0 = r.nextDouble() * Math.PI * 2;
        double remaining = h - fork;
        // continuing leader
        List<Node> leader = limb(b, top, new Vec3(range(r, -0.15, 0.15), 1, range(r, -0.15, 0.15)), remaining * 0.9,
                trunkR * 0.6, 0.06, p.wander, -0.03, r);
        subdivide(b, leader, r, s, p, 2, remaining * 0.55);
        for (int i = 0; i < limbs; i++) {
            double az = az0 + i * (Math.PI * 2 / limbs) + range(r, -0.4, 0.4);
            double tilt = range(r, p.tiltMin, p.tiltMax);
            Vec3 start = trunk.get(Math.max(0, trunk.size() - 1 - r.nextInt(2))).pos();
            double len = remaining * range(r, 0.75, 1.0) + 2 * s;
            List<Node> l = limb(b, start, polar(az, tilt), len, trunkR * range(r, 0.45, 0.6), 0.06, p.wander, -0.04, r);
            subdivide(b, l, r, s, p, 2, len * 0.6);
        }
    }

    private static void subdivide(TreeBuilder b, List<Node> parent, RandomSource r, double s, BroadParams p, int depth, double len) {
        Node tip = parent.get(parent.size() - 1);
        double blob = range(r, p.blobMin, p.blobMax) * Math.max(0.55, s);
        b.foliage(tip.pos(), blob, blob * 0.72, blob, 0.78, r);
        if (depth <= 0 || len < 1.2) {
            return;
        }
        int children = 2 + r.nextInt(2);
        for (int i = 0; i < children; i++) {
            int idx = Math.min(parent.size() - 1, (int) (parent.size() * range(r, 0.35, 0.85)));
            Node n = parent.get(idx);
            Vec3 side = n.dir().cross(randomUnit(r)).normalize();
            Vec3 dir = n.dir().scale(0.55).add(side.scale(0.8)).add(0, 0.25, 0).normalize();
            List<Node> c = limb(b, n.pos(), dir, len * range(r, 0.6, 1.0), Math.max(0.05, n.radius() * 0.65), 0.05,
                    p.wander * 1.3, -0.05, r);
            subdivide(b, c, r, s, p, depth - 1, len * 0.6);
        }
    }

    // ------------------------------------------------------------------------------------
    // Birch: slender white trunk, many short ascending twigs, airy crown
    // ------------------------------------------------------------------------------------

    static void birch(TreeBuilder b, Vec3 o, RandomSource r, double s) {
        double h = range(r, 12, 19) * s;
        double trunkR = Math.max(0.1, range(r, 0.24, 0.36) * s);
        boolean twin = s > 0.7 && r.nextFloat() < 0.25;
        int stems = twin ? 2 : 1;
        for (int k = 0; k < stems; k++) {
            Vec3 lean = new Vec3(range(r, -0.06, 0.06) + (twin ? (k == 0 ? 0.12 : -0.12) : 0), 1, range(r, -0.06, 0.06));
            List<Node> trunk = limb(b, o, lean, h * (k == 0 ? 1 : 0.85), trunkR, 0.05, 0.012, -0.01, r);
            int n = trunk.size();
            for (int i = (int) (n * 0.35); i < n; i++) {
                Node node = trunk.get(i);
                if (r.nextFloat() > 0.65) {
                    continue;
                }
                double rel = node.t();
                double len = (1 - rel) * 4.0 * s + 1.0;
                double az = r.nextDouble() * Math.PI * 2;
                List<Node> br = limb(b, node.pos(), polar(az, range(r, 0.5, 0.95)), len, 0.07, 0.04, 0.25, -0.06, r);
                for (Node bn : br) {
                    if (bn.t() > 0.3) {
                        double bl = range(r, 1.1, 1.7) * Math.max(0.6, s);
                        b.foliage(bn.pos(), bl, bl * 0.8, bl, 0.7, r);
                    }
                }
            }
            Node top = trunk.get(n - 1);
            b.foliage(top.pos(), 1.6 * Math.max(0.6, s), 2.0, 1.6 * Math.max(0.6, s), 0.75, r);
        }
    }

    // ------------------------------------------------------------------------------------
    // Pine: very tall straight trunk, bare lower bole, irregular crown of horizontal limbs
    // ------------------------------------------------------------------------------------

    static void pine(TreeBuilder b, Vec3 o, RandomSource r, double s) {
        double h = range(r, 20, 31) * s;
        double trunkR = Math.max(0.12, range(r, 0.42, 0.72) * s);
        List<Node> trunk = limb(b, o, new Vec3(range(r, -0.05, 0.05), 1, range(r, -0.05, 0.05)), h, trunkR * 1.1, 0.07, 0.025, -0.01, r);
        roots(b, o, r, trunkR, 4 + r.nextInt(2));
        double crownStart = range(r, 0.55, 0.7);
        stubs(b, o, h * 0.2, h * crownStart, trunkR, r, (int) (6 * s));
        double y = h * crownStart;
        while (y < h - 1) {
            double rel = (y - h * crownStart) / (h * (1 - crownStart));
            int whorl = 2 + r.nextInt(3);
            double az0 = r.nextDouble() * Math.PI * 2;
            Node at = nodeAtHeight(trunk, o.y + y);
            for (int i = 0; i < whorl; i++) {
                if (r.nextFloat() < 0.25) {
                    continue;
                }
                double az = az0 + i * (Math.PI * 2 / whorl) + range(r, -0.5, 0.5);
                double len = (Mth.lerp(rel, range(r, 3.5, 5.5), 1.2)) * Math.max(0.5, s);
                List<Node> br = limb(b, at.pos(), polar(az, range(r, Math.toRadians(70), Math.toRadians(95))), len,
                        Math.max(0.06, at.radius() * 0.45), 0.05, 0.22, 0.02, r);
                // pines carry their needles in clumps at the branch ends, with an up-turned tip
                Node tip = br.get(br.size() - 1);
                double clump = range(r, 1.3, 2.0) * Math.max(0.6, s);
                b.foliage(tip.pos().add(0, 0.4, 0), clump * 1.1, clump * 0.65, clump * 1.1, 0.72, r);
                if (br.size() > 3) {
                    Node mid = br.get(br.size() / 2);
                    b.foliage(mid.pos().add(0, 0.3, 0), clump * 0.8, clump * 0.5, clump * 0.8, 0.55, r);
                }
            }
            y += range(r, 1.1, 2.1);
        }
        Node top = trunk.get(trunk.size() - 1);
        b.foliage(top.pos(), 1.6, 2.2, 1.6, 0.8, r);
    }

    // ------------------------------------------------------------------------------------
    // Spruce: dense regular whorls, drooping layered foliage, narrow cone to the ground
    // ------------------------------------------------------------------------------------

    static void spruce(TreeBuilder b, Vec3 o, RandomSource r, double s) {
        double h = range(r, 15, 27) * s;
        double trunkR = Math.max(0.1, range(r, 0.34, 0.6) * s);
        List<Node> trunk = limb(b, o, new Vec3(range(r, -0.04, 0.04), 1, range(r, -0.04, 0.04)), h, trunkR * 1.1, 0.05, 0.02, -0.01, r);
        roots(b, o, r, trunkR, 4);
        double maxLen = range(r, 3.6, 5.2) * Math.max(0.45, s);
        double y = h * range(r, 0.08, 0.16);
        double crownBase = y;
        while (y < h - 0.8) {
            double rel = (y - crownBase) / (h - crownBase);
            Node at = nodeAtHeight(trunk, o.y + y);
            int whorl = 4 + r.nextInt(2);
            double az0 = r.nextDouble() * Math.PI * 2;
            double len = maxLen * Math.pow(1 - rel, 0.9) + 0.6;
            for (int i = 0; i < whorl; i++) {
                double az = az0 + i * (Math.PI * 2 / whorl) + range(r, -0.3, 0.3);
                List<Node> br = limb(b, at.pos(), polar(az, Math.toRadians(range(r, 92, 108))), len * range(r, 0.85, 1.1),
                        Math.max(0.05, at.radius() * 0.4), 0.04, 0.1, 0.09, r);
                for (int k = 1; k < br.size(); k++) {
                    Node bn = br.get(k);
                    double f = 1.0 + (1 - bn.t()) * 0.3;
                    b.foliage(bn.pos().add(0, -0.15, 0), f * 1.1, 0.55, f * 1.1, 0.75, r);
                }
            }
            y += range(r, 0.9, 1.3);
        }
        Node top = trunk.get(trunk.size() - 1);
        b.foliage(top.pos().add(0, -0.5, 0), 0.9, 1.8, 0.9, 0.9, r);
    }

    // ------------------------------------------------------------------------------------
    // Cedar: buttressed trunk, irregular cone, flat sprays, sometimes a forked leader
    // ------------------------------------------------------------------------------------

    static void cedar(TreeBuilder b, Vec3 o, RandomSource r, double s) {
        double h = range(r, 14, 22) * s;
        double trunkR = Math.max(0.12, range(r, 0.5, 0.9) * s);
        List<Node> trunk = limb(b, o, new Vec3(range(r, -0.1, 0.1), 1, range(r, -0.1, 0.1)), h, trunkR * 1.25, 0.06, 0.06, -0.02, r);
        roots(b, o, r, trunkR, 5 + r.nextInt(3));
        if (s > 0.8 && r.nextFloat() < 0.3) {
            Node fork = nodeAtHeight(trunk, o.y + h * 0.6);
            List<Node> second = limb(b, fork.pos(), new Vec3(range(r, -0.4, 0.4), 1, range(r, -0.4, 0.4)), h * 0.38,
                    fork.radius() * 0.7, 0.06, 0.08, -0.03, r);
            b.foliage(second.get(second.size() - 1).pos(), 1.6, 2.0, 1.6, 0.75, r);
        }
        double maxLen = range(r, 3.5, 5.0) * Math.max(0.45, s);
        double y = h * range(r, 0.15, 0.25);
        double crownBase = y;
        while (y < h - 1) {
            double rel = (y - crownBase) / (h - crownBase);
            Node at = nodeAtHeight(trunk, o.y + y);
            double az = r.nextDouble() * Math.PI * 2;
            double len = maxLen * Math.pow(1 - rel, 0.8) + 0.8 + range(r, -0.8, 1.2);
            List<Node> br = limb(b, at.pos(), polar(az, Math.toRadians(range(r, 65, 95))), len,
                    Math.max(0.06, at.radius() * 0.45), 0.04, 0.3, 0.05, r);
            for (int k = br.size() / 3; k < br.size(); k++) {
                Node bn = br.get(k);
                b.foliage(bn.pos(), 1.5, 0.75, 1.5, 0.7, r);
            }
            y += range(r, 0.5, 1.2);
        }
        b.foliage(trunk.get(trunk.size() - 1).pos(), 1.3, 1.8, 1.3, 0.8, r);
    }

    // ------------------------------------------------------------------------------------
    // Redwood: giant flared multi-block trunk, crown only in the top half, short drooping limbs
    // ------------------------------------------------------------------------------------

    static void redwood(TreeBuilder b, Vec3 o, RandomSource r, double s) {
        double h = range(r, 34, 54) * s;
        double trunkR = Math.max(0.15, range(r, 1.3, 2.1) * s);
        // flared base
        limb(b, o.add(0, -0.5, 0), new Vec3(0, 1, 0), 3.0 * Math.max(0.4, s), trunkR * 1.45, trunkR * 1.05, 0.0, 0, r);
        List<Node> trunk = limb(b, o.add(0, 2.5 * Math.max(0.4, s), 0), new Vec3(range(r, -0.03, 0.03), 1, range(r, -0.03, 0.03)),
                h, trunkR, 0.08, 0.015, -0.01, r);
        roots(b, o, r, trunkR, 6 + r.nextInt(3));
        double crownStart = range(r, 0.45, 0.6);
        stubs(b, o, h * 0.3, h * crownStart, trunkR, r, (int) (8 * s));
        double y = h * crownStart;
        while (y < h - 1) {
            double rel = (y - h * crownStart) / (h * (1 - crownStart));
            Node at = nodeAtHeight(trunk, o.y + y);
            double az = r.nextDouble() * Math.PI * 2;
            double len = Mth.lerp(rel, range(r, 4.0, 6.5), 1.2) * Math.max(0.5, s);
            List<Node> br = limb(b, at.pos(), polar(az, Math.toRadians(range(r, 80, 110))), len + at.radius(),
                    Math.max(0.07, Math.min(0.4, at.radius() * 0.3)), 0.05, 0.15, 0.08, r);
            for (int k = Math.max(1, br.size() / 3); k < br.size(); k++) {
                Node bn = br.get(k);
                b.foliage(bn.pos().add(0, -0.2, 0), 1.4, 0.8, 1.4, 0.72, r);
            }
            y += range(r, 0.6, 1.3);
        }
        b.foliage(trunk.get(trunk.size() - 1).pos(), 1.8, 2.4, 1.8, 0.8, r);
    }

    // ------------------------------------------------------------------------------------
    // Dead snag: broken top, a few bare jagged limbs
    // ------------------------------------------------------------------------------------

    static void snag(TreeBuilder b, Vec3 o, RandomSource r, double s) {
        double h = range(r, 6, 16) * s;
        double trunkR = Math.max(0.12, range(r, 0.35, 0.65) * s);
        Vec3 lean = new Vec3(range(r, -0.25, 0.25), 1, range(r, -0.25, 0.25));
        List<Node> trunk = limb(b, o, lean, h, trunkR * 1.1, trunkR * 0.55, 0.08, 0.0, r);
        roots(b, o, r, trunkR, 3 + r.nextInt(3));
        int limbs = 2 + r.nextInt(4);
        for (int i = 0; i < limbs; i++) {
            Node at = trunk.get(Math.max(1, (int) (trunk.size() * range(r, 0.35, 0.95))));
            double len = range(r, 1.5, 4.5) * Math.max(0.5, s);
            List<Node> br = limb(b, at.pos(), polar(r.nextDouble() * Math.PI * 2, range(r, 0.6, 1.5)), len,
                    Math.max(0.06, at.radius() * 0.4), 0.05, 0.35, 0.0, r);
            if (r.nextFloat() < 0.5 && br.size() > 2) {
                Node bn = br.get(br.size() / 2);
                limb(b, bn.pos(), polar(r.nextDouble() * Math.PI * 2, range(r, 0.4, 1.2)), len * 0.5, 0.06, 0.04, 0.4, 0, r);
            }
        }
    }

    // ------------------------------------------------------------------------------------
    // Fallen trunk lying on the forest floor
    // ------------------------------------------------------------------------------------

    static TreeBuilder buildFallen(LevelAccessor level, TreeSpecies species, BlockPos base, RandomSource r) {
        TreeSpecies wood = r.nextFloat() < 0.4 ? TreeSpecies.DEAD : species;
        TreeBuilder b = new TreeBuilder(wood);
        b.setOrigin(base, r.nextDouble() * 6);
        double az = r.nextDouble() * Math.PI * 2;
        double len = range(r, 5, 12);
        double rad = range(r, 0.3, 0.62);
        Vec3 dir = new Vec3(Math.cos(az), 0, Math.sin(az));
        // follow the terrain: reject if the ground under the log varies too much
        int y0 = base.getY();
        for (double t = 0; t <= len; t += 1) {
            BlockPos p = BlockPos.containing(base.getX() + 0.5 + dir.x * t, y0, base.getZ() + 0.5 + dir.z * t);
            int gy = surfaceY(level, p, y0);
            if (Math.abs(gy - y0) > 1) {
                return null;
            }
        }
        Vec3 a = new Vec3(base.getX() + 0.5, y0 + Math.max(rad, 0.3), base.getZ() + 0.5);
        Vec3 bb = a.add(dir.scale(len)).add(0, range(r, -0.3, 0.3), 0);
        b.segment(a, bb, rad * 1.1, rad * 0.85);
        // a few snapped side branches
        int stubs = 1 + r.nextInt(3);
        for (int i = 0; i < stubs; i++) {
            Vec3 at = a.add(dir.scale(len * range(r, 0.3, 0.9)));
            Vec3 sd = new Vec3(-dir.z * (r.nextBoolean() ? 1 : -1), range(r, 0.1, 0.8), dir.x).normalize();
            limb(b, at, sd, range(r, 1, 2.5), 0.08, 0.05, 0.2, 0.05, r);
        }
        // upturned root plate at the base end
        if (r.nextFloat() < 0.6) {
            for (int i = 0; i < 4; i++) {
                Vec3 rd = dir.scale(-0.6).add(randomUnit(r).scale(0.7)).normalize();
                limb(b, a, rd, range(r, 1.2, 2.4), rad * 0.5, 0.05, 0.3, 0.0, r);
            }
        }
        return b;
    }

    static int surfaceY(LevelAccessor level, BlockPos p, int guess) {
        BlockPos.MutableBlockPos m = p.mutable().setY(guess + 3);
        for (int i = 0; i < 8; i++) {
            if (!TreeBuilder.canReplace(level.getBlockState(m), false, false)) {
                return m.getY() + 1;
            }
            m.move(0, -1, 0);
        }
        return guess - 10;
    }

    static Node nodeAtHeight(List<Node> trunk, double y) {
        Node best = trunk.get(0);
        for (Node n : trunk) {
            if (Math.abs(n.pos().y - y) < Math.abs(best.pos().y - y)) {
                best = n;
            }
        }
        return best;
    }
}
