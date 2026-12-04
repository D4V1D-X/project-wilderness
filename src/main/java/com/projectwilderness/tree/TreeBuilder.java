package com.projectwilderness.tree;

import com.projectwilderness.block.BranchBlock;
import com.projectwilderness.registry.ModBlocks;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

/**
 * Collects a tree described as continuous geometry (tapered segments + foliage volumes) and
 * voxelises it into blocks:
 * <ul>
 *   <li>segments thicker than {@link #LOG_RADIUS} become full log blocks (multi-block trunks are filled discs)</li>
 *   <li>thinner segments become {@link BranchBlock}s whose pixel radius and face connections follow the geometry</li>
 *   <li>foliage volumes become leaves with correct vanilla decay distances</li>
 * </ul>
 * Uses a 3D DDA traversal so consecutive branch cells always share a face and therefore connect.
 */
public class TreeBuilder {
    public static final double LOG_RADIUS = 0.44;

    private final TreeSpecies species;
    private final Long2ByteOpenHashMap logs = new Long2ByteOpenHashMap();       // pos -> axis ordinal
    private final Long2IntOpenHashMap branches = new Long2IntOpenHashMap();     // pos -> radius | connection bits << 3
    private final LongOpenHashSet roots = new LongOpenHashSet();               // cells allowed to replace soil
    private final LongOpenHashSet leaves = new LongOpenHashSet();
    private BlockPos origin = BlockPos.ZERO;
    private double trunkLobePhase;

    public TreeBuilder(TreeSpecies species) {
        this.species = species;
    }

    public TreeSpecies species() {
        return species;
    }

    public void setOrigin(BlockPos origin, double lobePhase) {
        this.origin = origin;
        this.trunkLobePhase = lobePhase;
    }

    public boolean isEmpty() {
        return logs.isEmpty() && branches.isEmpty();
    }

    // ------------------------------------------------------------------------------------
    // Geometry input
    // ------------------------------------------------------------------------------------

    public void segment(Vec3 a, Vec3 b, double ra, double rb) {
        segment(a, b, ra, rb, false);
    }

    public void segment(Vec3 a, Vec3 b, double ra, double rb, boolean root) {
        Vec3 d = b.subtract(a);
        double len = d.length();
        if (len < 1e-4) {
            return;
        }
        Direction.Axis axis = dominantAxis(d);
        // Thick part: fill discs of logs along the segment.
        if (Math.max(ra, rb) >= LOG_RADIUS) {
            int steps = Math.max(1, (int) Math.ceil(len / 0.3));
            for (int i = 0; i <= steps; i++) {
                double t = (double) i / steps;
                double r = Mth.lerp(t, ra, rb);
                if (r >= LOG_RADIUS) {
                    fillDisc(a.add(d.scale(t)), d.scale(1.0 / len), r, axis, root);
                }
            }
        }
        // Thin part (or the thin tip of a thick segment): DDA through cells.
        if (Math.min(ra, rb) < LOG_RADIUS) {
            traverse(a, b, ra, rb, root);
        }
    }

