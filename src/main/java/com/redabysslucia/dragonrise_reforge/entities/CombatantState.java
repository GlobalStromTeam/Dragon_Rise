package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.atsuishio.superbwarfare.data.mob_guns.MobGunState;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.TerroristEntity.DeathEffect;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Shared combat visuals and SBW equipment, independent of Monster vs. friendly mob behaviour. */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class CombatantState {
    public final PathfinderMob mob;
    public final ResourceLocation skin;
    final CombatSenses senses;
    final SquadMovement movement;
    final TankEscort escort;
    final NpcDeathState death;

    CombatantState(PathfinderMob mob, ResourceLocation skin, EntityDataAccessor<CompoundTag> deathData) {
        this.mob = mob;
        this.skin = skin;
        senses = new CombatSenses(mob);
        movement = new SquadMovement(mob);
        escort = new TankEscort(mob, movement);
        death = new NpcDeathState(mob, deathData);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void preserveAssignedWeapon(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk()
                || !(event.getEntity() instanceof TerroristEntity npc) || npc.role != TerroristEntity.Role.RIFLEMAN
                || npc.getMainHandItem().isEmpty() || MobGunState.INSTANCE.selectionKey(npc) != null) return;
        // SBW's join handler restores a keyed loadout instead of issuing a new random weapon.
        // Its bind(false) resolves a unique matching gun by the held item, leaving the stack intact.
        MobGunState.INSTANCE.setSelectionKey(npc, Dragonrise_reforge.MODID + ":assigned");
    }

    void equip() {
        // SBW restores saved magazines and selection keys before onAddedToWorld.
        if (!mob.level().isClientSide && MobGunState.INSTANCE.selectionKey(mob) == null && mob.getMainHandItem().isEmpty())
            MobGunData.grant(mob);
    }

    void releaseSeat() {
        if (mob.level().isClientSide || !(mob.getVehicle() instanceof VehicleEntity car)) return;
        senses.clearAlert();
        if (ArmoredCarGoal.isDriving(mob, car)) ArmoredCarGoal.release(car);
        if (mob instanceof TerroristEntity npc && car.getActiveDriver() == npc) {
            if (GroundDriverGoal.controls(npc, car)) car.processInput((short) 0);
            if (PilotGoal.controls(npc, car)) PilotGoal.release(car);
        }
        if (PatrolTankEntity.gunner(mob, car)) car.setAiTurretTarget("station", null);
    }

    public boolean hiddenInVehicle() { return death.hiddenInVehicle(); }

    public boolean canUseHands() {
        return !(mob.getVehicle() instanceof VehicleEntity vehicle) || !vehicle.banHand(mob);
    }

    public DeathEffect deathEffect() { return death.deathEffect(); }

    boolean hurt(DamageSource source, float amount, NpcDeathState.DamageHandler vanilla) {
        if (TankEscort.friendlyImpact(mob, source)) return false;
        boolean hit = death.hurt(source, amount, vanilla);
        if (hit && !mob.level().isClientSide) {
            if (mob.getVehicle() instanceof PatrolTankEntity tank
                    && (ArmoredCarGoal.isDriving(mob, tank) || PatrolTankEntity.gunner(mob, tank)))
                tank.alertCrew(source.getEntity());
            else senses.requestHelp(CombatSenses.sourceOf(source.getEntity()));
        }
        return hit;
    }

    void died(DamageSource source, boolean enclosed) { death.died(source, enclosed); }

    void synced() { death.synced(); }
}
