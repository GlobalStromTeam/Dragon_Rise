package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.atsuishio.superbwarfare.data.mob_guns.MobGunState;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.tools.DamageTypeTool;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.TerroristEntity.DeathEffect;
import com.redabysslucia.dragonrise_reforge.events.ShatterAdvancement;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/** Shared combat visuals and SBW equipment, independent of Monster vs. friendly mob behaviour. */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class CombatantState {
    private static final DeathEffect[] EFFECTS = DeathEffect.values();
    public final PathfinderMob mob;
    public final ResourceLocation skin;
    final CombatSenses senses;
    final SquadMovement movement;
    final TankEscort escort;
    private final EntityDataAccessor<CompoundTag> deathData;
    private int criticalAttacker = -1;
    private long criticalTick;
    private DamageSource criticalStrike;
    private DamageSource overkill;

    CombatantState(PathfinderMob mob, ResourceLocation skin, EntityDataAccessor<CompoundTag> deathData) {
        this.mob = mob;
        this.skin = skin;
        senses = new CombatSenses(mob);
        movement = new SquadMovement(mob);
        escort = new TankEscort(mob, movement);
        this.deathData = deathData;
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

    public boolean hiddenInVehicle() {
        if (!(mob.getVehicle() instanceof VehicleEntity vehicle)) return false;
        int index = vehicle.getSeatIndex(mob);
        return index < 0 || vehicle.hidePassenger(index) || vehicle.isEnclosed(index);
    }

    public boolean canUseHands() {
        return !(mob.getVehicle() instanceof VehicleEntity vehicle) || !vehicle.banHand(mob);
    }

    public DeathEffect deathEffect() {
        return EFFECTS[mob.getEntityData().get(deathData).getByte("Kind")];
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void recordCriticalHit(CriticalHitEvent event) {
        if (!(event.getTarget() instanceof ArmedNpc npc) || event.getTarget().level().isClientSide) return;
        var player = event.getEntity();
        boolean critical = event.getResult() == Event.Result.ALLOW
                || (event.getResult() == Event.Result.DEFAULT && event.isVanillaCritical());
        var state = npc.combat();
        state.criticalAttacker = critical && !player.getMainHandItem().isEmpty() ? player.getId() : -1;
        state.criticalTick = state.mob.level().getGameTime();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void recordFinalDamage(LivingDamageEvent event) {
        // After armour, resistance and absorption, before health is clamped to zero.
        if (event.getEntity() instanceof ArmedNpc npc && !event.getEntity().level().isClientSide)
            npc.combat().overkill = event.getAmount() > event.getEntity().getMaxHealth() ? event.getSource() : null;
    }

    @FunctionalInterface
    interface DamageHandler { boolean apply(DamageSource source, float amount); }

    boolean hurt(DamageSource source, float amount, DamageHandler vanilla) {
        if (TankEscort.friendlyImpact(mob, source)) return false;
        DamageSource previous = overkill;
        DamageSource previousStrike = criticalStrike;
        boolean melee = source.getDirectEntity() instanceof Player player && player == source.getEntity()
                && (source.is(DamageTypes.PLAYER_ATTACK) || DamageTypeTool.isMeleeDamage(source));
        criticalStrike = melee && source.getDirectEntity().getId() == criticalAttacker
                && mob.level().getGameTime() == criticalTick ? source : null;
        if (melee) criticalAttacker = -1;
        overkill = null;
        try {
            boolean hit = vanilla.apply(source, amount);
            if (hit && !mob.level().isClientSide) {
                if (mob.getVehicle() instanceof PatrolTankEntity tank
                        && (ArmoredCarGoal.isDriving(mob, tank) || PatrolTankEntity.gunner(mob, tank)))
                    tank.alertCrew(source.getEntity());
                else senses.requestHelp(CombatSenses.sourceOf(source.getEntity()));
            }
            return hit;
        } finally {
            overkill = previous;
            criticalStrike = previousStrike;
        }
    }

    void died(DamageSource source, boolean enclosed) {
        if (deathEffect() != DeathEffect.NONE) return;
        DeathEffect effect;
        if (enclosed) effect = DeathEffect.HIDDEN;
        else if (criticalStrike == source) effect = DeathEffect.CRITICAL;
        else if (DamageTypeTool.isHeadshotDamage(source)) effect = DeathEffect.HEADSHOT;
        else if (overkill == source) effect = DeathEffect.SHATTER;
        else effect = mob.getRandom().nextInt(4) == 0 ? DeathEffect.SINGLE : DeathEffect.FALL;
        Vec3 origin = source.getSourcePosition();
        Vec3 away = origin == null ? Vec3.ZERO : mob.position().subtract(origin).multiply(1, 0, 1).normalize();
        Vec3 kick = mob.getDeltaMovement().scale(0.5).add(away.scale(0.13));
        if (kick.lengthSqr() > 0.35 * 0.35) kick = kick.normalize().scale(0.35);
        var data = new CompoundTag();
        data.putByte("Kind", (byte) effect.ordinal());
        data.putFloat("X", (float) kick.x);
        data.putFloat("Y", (float) (0.25 + Math.max(-0.12, kick.y)));
        data.putFloat("Z", (float) kick.z);
        mob.getEntityData().set(deathData, data);
        if ((effect == DeathEffect.HEADSHOT || effect == DeathEffect.SHATTER)
                && mob.level() instanceof ServerLevel serverLevel) {
            ShatterAdvancement.trigger(serverLevel, mob.position());
        }
    }

    void synced() {
        if (!mob.level().isClientSide || deathEffect() == DeathEffect.NONE || deathEffect() == DeathEffect.HIDDEN) return;
        var data = mob.getEntityData().get(deathData);
        Vector3f impulse = new Vector3f(data.getFloat("X"), data.getFloat("Y"), data.getFloat("Z"));
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.redabysslucia.dragonrise_reforge.client.particle.TerroristFragments.spawn(this, impulse));
    }
}
