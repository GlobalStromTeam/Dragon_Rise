package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Team;

import java.util.List;

/** Team/tag changes are live. Only explicit orders belong in the entity save. */
public final class BattleOrders {
    private static final String KEY = "DragonRiseOrder";
    private BattleOrders() {}

    public static boolean tagged(Entity entity, String tag) {
        return entity.getTags().contains(tag) || entity instanceof ArmedNpc
                && entity.getVehicle() instanceof VehicleEntity car && car.getTags().contains(tag);
    }

    static Team team(Entity entity) {
        Team own = entity.getTeam();
        if (entity.getVehicle() instanceof VehicleEntity car && (own == null || entity instanceof ArmedNpc)) {
            var hull = car.getTeam();
            if (hull != null) return hull;
        }
        return own;
    }

    static boolean allies(Entity a, Entity b) {
        Team first = team(a), second = team(b);
        if (first != null && second != null) return first.isAlliedTo(second);
        return a instanceof ArmedNpc && a.getClass() == b.getClass();
    }

    static boolean compatible(Entity a, Entity b) {
        Team first = team(a), second = team(b);
        return first == null || second == null || first.isAlliedTo(second);
    }

    static boolean extraTargets(PathfinderMob mob) {
        return team(mob) != null || tagged(mob, "dr_aggressive");
    }

    static boolean opponent(PathfinderMob mob, LivingEntity other, boolean vanilla) {
        if (mob == other || tagged(mob, "dr_passive") || other.isSpectator()
                || other instanceof Player p && p.isCreative()) return false;
        Team a = team(mob), b = team(other);
        if (a != null && b != null) return !a.isAlliedTo(b);
        if (mob.getClass() == other.getClass()) return false;
        return vanilla || tagged(mob, "dr_aggressive") && other instanceof Enemy && !(other instanceof ArmedNpc)
                || designated(mob, other);
    }

    static boolean holding(PathfinderMob mob) {
        return tagged(mob, "dr_hold") || mob instanceof TerroristEntity npc && npc.disperse != null && npc.disperse.holding();
    }

    static boolean standGround(PathfinderMob mob) {
        return holding(mob) || tagged(mob, "dr_no_retreat");
    }

    private static CompoundTag order(PathfinderMob mob) {
        var data = mob.getPersistentData();
        return data.contains(KEY, CompoundTag.TAG_COMPOUND) ? data.getCompound(KEY) : null;
    }

    public static boolean issue(PathfinderMob mob, String mode, Entity target, BlockPos pos, int radius) {
        if (!(mob instanceof ArmedNpc) || !(mob.level() instanceof ServerLevel)) return false;
        if (target != null && (mob.level() != target.level() || !target.isAlive()
                || target.getRootVehicle() == mob.getRootVehicle())) return false;
        if ("attack".equals(mode) && (!(target instanceof LivingEntity living) || allies(mob, living)
                || living.isSpectator() || living instanceof Player p && p.isCreative())) return false;
        boolean cease = "ceasefire".equals(mode);
        boolean hold = "hold".equals(mode), aggressive = "aggressive".equals(mode);
        if (hold && !mob.getTags().contains("dr_hold") && !mob.addTag("dr_hold")) return false;
        if (aggressive && !mob.getTags().contains("dr_aggressive") && !mob.addTag("dr_aggressive")) return false;
        if (cease && !mob.getTags().contains("dr_passive") && !mob.addTag("dr_passive")) return false;
        if (!cease) mob.removeTag("dr_passive");
        if (!hold) mob.removeTag("dr_hold");
        if (!aggressive) mob.removeTag("dr_aggressive");
        mob.getPersistentData().remove(KEY);
        if (!cease && !hold && !aggressive && !"resume".equals(mode)) {
            var data = new CompoundTag();
            data.putString("Mode", mode);
            if (target != null) data.putUUID("Target", target.getUUID());
            if (pos != null) {
                data.putLong("Pos", pos.asLong());
                data.putInt("Radius", radius);
            }
            mob.getPersistentData().put(KEY, data);
        }
        mob.getNavigation().stop();
        if (mob instanceof TerroristEntity npc) npc.pursuit = null;
        ((ArmedNpc)mob).combat().senses.resetOrder();
        return true;
    }

    static boolean designated(PathfinderMob mob, LivingEntity target) {
        var data = order(mob);
        return data != null && data.hasUUID("Target") && "attack".equals(data.getString("Mode"))
                && target.getUUID().equals(data.getUUID("Target"));
    }

    static Entity target(PathfinderMob mob) {
        var data = order(mob);
        if (data == null || !data.hasUUID("Target") || !(mob.level() instanceof ServerLevel level)) return null;
        var entity = level.getEntity(data.getUUID("Target"));
        if (entity == null || !entity.isAlive() || mob.getRootVehicle() == entity.getRootVehicle()) return null;
        if ("attack".equals(data.getString("Mode")) && (!(entity instanceof LivingEntity living)
                || !mob.canAttack(living))) return null;
        return entity;
    }

