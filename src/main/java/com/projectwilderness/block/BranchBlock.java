package com.projectwilderness.block;

import com.projectwilderness.tree.TreeSpecies;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A round-ish branch segment whose thickness ({@link #RADIUS}, in pixels, 1..7) and connections
 * (six directional booleans) are chosen by the procedural tree generator. Rendered with octagonal
 * multipart models, so trees get naturally tapering trunks and limbs instead of 1x1 columns.
 */
public class BranchBlock extends Block {
    public static final IntegerProperty RADIUS = IntegerProperty.create("radius", 1, 7);
    public static final Map<Direction, BooleanProperty> CONNECTIONS = PipeBlock.PROPERTY_BY_DIRECTION;

    private static final Map<Integer, VoxelShape> SHAPE_CACHE = new ConcurrentHashMap<>();

    private final TreeSpecies species;

    public BranchBlock(TreeSpecies species, Properties properties) {
        super(properties);
        this.species = species;
        BlockState def = this.stateDefinition.any().setValue(RADIUS, 4);
        for (BooleanProperty p : CONNECTIONS.values()) {
            def = def.setValue(p, false);
        }
        registerDefaultState(def);
    }

    public TreeSpecies species() {
        return species;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(RADIUS);
        CONNECTIONS.values().forEach(builder::add);
    }

    /** Whether a neighbouring block is something a branch can attach to. */
    public static boolean isWoody(BlockState state) {
        return state.getBlock() instanceof BranchBlock
                || state.getBlock() instanceof RotatedPillarBlock && state.is(net.minecraft.tags.BlockTags.LOGS);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState state = defaultBlockState().setValue(RADIUS, ctx.getPlayer() != null && ctx.getPlayer().isShiftKeyDown() ? 2 : 4);
        BlockGetter level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        Direction clicked = ctx.getClickedFace().getOpposite();
        for (Direction d : Direction.values()) {
            BlockState n = level.getBlockState(pos.relative(d));
            if (d == clicked && isWoody(n) || n.getBlock() instanceof BranchBlock && n.getValue(CONNECTIONS.get(d.getOpposite()))) {
                state = state.setValue(CONNECTIONS.get(d), true);
            }
        }
        if (isWoody(level.getBlockState(pos.relative(clicked)))) {
            state = state.setValue(CONNECTIONS.get(clicked), true);
        }
        return state;
    }

    /**
     * Connections are only ever removed by neighbour updates (when the neighbour stops being wood),
     * never added, so the generator's topology survives block updates.
     */
    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        BooleanProperty prop = CONNECTIONS.get(dir);
        if (state.getValue(prop) && !isWoody(neighbor)) {
            return state.setValue(prop, false);
        }
        return state;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shapeFor(state);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(RADIUS) <= 3;
    }

    public static VoxelShape shapeFor(BlockState state) {
        int r = state.getValue(RADIUS);
        int key = r;
        int bit = 8;
        for (Direction d : Direction.values()) {
            if (state.getValue(CONNECTIONS.get(d))) {
                key |= bit;
            }
            bit <<= 1;
        }
        return SHAPE_CACHE.computeIfAbsent(key, k -> buildShape(state, r));
    }

    private static VoxelShape buildShape(BlockState state, int r) {
        double lo = 8 - r, hi = 8 + r;
        VoxelShape shape = Block.box(lo, lo, lo, hi, hi, hi);
        for (Direction d : Direction.values()) {
            if (!state.getValue(CONNECTIONS.get(d))) {
                continue;
            }
            VoxelShape arm = switch (d) {
                case UP -> Block.box(lo, hi, lo, hi, 16, hi);
                case DOWN -> Block.box(lo, 0, lo, hi, lo, hi);
                case NORTH -> Block.box(lo, lo, 0, hi, hi, lo);
                case SOUTH -> Block.box(lo, lo, hi, hi, hi, 16);
                case WEST -> Block.box(0, lo, lo, lo, hi, hi);
                case EAST -> Block.box(hi, lo, lo, 16, hi, hi);
            };
            shape = Shapes.or(shape, arm);
        }
        return shape.optimize();
    }
}
