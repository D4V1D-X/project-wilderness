package com.projectwilderness.entity;

import com.projectwilderness.entity.ai.RestGoal;
import com.projectwilderness.registry.ModSounds;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Brown bear: wanders and sleeps, ignores you at a distance, but if you come too close (or hit it)
 * it rears up on its hind legs with a roar as a warning, then charges.
 */
public class BearEntity extends Animal implements WildAnimal {
    private static final EntityDataAccessor<Byte> STATE = SynchedEntityData.defineId(BearEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> REARING = SynchedEntityData.defineId(BearEntity.class, EntityDataSerializers.BOOLEAN);

    private int rearTicks;
    private int warnCooldown;
    private float rear, rearO, sleep, sleepO;

    public BearEntity(EntityType<? extends Animal> type, Level level) {
        super(type, level);
        this.xpReward = 8;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createMobAttributes().add(Attributes.MAX_HEALTH, 40.0).add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.ATTACK_DAMAGE, 7.0).add(Attributes.FOLLOW_RANGE, 20.0).add(Attributes.KNOCKBACK_RESISTANCE, 0.5);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, (byte) 0);
        builder.define(REARING, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.45, true) {
            @Override
            public boolean canUse() {
                return rearTicks <= 0 && super.canUse();
            }
        });
        goalSelector.addGoal(5, new RestGoal<>(this));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12.0f));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                e -> e instanceof Player p && !p.isCreative() && !p.isSpectator() && distanceTo(p) < 6.5f && !(p.isCrouching() && distanceTo(p) > 4f)));
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        LivingEntity old = getTarget();
        super.setTarget(target);
        if (target != null && old == null && warnCooldown <= 0 && !level().isClientSide) {
            // warning display before charging
            rearTicks = 35;
            warnCooldown = 400;
            entityData.set(REARING, true);
            setAnimalState(STATE_NORMAL);
            level().playSound(null, blockPosition(), ModSounds.BEAR_ANGRY, SoundSource.HOSTILE, 2.0f, 0.9f + random.nextFloat() * 0.2f);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            if (warnCooldown > 0) {
                warnCooldown--;
            }
            if (rearTicks > 0) {
                rearTicks--;
                getNavigation().stop();
                if (getTarget() != null) {
                    getLookControl().setLookAt(getTarget(), 30f, 30f);
                }
                if (rearTicks == 0) {
                    entityData.set(REARING, false);
                }
            }
        } else {
            rearO = rear;
            sleepO = sleep;
            rear += ((entityData.get(REARING) ? 1f : 0f) - rear) * 0.2f;
            sleep += ((animalState() == STATE_SLEEPING ? 1f : 0f) - sleep) * 0.08f;
        }
    }

    public float rearAmount(float partial) {
        return Mth.lerp(partial, rearO, rear);
    }

    public float sleepAmount(float partial) {
        return Mth.lerp(partial, sleepO, sleep);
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
    public boolean hurt(DamageSource source, float amount) {
        setAnimalState(STATE_NORMAL);
        return super.hurt(source, amount);
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return null;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return animalState() == STATE_SLEEPING ? null : ModSounds.BEAR_AMBIENT;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 400;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.BEAR_ANGRY;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.BEAR_AMBIENT;
    }

    @Override
    protected float getSoundVolume() {
        return 1.4f;
    }
}
