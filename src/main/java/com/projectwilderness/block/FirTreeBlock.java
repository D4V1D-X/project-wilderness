package com.projectwilderness.block;

import com.projectwilderness.tree.FirTreeData;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One 1-block layer of a full 3D fir tree model (from the LOLIPOP fir pack). A tree is a vertical
 * column of these blocks, slice 0 at the ground; each block renders the part of the mesh that lies
 * in its layer, so the tree is culled, lit and shadowed piece by piece like normal terrain.
 * Collision is the trunk only - you can push through the branches.
 */
public class FirTreeBlock extends Block {
    public static final IntegerProperty SLICE = IntegerProperty.create("slice", 0, 15);
    /** Model rotation in 90 degree steps, so 9 meshes give 36 distinct trees. */
    public static final IntegerProperty ROT = IntegerProperty.create("rot", 0, 3);
    private static final ConcurrentHashMap<Integer, VoxelShape> SHAPES = new ConcurrentHashMap<>();

    private final int tree;

    public FirTreeBlock(int tree, Properties properties) {
        super(properties);
        this.tree = tree;
        registerDefaultState(stateDefinition.any().setValue(SLICE, 0).setValue(ROT, 0));
    }

    public int tree() {
        return tree;
    }

    public static final int[] LARGE = {0, 1, 2};
    public static final int[] MEDIUM = {3, 4, 5};
    public static final int[] SMALL = {6, 7, 8};

    /** Picks a fir model from a size class. */
    public static FirTreeBlock pick(int[] sizeClass, net.minecraft.util.RandomSource random) {
        return com.projectwilderness.registry.ModBlocks.FIR_TREES.get(sizeClass[random.nextInt(sizeClass.length)]);
    }

    public int slices() {
        return FirTreeData.SLICES[tree];
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SLICE, ROT);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        int slice = state.getValue(SLICE);
        return SHAPES.computeIfAbsent(tree * 16 + slice, k -> {
            float[] radii = FirTreeData.TRUNK_RADIUS[tree];
            float r = slice < radii.length ? radii[slice] : 0f;
            if (r <= 0.01f) {
                r = 0.08f;
            }
            double px = Math.max(1.0, r * 16.0);
            return Block.box(8 - px, 0, 8 - px, 8 + px, 16, 8 + px);
        });
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        int slice = state.getValue(SLICE);
        if (slice == 0) {
            return !level.getBlockState(pos.below()).isAir();
        }
        BlockState below = level.getBlockState(pos.below());
        return below.is(this) && below.getValue(SLICE) == slice - 1;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (dir == Direction.DOWN && !canSurvive(state, level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return state;
    }

    /** Places a whole tree as a column of slices. Returns false (placing nothing) if the column is blocked. */
    public boolean placeTree(LevelAccessor level, BlockPos base, net.minecraft.world.level.levelgen.structure.BoundingBox writable) {
        return placeTree(level, base, writable, Math.floorMod((int) base.asLong() * 31 + base.getX(), 4));
    }

    public boolean placeTree(LevelAccessor level, BlockPos base, net.minecraft.world.level.levelgen.structure.BoundingBox writable, int rot) {
        int n = slices();
        if (base.getY() + n >= level.getMaxBuildHeight()) {
            return false;
        }
        for (int i = 0; i < n; i++) {
            BlockPos p = base.above(i);
            if (writable != null && !writable.isInside(p)) {
                return false;
            }
            BlockState s = level.getBlockState(p);
            if (!com.projectwilderness.tree.TreeBuilder.canReplace(s, false, false)) {
                return false;
            }
        }
        for (int i = 0; i < n; i++) {
            level.setBlock(base.above(i), defaultBlockState().setValue(SLICE, i).setValue(ROT, rot & 3), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        BlockPos below = base.below();
        if (level.getBlockState(below).is(Blocks.GRASS_BLOCK)) {
            level.setBlock(below, Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        return true;
    }

}
