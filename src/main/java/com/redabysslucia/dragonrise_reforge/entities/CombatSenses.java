package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType;
import com.atsuishio.superbwarfare.entity.projectile.SmokeDecoyEntity;
import com.atsuishio.superbwarfare.entity.vehicle.Ac130hEntity;
import com.atsuishio.superbwarfare.entity.vehicle.ai.targeting.SmokeDecoyTracker;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.raid.VillageRaids;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;

/** One server-side observer per combatant. Targets are acquired only from loaded terrain. */
final class CombatSenses extends Goal {
    static final int SIGHT = 120, FIRE = 80, TANK_SIGHT = 280, TANK_FIRE = 180;
    private static final double HULL_COS = Math.cos(Math.toRadians(60));
    private static final double TURRET_COS = Math.cos(Math.toRadians(50));
    private final PathfinderMob mob;
    private int nextScan, seenAt, dangerUntil;
    private LivingEntity contact;
    // SBW treats a vanilla target as a weapon contact. Navigation has its own
    // target, independent of the lifetime of the last visible contact.
    private ServerPlayer pursued;
    private Vec3 lastSeen, danger;
    private Entity mount;
    private PatrolTankEntity alertedTank;
    private LivingEntity attacker;
    private int alertUntil;
    private Vec3 attackPoint;
    private boolean attackArmor;
    private int nextCall, idleScans;
    private LivingEntity lastHurtBy;
    private int sightChecked = -1;
    private int sightTarget;
    private Support support;
    private int wing;
    private Vec3 wingAxis;
    private double sideAngle;

    // Only the incident location and the original bearing are shared. Each responder
    // must see the attacker for itself before it can track or engage a moving target.
    private record Support(LivingEntity enemy, Vec3 rally, Vec3 bearing, boolean armor,
                           Entity seat, int until) {}

