package com.projectwilderness.entity.ai;

import com.projectwilderness.entity.WildAnimal;
import java.util.EnumSet;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

/** Stand still with the head down, nibbling at the ground for a few seconds. */
public class GrazeGoal<T extends PathfinderMob & WildAnimal> extends Goal {
    private final T mob;
    private int ticks;

    public GrazeGoal(T mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        if (mob.animalState() != WildAnimal.STATE_NORMAL || !mob.onGround() || mob.getRandom().nextInt(mob.isBaby() ? 90 : 160) != 0) {
            return false;
        }
        return mob.level().getBlockState(mob.blockPosition().below()).is(BlockTags.DIRT);
    }

    @Override
    public void start() {
        ticks = 60 + mob.getRandom().nextInt(100);
        mob.getNavigation().stop();
        mob.setAnimalState(WildAnimal.STATE_GRAZING);
    }

    @Override
    public boolean canContinueToUse() {
        return ticks > 0 && mob.getLastHurtByMob() == null;
    }

    @Override
    public void tick() {
        ticks--;
    }

    @Override
    public void stop() {
        mob.setAnimalState(WildAnimal.STATE_NORMAL);
    }
}
