package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.raid.VillageRaids;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.EnumSet;

/** Walk into the settlement between contacts. CombatSenses still requires line of sight to shoot. */
final class RaidAdvanceGoal extends Goal {
    private final TerroristEntity mob;
    private int nextPath;

    RaidAdvanceGoal(TerroristEntity mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override public boolean canUse() {
        return !mob.isPassenger() && mob.getTarget() == null && VillageRaids.isRaider(mob);
    }

    @Override public void tick() {
        if (mob.tickCount < nextPath || !CombatWork.of(mob.level()).path()) return;
        nextPath = mob.tickCount + 40 + mob.getRandom().nextInt(15);
        var center = VillageRaids.center(mob);
        Vec3 destination = mob.level().getEntitiesOfClass(Villager.class, new AABB(center).inflate(48),
                        villager -> villager.isAlive() && mob.canAttack(villager))
                .stream().min(Comparator.comparingDouble(mob::distanceToSqr))
                .map(Villager::position).orElse(Vec3.atBottomCenterOf(center));
        mob.getNavigation().moveTo(destination.x, destination.y, destination.z, 1.1);
    }

    @Override public void stop() {
        mob.getNavigation().stop();
        nextPath = 0;
    }
}