    CombatSenses(PathfinderMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.TARGET));
    }

    @Override public boolean canUse() { return true; }
    @Override public boolean requiresUpdateEveryTick() { return true; }

    static boolean tank(Entity vehicle) {
        return vehicle instanceof VehicleEntity v && v.getVehicleType() == VehicleType.TANK;
    }

    static Vec3 aimPoint(Entity target) {
        // Below the head, scaled to the target's current pose (including crouching).
        return target instanceof LivingEntity ? target.position().add(0, target.getBbHeight() * 0.69, 0)
                : target.getBoundingBox().getCenter();
    }

    static boolean inView(VehicleEntity car, Vec3 point) {
        if (!tank(car)) return true;
        var hull = car.getForwardDirection();
        Vec3 offset = point.subtract(car.position());
        if (forward(offset, hull.x, hull.z, HULL_COS)) return true;
        // Use the server's turret azimuth, independent of barrel depression or the selected weapon.
        double yaw = Math.toRadians(car.getTurretYaw(0) - car.getYRot());
        return forward(offset, Math.sin(yaw), Math.cos(yaw), TURRET_COS);
    }

    static boolean stationView(VehicleEntity car, Vec3 point) {
        // The station is a child of the main turret. Both yaw angles are local.
        double yaw = Math.toRadians(car.getTurretYaw(0) + car.getTurretYaw(1) - car.getYRot());
        return forward(point.subtract(car.position()), Math.sin(yaw), Math.cos(yaw), TURRET_COS);
    }

    private boolean facing(VehicleEntity car, Vec3 point) {
        return PatrolTankEntity.gunner(mob, car) ? stationView(car, point) : inView(car, point);
    }

    private static boolean forward(Vec3 d, double x, double z, double cos) {
        double length = Math.sqrt(d.horizontalDistanceSqr() * (x*x + z*z));
        return length > 1e-6 && d.x*x + d.z*z >= length*cos;
    }

    static boolean clear(Entity observer, Vec3 from, Vec3 to) {
        // Vanilla LivingEntity.hasLineOfSight stops at 128. Never load chunks to see beyond it.
        if (LoadedFlight.limit(observer.level(), from, to.subtract(from)) < 1) return false;
        return observer.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, observer)).getType() == HitResult.Type.MISS;
    }

    boolean hostile(LivingEntity other) {
        // Do not turn an aircraft hit into a ground reinforcement rally at the impact site.
        if (mob instanceof TerroristEntity npc && npc.disperse != null && AirThreat.airborne(other)) return false;
        if (other instanceof ServerPlayer player && player.hasDisconnected()) return false;
        boolean opponent = mob instanceof PeacekeeperEntity ? other instanceof TerroristEntity
                : other instanceof PeacekeeperEntity || other instanceof CivilianEntity
                || (other instanceof Player p && !p.isCreative())
                || VillageRaids.attacksResident(mob, other);
        return BattleOrders.opponent(mob, other, opponent) && other.isAlive() && !other.isSpectator() && other.level() == mob.level()
                && other.getRootVehicle() != mob.getRootVehicle() && !mob.isAlliedTo(other);
    }

    private boolean gunInfantry() {
        return mob instanceof TerroristEntity npc && (npc.role == TerroristEntity.Role.RIFLEMAN
                || npc.role == TerroristEntity.Role.SNIPER);
    }

    static LivingEntity sourceOf(Entity source) {
        if (source instanceof Projectile projectile) source = projectile.getOwner();
        if (source instanceof VehicleEntity vehicle) source = vehicle.getActiveDriver();
        return source instanceof LivingEntity living ? living : null;
    }

    void requestHelp(LivingEntity enemy) {
        if (enemy == null || mob.level().isClientSide || mob.tickCount < nextCall || !hostile(enemy)
                || BattleOrders.tagged(mob, "dr_no_reinforcement")) return;
        // At most one local broadcast per second per casualty, never forwarded by recipients.
        nextCall = mob.tickCount + 20;
        Entity caller = mob.getRootVehicle();
        Vec3 rally = caller.position(), bearing = aimPoint(enemy.getRootVehicle());
        if (caller instanceof PatrolTankEntity car && TankSmoke.obscured(mob, car, bearing)) return;
        boolean armor = tank(enemy.getRootVehicle());
        List<CombatSenses> drivers = new ArrayList<>();
        for (var ally : mob.level().getEntitiesOfClass(PathfinderMob.class, caller.getBoundingBox().inflate(SIGHT),
                a -> a instanceof ArmedNpc && BattleOrders.allies(mob, a))) {
            if (!ally.isAlive() || ally.getRootVehicle() == caller || ally.isNoAi()) continue;
            boolean mounted = ally.getVehicle() instanceof PatrolTankEntity vehicle && !vehicle.isWreck()
                    && (ArmoredCarGoal.isDriving(ally, vehicle) || PatrolTankEntity.gunner(ally, vehicle));
            if (ally.isPassenger() && !mounted) continue;
            int radius = mounted ? SIGHT : 64;
            if (caller.distanceToSqr(ally.getRootVehicle()) > radius * radius) continue;
            var observer = ((ArmedNpc)ally).combat().senses;
            observer.respond(enemy, rally, bearing, armor, mounted);
            if (mounted && ally.getRootVehicle() instanceof PatrolTankEntity tank && ArmoredCarGoal.isDriving(ally, tank)
                    && observer.support != null && observer.support.enemy == enemy) drivers.add(observer);
        }
        assignWings(drivers, rally, bearing);
    }

    // Assign one slot per hull. Keep previous assignments when another burst refreshes the call.
    private static void assignWings(List<CombatSenses> drivers, Vec3 rally, Vec3 bearing) {
        if (drivers.isEmpty()) return;
        Vec3 dir = bearing.subtract(rally).multiply(1, 0, 1).normalize();
        Vec3 axis = dir.lengthSqr() > .5 ? dir : new Vec3(0, 0, 1);
        Vec3 side = new Vec3(axis.z, 0, -axis.x);
        var taken = new HashSet<Integer>();
        drivers.sort(Comparator.comparingInt(s -> s.mob.getId()));
        for (var s : drivers) if (s.wing != 0 && !taken.add(s.wing)) s.wing = 0;
        // Outside vehicles choose first so that the left and right approaches rarely cross.
        drivers.sort(Comparator.comparingDouble(s -> -Math.abs(s.mountPosition().subtract(rally).dot(side))));
        for (var s : drivers) {
            if (s.wing != 0) continue;
            int sign = s.mountPosition().subtract(rally).dot(side) < 0 ? -1 : 1;
            for (int row = 1; ; row++) {
                if (taken.add(sign * row)) { s.wing = sign * row; break; }
                if (taken.add(-sign * row)) { s.wing = -sign * row; break; }
            }
            s.wingAxis = axis;
            s.sideAngle = Double.NaN;
        }
    }

    private Vec3 mountPosition() { return mob.getRootVehicle().position(); }

    Vec3 supportPost(LivingEntity visible) {
        if (support == null || wing == 0 || mob.getVehicle() != support.seat) return null;
        if (visible != null && visible.getRootVehicle() != support.enemy.getRootVehicle()) return null;
        Vec3 point = visible == null ? support.bearing : visible.getRootVehicle().position();
        boolean armor = visible == null ? support.armor : tank(visible.getRootVehicle());
        int row = Math.abs(wing) - 1;
        Vec3 side = new Vec3(wingAxis.z, 0, -wingAxis.x).scale(Math.signum(wing));
        if (!armor) {
            Vec3 center = visible == null ? support.rally : point.subtract(wingAxis.scale(20));
            return center.add(side.scale(14 + row * 13));
        }
        // Refine the flank once the enemy hull is visible. Don't chase every change of yaw.
        if (Double.isNaN(sideAngle) && visible != null && visible.getRootVehicle() instanceof VehicleEntity vehicle) {
            var f = vehicle.getForwardDirection();
            Vec3 hull = new Vec3(f.x, 0, f.z);
            double broadside = Math.toDegrees(Math.atan2(hull.dot(wingAxis), hull.dot(side)));
            if (broadside < 0) broadside += 180;
            sideAngle = Math.max(65, Math.min(105, broadside));
        }
        // Offset the next row angularly, so it does not aim through the first row.
        double center = Double.isNaN(sideAngle) ? 80 : sideAngle;
        double angle = Math.toRadians(center + (row % 3 - 1) * 16 + (row / 3 % 2) * 8);
        double radius = 90 + row / 3 * 18;
        return point.add(side.scale(radius * Math.sin(angle))).subtract(wingAxis.scale(radius * Math.cos(angle)));
    }

    private void respond(LivingEntity enemy, Vec3 rally, Vec3 bearing, boolean armor, boolean mounted) {
        if (!hostile(enemy) || attacker != null) return;
        if (mounted && mob.getVehicle() instanceof PatrolTankEntity car && TankSmoke.obscured(mob, car, bearing)) return;
        if (!mounted) {
            if (armor && !canFightTank(null)) return;
            if (mob instanceof TerroristEntity npc && npc.role.launcher()) {
                Entity root = enemy.getRootVehicle();
                boolean air = npc.role == TerroristEntity.Role.ANTI_AIR;
                if (!(root instanceof VehicleEntity v ? v.isAerialVehicle() == air : air && enemy.isFallFlying())) return;
            }
        }
        if (support != null && support.until > mob.tickCount && support.enemy != enemy && support.enemy.isAlive()
                && mob.distanceToSqr(support.rally) <= mob.distanceToSqr(rally)) return;
        boolean changed = support == null || support.seat != mob.getVehicle()
                || support.enemy.getRootVehicle() != enemy.getRootVehicle();
        if (changed) wing = 0;
        support = new Support(enemy, rally, bearing, armor, mob.getVehicle(), mob.tickCount + 240);
        if (changed) nextScan = 0;
    }

    Vec3 rally() { return support == null ? null : support.rally; }
    Vec3 bearing() { return attackPoint != null ? attackPoint : support == null ? null : support.bearing; }
    boolean armorReport() { return attackPoint != null ? attackArmor : support != null && support.armor; }
    boolean seesArmor() { return contact != null && recent(contact) && tank(contact.getRootVehicle()); }

    void alert(PatrolTankEntity car, LivingEntity enemy) {
        // A civilian must never acquire the tank's exclusive attacker lock.
        if (mob instanceof TerroristEntity && enemy instanceof CivilianEntity) return;
        if (!hostile(enemy) || !mob.canAttack(enemy) || !PatrolFireControl.inRange(car, enemy.getRootVehicle().position(), false))
            return;
        if (TankSmoke.obscured(mob, car, aimPoint(enemy.getRootVehicle()))) return;
        alertedTank = car;
        support = null;
        attacker = enemy;
        alertUntil = mob.tickCount + 200;
        attackPoint = aimPoint(enemy.getRootVehicle());
        attackArmor = tank(enemy.getRootVehicle());
        updateAlert(car);
    }

    void resetOrder() {
        clearAlert();
        pursued = null;
        contact = null;
        lastSeen = null;
        nextScan = dangerUntil = 0;
        if (mob.getTarget() != null) mob.setTarget(null);
    }

    void clearAlert() {
        support = null;
        attacker = null;
        alertedTank = null;
        attackPoint = null;
    }

    Vec3 attackPoint() { return attackPoint; }

    boolean locked(VehicleEntity car, LivingEntity target) {
        return attacker != null && target == attacker && alertedTank == car && mob.tickCount < alertUntil;
    }

    // A hit supplies a bearing even in the rear blind sector. Only a clear ray updates it.
    private boolean updateAlert(VehicleEntity car) {
        if (attacker == null) return false;
        if (!locked(car, attacker) || car.isWreck() || !hostile(attacker) || !mob.canAttack(attacker)
                || !PatrolFireControl.inRange(car, attacker.getRootVehicle().position(), false)
                || attacker.getRootVehicle() instanceof VehicleEntity vehicle && vehicle.isWreck()) {
            clearAlert();
            nextScan = 0;
            return false;
        }
        Vec3 point = aimPoint(attacker.getRootVehicle());
        String weapon = PatrolTankEntity.gunner(mob, car) ? TankGunnerGoal.WEAPON : "MachineGun";
        Vec3 from = car.getShootPos(weapon, 1f);
        if (TankSmoke.blocks(mob, car, from, point)) {
            clearAlert();
            nextScan = 0;
            return false;
        }
        boolean clear = clear(car, from, point);
        contact = clear ? attacker : null;
        lastSeen = clear ? point : null;
        if (clear) {
            attackPoint = point;
            attackArmor = tank(attacker.getRootVehicle());
            seenAt = mob.tickCount;
        }
        if (mob.getTarget() != contact) mob.setTarget(contact);
        return true;
    }

    private boolean canFightTank(VehicleEntity car) {
        if (car != null) return true;
        if (!(mob instanceof TerroristEntity npc) || npc.role != TerroristEntity.Role.ANTI_TANK) return false;
        return npc.weapons.launcherAvailable();
    }

    private boolean visible(VehicleEntity car, Vec3 point) {
        if (car == null) return clear(mob, mob.getEyePosition(), point);
        String weapon = PatrolTankEntity.gunner(mob, car) ? TankGunnerGoal.WEAPON : "MachineGun";
        if (!facing(car, point)) return false;
        Vec3 from = car.getShootPos(weapon, 1f);
        return !TankSmoke.blocks(mob, car, from, point) && clear(car, from, point);
    }

    // SBW hand-held shots originate at the server eye, including when the
    // model's rendered barrel points above or below that position.
    private Vec3 visiblePoint(VehicleEntity car, Entity target, Vec3 chest) {
        if (car != null || !(mob instanceof TerroristEntity) || !(target instanceof Player player)
                || mob.isPassenger()) return visible(car, chest) ? chest : null;
        Vec3 from = mob.getEyePosition();
        Vec3 point = exposedPart(player, from, chest);
        return point != null && !smokeBetween(from, point) ? point : null;
    }

    private Vec3 exposedPart(Player player, Vec3 from, Vec3 chest) {
        if (clear(mob, from, chest)) return chest;
        var box = player.getBoundingBox();
        Vec3 eye = player.getEyePosition();
        if (box.contains(eye) && clear(mob, from, eye)) return eye;
        var top = new Vec3(chest.x, box.maxY - .05, chest.z);
        if (top.y > eye.y && clear(mob, from, top)) return top;
        // The near shoulder can clear a vertical corner while the centre is hidden.
        var side = chest.subtract(from).cross(new Vec3(0, 1, 0)).normalize().scale(box.getXsize() * .35);
        Vec3 left = chest.add(side), right = chest.subtract(side);
        if (clear(mob, from, left)) return left;
        if (clear(mob, from, right)) return right;
        Vec3 low = new Vec3(chest.x, box.minY + box.getYsize() * .25, chest.z);
        return clear(mob, from, low) ? low : null;
    }

    boolean smokeBetween(Vec3 from, Vec3 to) {
        if (!(mob.level() instanceof ServerLevel level) || SmokeDecoyTracker.trackedCount(level) == 0) return false;
        var ray = to.subtract(from);
        double length = ray.lengthSqr();
        for (var smoke : level.getEntitiesOfClass(SmokeDecoyEntity.class, new AABB(from, to).inflate(8))) {
            if (!smoke.getReleaseSmoke() || smoke.tickCount < smoke.getIgniteTime() || smoke.tickCount > smoke.getLife()) continue;
            double t = length == 0 ? 0 : Math.max(0, Math.min(1, smoke.position().subtract(from).dot(ray) / length));
            if (smoke.distanceToSqr(from.add(ray.scale(t))) <= 64) return true;
        }
        return false;
    }

    private Vec3 checkSight(VehicleEntity car, LivingEntity enemy, Vec3 point) {
        if (car == null) {
            sightChecked = mob.tickCount;
            sightTarget = enemy.getId();
        }
        return visiblePoint(car, enemy.getRootVehicle(), point);
    }

    ServerPlayer pursued() { return pursued; }
    Vec3 danger() { return mob.tickCount < dangerUntil ? danger : null; }
    Vec3 lastSeen() { return lastSeen; }
    boolean recent(LivingEntity enemy) { return contact == enemy && mob.tickCount - seenAt <= 1; }
    boolean seenThisTick(LivingEntity enemy) { return contact == enemy && seenAt == mob.tickCount; }

    // Tracking may coast briefly between sight checks. A shot always needs a fresh ray.
    Vec3 infantryAim(LivingEntity enemy, Vec3 point, boolean firing) {
        if (sightChecked == mob.tickCount && sightTarget == enemy.getId())
            return seenThisTick(enemy) ? lastSeen : null;
        if (!firing && recentTrack(enemy, point)) return lastSeen;
        return visiblePoint(null, enemy.getRootVehicle(), point);
    }

    private boolean recentTrack(LivingEntity enemy, Vec3 point) {
        return contact == enemy && lastSeen != null && mob.tickCount - seenAt <= 2
                && sightChecked == seenAt && point.distanceToSqr(lastSeen) < 1.0;
    }

    boolean hasFiringLane() {
        if (contact == null || lastSeen == null || mob.tickCount - seenAt > 2) return false;
        int range = tank(mount) ? TANK_FIRE : FIRE;
        return mob.distanceToSqr(lastSeen) <= range * range;
    }

    @Override
    public void tick() {
        // SBW pulls the trigger for a Mob with a vanilla target. These seats instead
        // authorize shots through their dedicated vehicle controllers.
        if (mob.getVehicle() instanceof VehicleEntity hull && (mob instanceof TerroristEntity npc
                && (PilotGoal.controls(npc, hull) || GroundDriverGoal.controls(npc, hull)
                || hull instanceof ZU23Entity gun && gun.operatedBy(npc))
                || hull instanceof Ac130hEntity ac && AirSupport.crew(ac, mob))) {
            resetOrder();
            return;
        }
        int now = mob.tickCount;
        VehicleEntity car = mob.getVehicle() instanceof VehicleEntity v
                && (ArmoredCarGoal.isDriving(mob, v) || PatrolTankEntity.gunner(mob, v)) ? v : null;
        if (mount != mob.getVehicle()) {
            mount = mob.getVehicle();
            contact = null;
            dangerUntil = nextScan = 0;
        }
        if (BattleOrders.tagged(mob, "dr_passive")) {
            resetOrder();
            return;
        }
        if (BattleOrders.standGround(mob)) dangerUntil = 0;
        // Retaliate immediately when a gun infantryman takes a hit instead of waiting for
        // the next scheduled scan. Target validation still runs through hostile() and
        // canAttack(), so walls, friendly fire and creative spectators stay excluded.
        if (car == null) {
            LivingEntity hurtBy = mob.getLastHurtByMob();
            if (hurtBy != lastHurtBy) {
                lastHurtBy = hurtBy;
                if (hurtBy != null && gunInfantry() && hostile(hurtBy) && mob.canAttack(hurtBy)) {
                    nextScan = now;
                }
            }
        }
        var order = mob.isPassenger() ? null : BattleOrders.playerOrder(mob);
        var player = order == null ? null : order.choose();
        if (player != null && (player.isPassenger() || player.isFallFlying())) player = null;
        // Keep the whole search open to armour/air contacts even when there is a closer walker.
        boolean launcher = !mob.isPassenger() && mob instanceof TerroristEntity npc && npc.role.launcher();
        if (!launcher && player != null && !mob.canAttack(player)) player = null;
        if (!launcher && pursued != player) nextScan = now;
        pursued = launcher ? null : player;
        if (updateAlert(car)) return;
        // A tank already engaging the reported vehicle can finish its manoeuvre while sight lasts.
        if (support != null && (now >= support.until && !(wing != 0 && contact != null && recent(contact)
                && contact.getRootVehicle() == support.enemy.getRootVehicle()) || mob.getVehicle() != support.seat || !hostile(support.enemy)
                || support.enemy.getRootVehicle() instanceof VehicleEntity v && v.isWreck()
                || tank(support.enemy.getRootVehicle()) && !canFightTank(car))) {
            support = null;
            nextScan = 0;
        }
        int radius = tank(car) ? TANK_SIGHT : SIGHT;
        Entity origin = car != null ? car : mob;
        var current = mob.getTarget();
        if (current != null) {
            Entity root = current.getRootVehicle();
            Vec3 point = aimPoint(root);
            if (pursued != null && current != pursued || !hostile(current) || !mob.canAttack(current)
                    || origin.distanceToSqr(root) > radius * radius
                    || (car != null && !facing(car, point))) {
                current = null;
            } else if (car == null && now < nextScan && recentTrack(current, point)) {
                // Do not update seenAt. In particular, a cached track cannot authorise a shot.
            } else if ((point = checkSight(car, current, point)) != null) {
                lastSeen = point;
                seenAt = now;
                if (tank(root) && !canFightTank(car) && !BattleOrders.standGround(mob)) {
                    danger = point;
                    dangerUntil = now + 90;
                    current = null;
                }
            } else if (car != null || current != contact || now - seenAt > 80
                    || support != null && !((ArmedNpc) mob).combat().movement.usingCover()) {
                current = null;
            }
        }

        if (current == null && mob instanceof TerroristEntity && mob.getTarget() instanceof Player) nextScan = now;
        if (now >= nextScan) {
            int base = BattleOrders.tagged(mob, "dr_aggressive") ? 4 : gunInfantry() ? 6 : 10;
            int stagger = gunInfantry() ? Math.floorMod(mob.getId(), 3) : Math.floorMod(mob.getId(), 5);
            nextScan = now + base + stagger;
            boolean counterArmor = canFightTank(car);
            double closestTank = Double.MAX_VALUE;
            boolean retained = current != null && seenAt == now;
            int bestTier = retained ? targetTier(current) : Integer.MAX_VALUE;
            double best = retained ? rank(current, origin) * 0.75 : Double.MAX_VALUE;
            var candidates = CombatWork.of(mob.level()).nearby(origin, radius, VillageRaids.isRaider(mob),
                    BattleOrders.extraTargets(mob));
            // A newly joined player can already be in the server player list before the
            // spatial index catches up. Still scan the area for visible armour threats.
            Entity priority = player != null ? player : BattleOrders.target(mob);
            if (priority instanceof LivingEntity preferred && (preferred == player || BattleOrders.designated(mob, preferred))
                    && !candidates.contains(preferred)) {
                candidates = new ArrayList<>(candidates);
                candidates.add(preferred);
            }
            for (var other : candidates) {
                if (!hostile(other)) continue;
                Entity root = other.getRootVehicle();
                double distance = origin.distanceToSqr(root);
                if (distance > radius * radius || root instanceof VehicleEntity vehicle && vehicle.isWreck()) continue;
                if (tank(root) && (!counterArmor || car == null && distance < 12 * 12)) {
                    if (!BattleOrders.standGround(mob) && distance < closestTank && visible(car, aimPoint(root))) {
                        closestTank = distance;
                        danger = aimPoint(root);
                        dangerUntil = now + 90;
                    }
                    continue;
                }
                if (pursued != null && other != pursued) continue;
                int tier = targetTier(other);
                if (tier > bestTier) continue;
                double score = rank(other, origin);
                if ((tier == bestTier && score >= best) || !mob.canAttack(other)) continue;
                Vec3 point = visiblePoint(car, root, aimPoint(root));
                if (point == null) continue;
                current = other;
                bestTier = tier;
                best = score;
                lastSeen = point;
                seenAt = now;
            }
            if (current != null && seenAt == now) {
                sightTarget = current.getId();
                sightChecked = now;
            }
            if (current == null && support == null && danger() == null && attacker == null) {
                if (++idleScans >= 6 && mob.level().getNearestPlayer(mob, radius) == null)
                    nextScan += 10;
            } else idleScans = 0;
        }
        if (danger() != null) current = null;
        else if (launcher) {
            var npc = (TerroristEntity) mob;
            if (player != null && (current == player || current == null && support == null)) pursued = player;
            if (current != null) npc.weapons.select(LauncherAttackGoal.onFoot(current));
        }
        if (current == null) lastSeen = null;
        contact = current;
        if (mob.getTarget() != current) mob.setTarget(current);
    }

    // Keep the old ordering between combat contacts. Neither distance, a support
    // call nor the current-target discount can put a civilian ahead of a player.
    private int targetTier(LivingEntity other) {
        if (mob instanceof TerroristEntity npc && !mob.isPassenger() && npc.role.launcher()
                && LauncherAttackGoal.targetFor(npc, other) != null) return -1;
        return mob instanceof TerroristEntity && other instanceof CivilianEntity ? 1 : 0;
    }

    private double rank(LivingEntity other, Entity origin) {
        if (BattleOrders.designated(mob, other)) return 0;
        double distance = origin.distanceToSqr(other.getRootVehicle());
        if (support != null && other == support.enemy) distance *= .08;
        if (mount instanceof VehicleEntity car && PatrolTankEntity.gunner(mob, car) && tank(other.getRootVehicle()))
            return distance * 4;
        if (mob instanceof TerroristEntity npc && npc.role.launcher() && other.isPassenger()) return distance * 0.02;
        return other == mob.getLastHurtByMob() ? distance * 0.65 : distance;
    }
}
