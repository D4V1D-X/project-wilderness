package com.projectwilderness.entity.ai;

import com.projectwilderness.entity.WildAnimal;
import java.util.EnumSet;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

/** Lie down and sleep at night; startled awake by damage or by a player walking close (sneaking helps). */
public class RestGoal<T extends PathfinderMob & WildAnimal> extends Goal {
    private final T mob;
    private int ticks;

    public RestGoal(T mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    private boolean disturbed() {
        Player p = mob.level().getNearestPlayer(mob, 7.0);
        if (p != null && !p.isSpectator() && !(p.isCrouching() && mob.distanceTo(p) > 3.5)) {
            return true;
        }
        return mob.getLastHurtByMob() != null || mob.isInWater();
    }

    @Override
    public boolean canUse() {
        long t = mob.level().getDayTime() % 24000L;
        boolean night = t > 13000 && t < 23000;
        return night && mob.onGround() && mob.getRandom().nextInt(200) == 0 && !disturbed();
    }

    @Override
    public void start() {
        ticks = 600 + mob.getRandom().nextInt(1800);
        mob.getNavigation().stop();
        mob.setAnimalState(WildAnimal.STATE_SLEEPING);
    }

    @Override
    public boolean canContinueToUse() {
        return ticks > 0 && !disturbed();
    }

    @Override
    public void tick() {
        ticks--;
        mob.getNavigation().stop();
    }

    @Override
    public void stop() {
        mob.setAnimalState(WildAnimal.STATE_NORMAL);
    }
}