    static boolean directed(PathfinderMob mob) {
        return holding(mob) || order(mob) != null || pursuit(mob) != null;
    }

    private static RaidPursuit pursuit(PathfinderMob mob) {
        if (!tagged(mob, "dr_def_unit") && !tagged(mob, "dr_danger_raid")) return null;
        return playerOrder(mob);
    }

    // Autonomous pursuit does not count as a scripted movement order.
    static RaidPursuit playerOrder(PathfinderMob mob) {
        if (!(mob instanceof TerroristEntity npc) || npc.role == TerroristEntity.Role.BOMBER
                || (mob.isPassenger() && npc.disperse == null) || holding(mob)
                || tagged(mob, "dr_passive"))
            return null;
        var data = order(mob);
        if (data != null && (!"attack".equals(data.getString("Mode"))
                || target(mob) instanceof LivingEntity enemy && !(enemy instanceof Player))) return null;
        if (npc.pursuit == null) npc.pursuit = new RaidPursuit(npc);
        return npc.pursuit;
    }

    // null = allow normal movement. A zero offset orders a stop.
    static Vec3 destination(PathfinderMob mob) {
        var root = mob.getRootVehicle();
        if (holding(mob)) return root.position();
        var raid = pursuit(mob);
        if (raid != null) return raid.destination();
        var data = order(mob);
        if (data == null) return null;
        if ("defend".equals(data.getString("Mode"))) {
            var pos = Vec3.atBottomCenterOf(BlockPos.of(data.getLong("Pos")));
            int r = data.getInt("Radius");
            return root.distanceToSqr(pos) > r * r ? pos : root.position();
        }
        var target = target(mob);
        if (target == null) return root.position();
        if ("attack".equals(data.getString("Mode")) && root instanceof PatrolTankEntity tank
                && TankSmoke.applies(mob, tank) && TankSmoke.obscured(mob, tank, CombatSenses.aimPoint(target.getRootVehicle())))
            return null;
        if ("attack".equals(data.getString("Mode")) && mob.getTarget() == target) return null;
        var pos = target.getRootVehicle().position();
        return root.distanceToSqr(pos) > 16 ? pos : root.position();
    }

    static void move(PathfinderMob mob) {
        if (mob.isPassenger()) return;
        // InfantryCombatGoal already owns the route when tracking a player on foot.
        if (mob instanceof TerroristEntity npc && npc.combat().senses.pursued() != null) return;
        var raid = pursuit(mob);
        if (raid != null) {
            raid.walk();
            return;
        }
        if (!directed(mob)) return;
        var pos = destination(mob);
        if (pos == null) return;
        if (pos.equals(mob.position())) {
            mob.getNavigation().stop();
            mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0);
        } else if ((mob.tickCount + mob.getId()) % 10 == 0 && CombatWork.of(mob.level()).path()) {
            var offset = pos.subtract(mob.position());
            if (offset.lengthSqr() > 16 * 16) pos = mob.position().add(offset.normalize().scale(16));
            if (mob.level().hasChunkAt(BlockPos.containing(pos)))
                mob.getNavigation().moveTo(pos.x, pos.y, pos.z, 1.1);
        }
    }

    public static boolean supportsCrew(VehicleEntity car, boolean friendly) {
        return friendly ? PatrolTankEntity.peacekeeperTank(car) : ArmoredCarGoal.supports(car) || AirRaid.supports(car);
    }

    /** Only assemble crews for hulls whose AI knows the real seat and weapon layout. */
    public static boolean crew(VehicleEntity car, boolean friendly) {
        if (!(car.level() instanceof ServerLevel level) || car.isWreck() || car.isVehicle()
                || car.getHealth() <= 0 || car.getLocked()) return false;
        if (!supportsCrew(car, friendly)) return false;
        if (AirRaid.supports(car)) return AirRaid.crew(car, null);
        var un = ModEntities.PEACEKEEPERS.get(PeacekeeperEntity.Uniform.CHINA).get();
        PathfinderMob driver = friendly ? un.create(level) : ModEntities.TERRORIST_DRIVER.get().create(level);
        PathfinderMob gunner = friendly ? un.create(level) : ModEntities.TERRORIST.get().create(level);
        if (driver == null || gunner == null) return false;
        List<PathfinderMob> crew = car instanceof PatrolTankEntity ? List.of(driver, gunner) : List.of(driver);
        for (int i = 0; i < crew.size(); i++) {
            var member = crew.get(i);
            member.setPersistenceRequired();
            member.moveTo(car.getX(), car.getY(), car.getZ(), car.getYRot(), 0);
            if (!car.boardSeat(member, i) || !level.addFreshEntity(member)) {
                for (var soldier : crew) {
                    soldier.stopRiding();
                    soldier.discard();
                }
                return false;
            }
        }
        return true;
    }
}
