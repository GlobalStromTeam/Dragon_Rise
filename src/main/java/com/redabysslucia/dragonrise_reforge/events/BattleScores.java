package com.redabysslucia.dragonrise_reforge.events;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.item.gun.GunItem;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.ArmedNpc;
import com.redabysslucia.dragonrise_reforge.entities.BattleOrders;
import com.redabysslucia.dragonrise_reforge.spawner.ScriptSpawners;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Map authors opt in by creating individual dummy objectives. Never create or replace a board. */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class BattleScores {
    private static final String WATCH = "dr_watch.";
    private BattleScores() {}

    private static Objective objective(Entity entity, String name) {
        var objective = entity.level().getScoreboard().getObjective(name);
        return objective != null && objective.getCriteria() == ObjectiveCriteria.DUMMY ? objective : null;
    }

    private static void set(Entity entity, String name, int value) {
        var objective = objective(entity, name);
        if (objective != null)
            entity.level().getScoreboard().getOrCreatePlayerScore(entity.getScoreboardName(), objective).setScore(value);
    }

    private static void add(Entity entity, String name, int amount) {
        if (entity == null || amount <= 0) return;
        var objective = objective(entity, name);
        if (objective != null)
            entity.level().getScoreboard().getOrCreatePlayerScore(entity.getScoreboardName(), objective).add(amount);
    }

    // Entity scores disappear on removal. Use stable fake players for objectives such as "convoy".
    private static void watched(Entity victim, String name) {
        var objective = objective(victim, name);
        if (objective == null) return;
        for (String tag : victim.getTags()) {
            if (!tag.startsWith(WATCH)) continue;
            String group = tag.substring(WATCH.length());
            if (group.matches("[a-zA-Z0-9_.-]{1,32}"))
                victim.level().getScoreboard().getOrCreatePlayerScore("#" + group, objective).add(1);
        }
    }

    public static ServerPlayer player(Entity source) {
        if (source instanceof Projectile projectile) source = projectile.getOwner();
        if (source instanceof VehicleEntity vehicle) source = vehicle.getActiveDriver();
        return source instanceof ServerPlayer player ? player : null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void killed(LivingDeathEvent event) {
        var victim = event.getEntity();
        if (victim.level().isClientSide) return;
        var killer = player(event.getSource().getEntity());
        if (killer != null && killer != victim) {
            add(killer, "dr_kills", 1);
            if (victim instanceof ArmedNpc) add(killer, "dr_npc_kills", 1);
        }
        watched(victim, "dr_deaths");
        ScriptSpawners.onDeath(victim);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hurt(LivingDamageEvent event) {
        var victim = event.getEntity();
        if (victim.level().isClientSide) return;
        var attacker = player(event.getSource().getEntity());
        if (attacker != victim) damage(attacker, Math.min(victim.getHealth(), event.getAmount()));
    }

    public static void damage(ServerPlayer attacker, float amount) {
        add(attacker, "dr_damage", Math.round(amount * 10));
    }

    public static void destroyed(VehicleEntity car, String killer) {
        watched(car, "dr_destroyed");
        var credit = objective(car, "dr_vehicle_kills");
        if (killer != null && credit != null) car.level().getScoreboard().getOrCreatePlayerScore(killer, credit).add(1);
        ScriptSpawners.onDeath(car);
    }

    public static void supplied(VehicleEntity car) {
        add(car, "dr_supply", 1);
        for (var crew : car.getPassengers()) if (crew instanceof ServerPlayer) add(crew, "dr_supply", 1);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void drops(LivingDropsEvent event) {
        if (event.getEntity() instanceof ArmedNpc && BattleOrders.tagged(event.getEntity(), "dr_no_drop"))
            event.setCanceled(true);
    }

    @SubscribeEvent
    public static void xp(LivingExperienceDropEvent event) {
        if (event.getEntity() instanceof ArmedNpc && BattleOrders.tagged(event.getEntity(), "dr_no_drop"))
            event.setDroppedExperience(0);
    }

    public static int health(VehicleEntity car) {
        return car.isWreck() ? 0 : Math.max(0, (int)Math.ceil(car.getHealth()));
    }

    public static void vehicleTick(VehicleEntity car) {
        if (car.level().isClientSide || car.tickCount % 5 != 0) return;
        if (objective(car, "dr_vehicle_hp") != null) set(car, "dr_vehicle_hp", health(car));
        if (objective(car, "dr_ammo") != null) set(car, "dr_ammo", car.getAmmoCount(0));
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player
                && player.tickCount % 5 == 0) update(player);
    }

    @SubscribeEvent
    public static void npcTick(LivingEvent.LivingTickEvent event) {
        if (event.getEntity() instanceof ArmedNpc npc && !npc.combat().mob.level().isClientSide
                && npc.combat().mob.tickCount % 5 == 0) {
            var mob = npc.combat().mob;
            set(mob, "dr_alert", mob.getTarget() != null && mob.getTarget().isAlive() ? 1 : 0);
            update(mob);
        }
    }

    private static void update(LivingEntity rider) {
        var car = rider.getVehicle() instanceof VehicleEntity v ? v : null;
        set(rider, "dr_in_vehicle", car == null ? 0 : 1);
        if (objective(rider, "dr_seat") != null) set(rider, "dr_seat", car == null ? -1 : car.getSeatIndex(rider));
        if (objective(rider, "dr_vehicle_hp") != null) set(rider, "dr_vehicle_hp", car == null ? 0 : health(car));
        if (objective(rider, "dr_ammo") == null) return;
        int ammo = 0;
        if (car != null) ammo = car.getAmmoCount(rider);
        else if (rider instanceof ArmedNpc mob) {
            var loadout = MobGunData.from(mob.combat().mob);
            if (loadout != null && loadout.gunData() != null) ammo = loadout.gunData().ammo.get();
        } else if (rider.getMainHandItem().getItem() instanceof GunItem) {
            var gun = GunData.from(rider.getMainHandItem());
            ammo = gun.useBackpackAmmo() ? gun.countBackupAmmo(rider) : gun.ammo.get();
        }
        set(rider, "dr_ammo", ammo);
    }
}