    public void foliage(Vec3 c, double rx, double ry, double rz, double density, net.minecraft.util.RandomSource random) {
        if (!species.hasFoliage()) {
            return;
        }
        int x0 = Mth.floor(c.x - rx - 1), x1 = Mth.floor(c.x + rx + 1);
        int y0 = Mth.floor(c.y - ry - 1), y1 = Mth.floor(c.y + ry + 1);
        int z0 = Mth.floor(c.z - rz - 1), z1 = Mth.floor(c.z + rz + 1);
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    double dx = (x + 0.5 - c.x) / rx, dy = (y + 0.5 - c.y) / ry, dz = (z + 0.5 - c.z) / rz;
                    double d = dx * dx + dy * dy + dz * dz;
                    double edge = 0.75 + random.nextDouble() * 0.5;
                    if (d > edge) {
                        continue;
                    }
                    // core is solid, the outer shell is broken up so light and sky show through
                    if (d > 0.35 && random.nextDouble() > density) {
                        continue;
                    }
                    leaves.add(BlockPos.asLong(x, y, z));
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------
    // Voxelisation
    // ------------------------------------------------------------------------------------

    private void fillDisc(Vec3 p, Vec3 dir, double r, Direction.Axis axis, boolean root) {
        int rr = Mth.ceil(r + 1);
        int cx = Mth.floor(p.x), cy = Mth.floor(p.y), cz = Mth.floor(p.z);
        for (int x = cx - rr; x <= cx + rr; x++) {
            for (int y = cy - rr; y <= cy + rr; y++) {
                for (int z = cz - rr; z <= cz + rr; z++) {
                    Vec3 v = new Vec3(x + 0.5 - p.x, y + 0.5 - p.y, z + 0.5 - p.z);
                    double along = v.dot(dir);
                    if (Math.abs(along) > 0.36) {
                        continue;
                    }
                    Vec3 perp = v.subtract(dir.scale(along));
                    double dist = perp.length();
                    // irregular, lobed cross-section for big trunks
                    double lobe = 1.0;
                    if (r > 0.9) {
                        double ang = Math.atan2(perp.z, perp.x);
                        lobe = 1.0 + 0.12 * Math.sin(ang * 3 + trunkLobePhase) + 0.06 * Math.sin(ang * 5 + trunkLobePhase * 2.3);
                    }
                    if (dist <= r * lobe + 0.12) {
                        long key = BlockPos.asLong(x, y, z);
                        logs.put(key, (byte) axis.ordinal());
                        if (root) {
                            roots.add(key);
                        }
                    }
                }
            }
        }
    }

    private void traverse(Vec3 a, Vec3 b, double ra, double rb, boolean root) {
        Vec3 d = b.subtract(a);
        double len = d.length();
        int x = Mth.floor(a.x), y = Mth.floor(a.y), z = Mth.floor(a.z);
        int ex = Mth.floor(b.x), ey = Mth.floor(b.y), ez = Mth.floor(b.z);
        int sx = d.x > 0 ? 1 : -1, sy = d.y > 0 ? 1 : -1, sz = d.z > 0 ? 1 : -1;
        double tdx = d.x == 0 ? Double.MAX_VALUE : Math.abs(1.0 / d.x);
        double tdy = d.y == 0 ? Double.MAX_VALUE : Math.abs(1.0 / d.y);
        double tdz = d.z == 0 ? Double.MAX_VALUE : Math.abs(1.0 / d.z);
        double tmx = d.x == 0 ? Double.MAX_VALUE : ((sx > 0 ? (x + 1 - a.x) : (a.x - x)) * tdx);
        double tmy = d.y == 0 ? Double.MAX_VALUE : ((sy > 0 ? (y + 1 - a.y) : (a.y - y)) * tdy);
        double tmz = d.z == 0 ? Double.MAX_VALUE : ((sz > 0 ? (z + 1 - a.z) : (a.z - z)) * tdz);
        double t = 0;
        long prev = Long.MIN_VALUE;
        Direction prevDir = null;
        int guard = 0;
        while (guard++ < 512) {
            double r = Mth.lerp(Math.min(1.0, t), ra, rb);
            long key = BlockPos.asLong(x, y, z);
            if (r < LOG_RADIUS || !logs.containsKey(key)) {
                int px = Mth.clamp((int) Math.round(r * 16.0), 1, 7);
                int cur = branches.getOrDefault(key, 0);
                int curR = cur & 7;
                int bits = cur >>> 3;
                if (prevDir != null) {
                    bits |= 1 << prevDir.getOpposite().ordinal();
                }
                branches.put(key, Math.max(curR, px) | (bits << 3));
                if (root) {
                    roots.add(key);
                }
            }
            if (prev != Long.MIN_VALUE && prevDir != null && branches.containsKey(prev)) {
                int pv = branches.get(prev);
                branches.put(prev, pv | (1 << (prevDir.ordinal() + 3)));
            }
            if (x == ex && y == ey && z == ez) {
                break;
            }
            prev = key;
            if (tmx < tmy && tmx < tmz) {
                x += sx;
                t = tmx;
                tmx += tdx;
                prevDir = sx > 0 ? Direction.EAST : Direction.WEST;
            } else if (tmy < tmz) {
                y += sy;
                t = tmy;
                tmy += tdy;
                prevDir = sy > 0 ? Direction.UP : Direction.DOWN;
            } else {
                z += sz;
                t = tmz;
                tmz += tdz;
                prevDir = sz > 0 ? Direction.SOUTH : Direction.NORTH;
            }
            if (t > 1.0 + 1e-6 && len > 0) {
                // numerical safety: stop once we have passed the end point
                break;
            }
        }
    }

    private static Direction.Axis dominantAxis(Vec3 d) {
        double ax = Math.abs(d.x), ay = Math.abs(d.y), az = Math.abs(d.z);
        if (ay >= ax && ay >= az) {
            return Direction.Axis.Y;
        }
        return ax >= az ? Direction.Axis.X : Direction.Axis.Z;
    }

    // ------------------------------------------------------------------------------------
    // Output
    // ------------------------------------------------------------------------------------

    /** Resolved block states (pos -> state) for the whole tree, before placement checks. */
    public Long2ObjectOpenHashMap<BlockState> resolve() {
        Long2ObjectOpenHashMap<BlockState> out = new Long2ObjectOpenHashMap<>();
        Block logBlock = ModBlocks.log(species);
        Block branchBlock = ModBlocks.branch(species);
        for (var e : logs.long2ByteEntrySet()) {
            Direction.Axis axis = Direction.Axis.values()[e.getByteValue()];
            out.put(e.getLongKey(), logBlock.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis));
        }
        for (var e : branches.long2IntEntrySet()) {
            long key = e.getLongKey();
            if (logs.containsKey(key)) {
                continue;
            }
            int v = e.getIntValue();
            BlockState st = branchBlock.defaultBlockState().setValue(BranchBlock.RADIUS, Mth.clamp(v & 7, 1, 7));
            int bits = v >>> 3;
            BlockPos p = BlockPos.of(key);
            for (Direction dir : Direction.values()) {
                if ((bits & (1 << dir.ordinal())) == 0) {
                    continue;
                }
                long nk = p.relative(dir).asLong();
                if (logs.containsKey(nk) || branches.containsKey(nk)) {
                    st = st.setValue(BranchBlock.CONNECTIONS.get(dir), true);
                }
            }
            out.put(key, st);
        }
        if (species.hasFoliage()) {
            Block leafBlock = ModBlocks.leaves(species);
            // Leaves need a valid vanilla decay distance (<= 6) or they would rot away on the first random tick.
            Long2IntOpenHashMap dist = new Long2IntOpenHashMap();
            LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
            for (long k : out.keySet()) {
                dist.put(k, 0);
                queue.enqueue(k);
            }
            while (!queue.isEmpty()) {
                long k = queue.dequeueLong();
                int dd = dist.get(k);
                if (dd >= 6) {
                    continue;
                }
                BlockPos p = BlockPos.of(k);
                for (Direction dir : Direction.values()) {
                    long nk = p.relative(dir).asLong();
                    if (leaves.contains(nk) && !dist.containsKey(nk)) {
                        dist.put(nk, dd + 1);
                        queue.enqueue(nk);
                    }
                }
            }
            for (long k : leaves) {
                if (out.containsKey(k) || !dist.containsKey(k)) {
                    continue;
                }
                out.put(k, leafBlock.defaultBlockState().setValue(LeavesBlock.DISTANCE, Math.max(1, dist.get(k))));
            }
        }
        return out;
    }

