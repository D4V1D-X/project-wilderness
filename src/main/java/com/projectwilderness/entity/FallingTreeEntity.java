package com.projectwilderness.entity;

import com.projectwilderness.block.BranchBlock;
import com.projectwilderness.felling.TreeFeller;
import com.projectwilderness.registry.ModSounds;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A felled tree in mid-fall. Holds the tree's blocks (relative to the hinge at the cut), rotates them
 * around the hinge with gravity-like acceleration (synchronised to every client through entity data),
 * and on impact lays the trunk down as a fallen log, scatters branches/foliage as drops and particles,
 * and damages anything it lands on.
 */
public class FallingTreeEntity extends Entity {
    public record Part(BlockPos rel, BlockState state) {
    }

    private static final EntityDataAccessor<CompoundTag> DATA = SynchedEntityData.defineId(FallingTreeEntity.class, EntityDataSerializers.COMPOUND_TAG);

    /** Total fall duration in ticks (scaled by tree height so tall trees fall slower, like real ones). */
    private int fallTicks = 50;
    private List<Part> cachedParts = Collections.emptyList();
    private CompoundTag cachedFrom;

    public FallingTreeEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA, new CompoundTag());
    }

    public void setup(BlockPos hinge, Direction fall, List<Part> parts) {
        setPos(hinge.getX() + 0.5, hinge.getY(), hinge.getZ() + 0.5);
        int height = 0;
        int[] packed = new int[parts.size() * 2];
        for (int i = 0; i < parts.size(); i++) {
            Part p = parts.get(i);
            height = Math.max(height, p.rel().getY());
            packed[i * 2] = pack(p.rel());
            packed[i * 2 + 1] = Block.getId(p.state());
        }
        CompoundTag tag = new CompoundTag();
        tag.put("parts", new IntArrayTag(packed));
        tag.putInt("fall", fall.get3DDataValue());
        tag.putInt("hx", hinge.getX());
        tag.putInt("hy", hinge.getY());
        tag.putInt("hz", hinge.getZ());
        tag.putInt("ticks", Mth.clamp(28 + height, 30, 80));
        entityData.set(DATA, tag);
    }

    private static int pack(BlockPos rel) {
        return ((rel.getX() + 512) & 1023) << 20 | ((rel.getY() + 512) & 1023) << 10 | ((rel.getZ() + 512) & 1023);
    }

    private static BlockPos unpack(int v) {
        return new BlockPos(((v >> 20) & 1023) - 512, ((v >> 10) & 1023) - 512, (v & 1023) - 512);
    }

    public List<Part> parts() {
        CompoundTag tag = entityData.get(DATA);
        if (tag != cachedFrom) {
            cachedFrom = tag;
            int[] arr = tag.getIntArray("parts");
            List<Part> list = new ArrayList<>(arr.length / 2);
            for (int i = 0; i + 1 < arr.length; i += 2) {
                list.add(new Part(unpack(arr[i]), Block.stateById(arr[i + 1])));
            }
            cachedParts = list;
            fallTicks = tag.contains("ticks") ? tag.getInt("ticks") : 50;
        }
        return cachedParts;
    }

    public Direction fallDirection() {
        return Direction.from3DDataValue(entityData.get(DATA).getInt("fall"));
    }

    public BlockPos hinge() {
        CompoundTag t = entityData.get(DATA);
        return new BlockPos(t.getInt("hx"), t.getInt("hy"), t.getInt("hz"));
    }

    public int fallTicks() {
        parts();
        return fallTicks;
    }

    /** Topple angle in radians (0 = upright, PI/2 = flat) with an accelerating fall and a small bounce. */
    public float angle(float partialTick) {
        float t = (tickCount + partialTick) / fallTicks();
        if (t >= 1f) {
            float b = Math.min(1f, (t - 1f) * 6f);
            return Mth.HALF_PI - Mth.sin(b * Mth.PI) * 0.05f;
        }
        // starts slowly (hinge still holding), then accelerates
        float eased = t * t * (1.6f - 0.6f * t);
        return Mth.HALF_PI * eased;
    }

    @Override
    public void tick() {
        super.tick();
        List<Part> parts = parts();
        if (parts.isEmpty()) {
            if (!level().isClientSide && tickCount > 5) {
                discard();
            }
            return;
        }
        if (level().isClientSide) {
            if (tickCount == fallTicks()) {
                impactParticles(parts);
            }
            return;
        }
        if (tickCount == fallTicks() / 2) {
            level().playSound(null, hinge(), ModSounds.TREE_CREAK, SoundSource.BLOCKS, 1.4f, 0.75f);
        }
        if (tickCount == fallTicks()) {
            land((ServerLevel) level(), parts);
        }
        if (tickCount >= fallTicks() + 8) {
            discard();
        }
    }

    private void impactParticles(List<Part> parts) {
        Direction fall = fallDirection();
        BlockPos hinge = hinge();
        int n = 0;
        for (Part p : parts) {
            if (n++ % 3 != 0) {
                continue;
            }
            BlockPos at = hinge.offset(TreeFeller.rotate(p.rel(), fall));
            level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, p.state()), at.getX() + random.nextDouble(),
                    at.getY() + 0.5, at.getZ() + random.nextDouble(), 0, 0.1, 0);
        }
    }

    private void land(ServerLevel level, List<Part> parts) {
        Direction fall = fallDirection();
        BlockPos hinge = hinge();
        int sticks = 0;
        int saplingRolls = 0;
        List<ItemStack> drops = new ArrayList<>();
        for (Part p : parts) {
            BlockState s = p.state();
            BlockPos target = hinge.offset(TreeFeller.rotate(p.rel(), fall));
            if (s.getBlock() instanceof com.projectwilderness.block.FirTreeBlock) {
                // 3D model trees break apart into logs and sticks where they land
                int slice = s.getValue(com.projectwilderness.block.FirTreeBlock.SLICE);
                if (slice % 2 == 0 && slice < 12) {
                    drops.add(new ItemStack(com.projectwilderness.registry.ModBlocks.log(com.projectwilderness.tree.TreeSpecies.SPRUCE)));
                }
                sticks += 2;
                saplingRolls += 20;
                continue;
            }
            if (s.getBlock() instanceof LeavesBlock) {
                saplingRolls++;
                if (random.nextFloat() < 0.04f) {
                    sticks++;
                }
                continue;
            }
            boolean thick = !(s.getBlock() instanceof BranchBlock) || s.getValue(BranchBlock.RADIUS) >= 4;
            if (!thick) {
                if (random.nextFloat() < 0.35f) {
                    sticks++;
                }
                continue;
            }
            BlockState rotated = rotateState(s, fall);
            BlockState existing = level.getBlockState(target);
            if (existing.isAir() || existing.canBeReplaced() || existing.getBlock() instanceof LeavesBlock) {
                level.setBlock(target, rotated, Block.UPDATE_ALL);
            } else {
                drops.add(new ItemStack(s.getBlock().asItem()));
            }
        }
        // a few saplings and sticks from the crown
        for (int i = 0; i < saplingRolls / 120 + 1; i++) {
            BlockState leaf = parts.get(parts.size() - 1).state();
            if (random.nextFloat() < 0.6f && leaf.getBlock() instanceof LeavesBlock) {
                Block.getDrops(leaf, level, hinge, null).forEach(drops::add);
            }
        }
        if (sticks > 0) {
            drops.add(new ItemStack(Items.STICK, Math.min(64, sticks)));
        }
        int height = 0;
        for (Part p : parts) {
            height = Math.max(height, p.rel().getY());
        }
        Vec3 dir = new Vec3(fall.getStepX(), 0, fall.getStepZ());
        for (ItemStack stack : drops) {
            Vec3 at = Vec3.atCenterOf(hinge).add(dir.scale(random.nextDouble() * Math.max(2, height))).add(0, 1, 0);
            level.addFreshEntity(new ItemEntity(level, at.x, at.y, at.z, stack));
        }
        // crush whatever stood in the way
        AABB hit = new AABB(hinge).expandTowards(dir.scale(height)).inflate(1.5, 1, 1.5);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, hit)) {
            e.hurt(level.damageSources().fallingBlock(this), Math.min(20f, 4f + height * 0.6f));
        }
        level.playSound(null, hinge.relative(fall, Math.max(2, height / 2)), ModSounds.TREE_FALL, SoundSource.BLOCKS, 2.5f,
                0.8f + random.nextFloat() * 0.2f);
    }

    private static BlockState rotateState(BlockState s, Direction fall) {
        if (s.hasProperty(RotatedPillarBlock.AXIS)) {
            Direction.Axis a = s.getValue(RotatedPillarBlock.AXIS);
            Direction.Axis na = a == Direction.Axis.Y ? fall.getAxis() : a == fall.getAxis() ? Direction.Axis.Y : a;
            return s.setValue(RotatedPillarBlock.AXIS, na);
        }
        if (s.getBlock() instanceof BranchBlock) {
            BlockState out = s;
            for (Direction d : Direction.values()) {
                out = out.setValue(BranchBlock.CONNECTIONS.get(TreeFeller.rotate(d, fall)), s.getValue(BranchBlock.CONNECTIONS.get(d)));
            }
            return out;
        }
        return s;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("tree")) {
            entityData.set(DATA, tag.getCompound("tree"));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.put("tree", entityData.get(DATA));
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 256 * 256;
    }
}
