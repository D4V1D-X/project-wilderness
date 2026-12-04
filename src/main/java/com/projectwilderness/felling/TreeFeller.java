package com.projectwilderness.felling;

import com.projectwilderness.WildernessMod;
import com.projectwilderness.block.BranchBlock;
import com.projectwilderness.entity.FallingTreeEntity;
import com.projectwilderness.registry.ModEntities;
import com.projectwilderness.registry.ModSounds;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Cutting through the trunk of a natural tree with an axe fells the whole tree: everything above
 * the cut is lifted into a {@link FallingTreeEntity} that topples away from the player, while
 * the stump and roots stay in the ground. Sneaking chops a single block as in vanilla.
 * Player-built log structures are left alone (a tree must carry natural, non-persistent foliage).
 */
public final class TreeFeller {
    private TreeFeller() {
    }

    private static final int MAX_WOOD = 4000;
    private static final int MAX_LEAVES = 9000;

    public static void register() {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (!(level instanceof ServerLevel server) || !WildernessMod.CONFIG.treeFelling) {
                return true;
            }
            if (player.isShiftKeyDown() || !(player.getMainHandItem().getItem() instanceof AxeItem) || !isWood(state)) {
                return true;
            }
            return !tryFell(server, player, pos, state);
        });
    }

    public static boolean isWood(BlockState s) {
        return s.getBlock() instanceof BranchBlock || s.is(BlockTags.LOGS) || s.getBlock() instanceof com.projectwilderness.block.FirTreeBlock;
    }

    private static boolean isNaturalLeaves(BlockState s) {
        return s.getBlock() instanceof LeavesBlock && !s.getValue(LeavesBlock.PERSISTENT);
    }

    /** Returns true if the tree was felled (the normal block break is then cancelled). */
    public static boolean tryFell(ServerLevel level, Player player, BlockPos cut, BlockState cutState) {
        int cutY = cut.getY();
        LongOpenHashSet wood = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        // seed with wood above and beside the cut, never below it (stump & roots stay)
        for (Direction d : Direction.values()) {
            if (d == Direction.DOWN) {
                continue;
            }
            BlockPos n = cut.relative(d);
            if (isWood(level.getBlockState(n))) {
                wood.add(n.asLong());
                queue.enqueue(n.asLong());
            }
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        while (!queue.isEmpty() && wood.size() < MAX_WOOD) {
            BlockPos p = BlockPos.of(queue.dequeueLong());
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        m.set(p.getX() + dx, p.getY() + dy, p.getZ() + dz);
                        if (m.getY() < cutY || m.equals(cut) || Math.abs(m.getX() - cut.getX()) > 24 || Math.abs(m.getZ() - cut.getZ()) > 24) {
                            continue;
                        }
                        long k = m.asLong();
                        if (!wood.contains(k) && isWood(level.getBlockState(m))) {
                            wood.add(k);
                            queue.enqueue(k);
                        }
                    }
                }
            }
        }
        if (wood.size() < 2 || wood.size() >= MAX_WOOD) {
            return false;
        }
        // foliage attached to the felled wood
        LongOpenHashSet leaves = new LongOpenHashSet();
        LongArrayFIFOQueue lq = new LongArrayFIFOQueue();
        for (long k : wood) {
            BlockPos p = BlockPos.of(k);
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                long nk = n.asLong();
                if (!leaves.contains(nk) && isNaturalLeaves(level.getBlockState(n))) {
                    leaves.add(nk);
                    lq.enqueue(nk);
                }
            }
        }
        while (!lq.isEmpty() && leaves.size() < MAX_LEAVES) {
            BlockPos p = BlockPos.of(lq.dequeueLong());
            int dist = level.getBlockState(p).getValue(LeavesBlock.DISTANCE);
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                long nk = n.asLong();
                if (leaves.contains(nk)) {
                    continue;
                }
                BlockState ns = level.getBlockState(n);
                if (isNaturalLeaves(ns) && ns.getValue(LeavesBlock.DISTANCE) > dist) {
                    leaves.add(nk);
                    lq.enqueue(nk);
                }
            }
        }
        boolean modelTree = level.getBlockState(cut).getBlock() instanceof com.projectwilderness.block.FirTreeBlock;
        if (leaves.size() < 8 && !modelTree) {
            return false; // no natural canopy: probably a player build
        }

        // fall direction: away from the player, snapped to a cardinal direction
        Vec3 away = new Vec3(cut.getX() + 0.5 - player.getX(), 0, cut.getZ() + 0.5 - player.getZ());
        if (away.lengthSqr() < 0.01) {
            away = player.getLookAngle();
        }
        Direction fall = Direction.getNearest(away.x, 0, away.z);
        if (fall.getAxis() == Direction.Axis.Y) {
            fall = player.getDirection();
        }

        List<FallingTreeEntity.Part> parts = new ArrayList<>(wood.size() + leaves.size());
        for (long k : wood) {
            BlockPos p = BlockPos.of(k);
            parts.add(new FallingTreeEntity.Part(p.subtract(cut), level.getBlockState(p)));
        }
        for (long k : leaves) {
            BlockPos p = BlockPos.of(k);
            parts.add(new FallingTreeEntity.Part(p.subtract(cut), level.getBlockState(p)));
        }
        // remove the tree from the world without cascading neighbour updates
        for (FallingTreeEntity.Part part : parts) {
            level.setBlock(cut.offset(part.rel()), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        // the cut block itself drops normally
        level.destroyBlock(cut, true, player);
        player.getMainHandItem().hurtAndBreak(Math.min(8, 1 + wood.size() / 60), player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);

        FallingTreeEntity tree = new FallingTreeEntity(ModEntities.FALLING_TREE, level);
        tree.setup(cut, fall, parts);
        level.addFreshEntity(tree);
        level.playSound(null, cut, ModSounds.TREE_CREAK, SoundSource.BLOCKS, 1.6f, 0.9f + level.random.nextFloat() * 0.2f);
        return true;
    }

    /** Rotates a direction by the 90 degree topple: up becomes the fall direction, the fall direction becomes down. */
    public static Direction rotate(Direction d, Direction fall) {
        if (d == Direction.UP) {
            return fall;
        }
        if (d == fall) {
            return Direction.DOWN;
        }
        if (d == Direction.DOWN) {
            return fall.getOpposite();
        }
        if (d == fall.getOpposite()) {
            return Direction.UP;
        }
        return d;
    }

    public static BlockPos rotate(BlockPos rel, Direction fall) {
        int along = rel.getX() * fall.getStepX() + rel.getZ() * fall.getStepZ();
        int up = rel.getY();
        // component perpendicular to the fall direction (horizontal) stays put
        int px = rel.getX() - along * fall.getStepX();
        int pz = rel.getZ() - along * fall.getStepZ();
        // up -> fall, fall -> down; the hinge is the trunk edge on the fall side, which shifts everything one block out
        return new BlockPos(px + (up + 1) * fall.getStepX(), -along, pz + (up + 1) * fall.getStepZ());
    }

    public static boolean levelIsClient(Level level) {
        return level.isClientSide;
    }
}