    /**
     * Places the tree. Wood can replace air, plants, snow and leaves; root cells may also replace soil.
     * Returns the number of wood blocks placed.
     */
    public int place(LevelAccessor level, BoundingBox writable) {
        Long2ObjectOpenHashMap<BlockState> states = resolve();
        int wood = 0;
        int minY = level.getMinBuildHeight();
        int maxY = level.getMaxBuildHeight() - 1;
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (var e : states.long2ObjectEntrySet()) {
            long key = e.getLongKey();
            mp.set(key);
            if (mp.getY() < minY || mp.getY() > maxY || writable != null && !writable.isInside(mp)) {
                continue;
            }
            BlockState target = e.getValue();
            BlockState existing = level.getBlockState(mp);
            boolean isLeaf = target.getBlock() instanceof LeavesBlock;
            if (!canReplace(existing, isLeaf, roots.contains(key))) {
                continue;
            }
            level.setBlock(mp, target, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            if (!isLeaf) {
                wood++;
                // keep the ground under the trunk as dirt so grass doesn't look odd under logs
                BlockPos below = mp.below();
                if (level.getBlockState(below).is(Blocks.GRASS_BLOCK)) {
                    level.setBlock(below, Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        return wood;
    }

    public static boolean canReplace(BlockState existing, boolean leaf, boolean root) {
        if (existing.isAir() || existing.is(BlockTags.REPLACEABLE_BY_TREES) || existing.is(Blocks.SNOW)) {
            return true;
        }
        if (existing.getBlock() instanceof LeavesBlock) {
            return !leaf;
        }
        if (root && !leaf) {
            return existing.is(BlockTags.DIRT) || existing.is(BlockTags.SAND) || existing.is(Blocks.GRAVEL);
        }
        return false;
    }

    /** True if every trunk cell just above the origin is free (used to reject saplings in caves etc). */
    public boolean hasRoomAt(LevelAccessor level, BlockPos base, int height) {
        for (int i = 1; i < height; i++) {
            BlockState s = level.getBlockState(base.above(i));
            if (!canReplace(s, false, false)) {
                return false;
            }
        }
        return true;
    }

    public BlockPos origin() {
        return origin;
    }
}
