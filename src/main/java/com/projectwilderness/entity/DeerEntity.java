package com.projectwilderness.entity;

import com.projectwilderness.entity.ai.GrazeGoal;
import com.projectwilderness.entity.ai.RestGoal;
import com.projectwilderness.registry.ModEntities;
import com.projectwilderness.registry.ModItems;
import com.projectwilderness.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import org.jetbrains.annotations.Nullable;

/**
 * Skittish forest deer: grazes, sleeps at night, keeps its distance from players (sneak to get
 * close), flees predators and bolts when hurt. Stags carry antlers.
 */
public class DeerEntity extends Animal implements WildAnimal {
    private static final EntityDataAccessor<Boolean> STAG = SynchedEntityData.defineId(DeerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> STATE = SynchedEntityData.defineId(DeerEntity.class, EntityDataSerializers.BYTE);

    private float graze, grazeO, sleep, sleepO;

    public DeerEntity(EntityType<? extends Animal> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createMobAttributes().add(Attributes.MAX_HEALTH, 14.0).add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STAG, false);
        builder.define(STATE, (byte) 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 2.3));
        goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Player.class, 14.0f, 1.7, 2.3,
                e -> !(e instanceof Player p) || !p.isCreative() && !(p.isCrouching() && distanceTo(p) > 5.0f)));
        goalSelector.addGoal(2, new AvoidEntityGoal<>(this, BearEntity.class, 18.0f, 1.8, 2.4));
        goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Wolf.class, 16.0f, 1.7, 2.3));
        goalSelector.addGoal(3, new BreedGoal(this, 1.0));
        goalSelector.addGoal(4, new TemptGoal(this, 1.1, this::isFood, false));
        goalSelector.addGoal(5, new FollowParentGoal(this, 1.1));
        goalSelector.addGoal(6, new GrazeGoal<>(this));
        goalSelector.addGoal(6, new RestGoal<>(this));
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.85));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 10.0f));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return stack.is(Items.APPLE) || stack.is(Items.WHEAT) || stack.is(ModItems.BLUEBERRIES);
    }

    public boolean isStag() {
        return entityData.get(STAG) && !isBaby();
    }

    @Override
    public byte animalState() {
        return entityData.get(STATE);
    }

    @Override
    public void setAnimalState(byte state) {
        entityData.set(STATE, state);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            grazeO = graze;
            sleepO = sleep;
            byte s = animalState();
            graze += ((s == STATE_GRAZING ? 1f : 0f) - graze) * 0.15f;
            sleep += ((s == STATE_SLEEPING ? 1f : 0f) - sleep) * 0.08f;
        }
    }

    public float grazeAmount(float partial) {
        return Mth.lerp(partial, grazeO, graze);
    }

    public float sleepAmount(float partial) {
        return Mth.lerp(partial, sleepO, sleep);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        setAnimalState(STATE_NORMAL);
        return super.hurt(source, amount);
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType type,
                                        @Nullable SpawnGroupData data) {
        entityData.set(STAG, random.nextFloat() < 0.4f);
        return super.finalizeSpawn(level, difficulty, type, data);
    }

    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        DeerEntity baby = ModEntities.DEER.create(level);
        if (baby != null) {
            baby.entityData.set(STAG, random.nextBoolean());
        }
        return baby;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Stag", entityData.get(STAG));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(STAG, tag.getBoolean("Stag"));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return animalState() == STATE_SLEEPING ? null : ModSounds.DEER_AMBIENT;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 500;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.DEER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.DEER_HURT;
    }

}
