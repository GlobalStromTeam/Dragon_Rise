package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsApi;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Commands SBW's pitch/yaw sticks, bank, throttle and seat weapons on the logical server. */
final class PilotGoal extends Goal {
    private final TerroristEntity pilot;
    private VehicleEntity craft;
    private ServerPlayer contact;
    private Vec3 lastSeen, departure, checkpoint;
    private int lost, nextScan, nextShot, burst, breakUntil, checkAt, recoverUntil;
    private boolean jet, visible;
    private double terrain;

    PilotGoal(TerroristEntity pilot) {
        this.pilot = pilot;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    static boolean controls(TerroristEntity npc, VehicleEntity v) {
        return npc.role == TerroristEntity.Role.PILOT && AirRaid.supports(v)
                && v.getActiveDriver() == npc && v.getSeatIndex(npc) == 0;
    }

    @Override public boolean canUse() {
        return pilot.getVehicle() instanceof VehicleEntity v && controls(pilot, v) && !v.isWreck();
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void start() {
        craft = (VehicleEntity) pilot.getVehicle();
        jet = craft instanceof Mig29mEntity;
        pilot.getNavigation().stop();
        pilot.setTarget(null);
        contact = null;
        checkpoint = craft.position();
        lastSeen = checkpoint;
        checkAt = pilot.tickCount + 100;
        nextScan = lost = burst = recoverUntil = breakUntil = 0;
        nextShot = pilot.tickCount + (jet ? 6 : 25);
        terrain = AirRaid.ground((ServerLevel) craft.level(), checkpoint);
    }

    static void release(VehicleEntity craft) {
        input(craft, (short) 0, 0, 0);
    }

    // NPC 没有玩家移动包。同步实体按键，并将同一份输入交给原生飞控。
    private static void input(VehicleEntity craft, short keys, double yaw, double pitch) {
        craft.processInput(keys);
        craft.mouseInput(yaw, pitch);
        if (!(craft.level() instanceof ServerLevel level)) return;
        var body = VehiclePhysics.INSTANCE.readyBody$superbwarfare(craft);
        if (body == null || body.getAirModule() == null) return;
        body.getAirModule().setPilotInput(body, keys, null);
        body.getAirModule().setMouseStick(body, level, yaw, pitch);
    }

    @Override public void stop() {
        if (craft != null && craft.getActiveDriver() == pilot) release(craft);
        craft = null;
        contact = null;
    }

    private boolean sees(ServerPlayer player) {
        if (player == null || !player.isAlive() || player.level() != craft.level() || !pilot.canAttack(player)
                || player.getRootVehicle() == craft || craft.distanceToSqr(player) > 168 * 168) return false;
        return CombatSenses.clear(craft, craft.getEyePosition(), CombatSenses.aimPoint(player.getRootVehicle()));
    }

    private void observe(ServerLevel level) {
        visible = sees(contact);
        if (pilot.tickCount >= nextScan) {
            nextScan = pilot.tickCount + 10;
            double best = visible ? craft.distanceToSqr(contact) * .65 : Double.MAX_VALUE;
            var data = pilot.getPersistentData();
            for (var p : level.players()) {
                double score = craft.distanceToSqr(p);
                if (BattleOrders.designated(pilot, p)) score = 0;
                else if (data.hasUUID(AirRaid.TARGET) && data.getUUID(AirRaid.TARGET).equals(p.getUUID())) score *= .4;
                if (score < best && sees(p)) {
                    contact = p;
                    visible = true;
                    best = score;
                }
            }
        }
        if (visible) {
            lastSeen = CombatSenses.aimPoint(contact.getRootVehicle());
            lost = 0;
        } else {
            lost++;
            if (lost >= 60) contact = null;
        }
    }

    @Override public void tick() {
        if (pilot.getVehicle() != craft || !controls(pilot, craft) || craft.isWreck()) return;
        var level = (ServerLevel) craft.level();
        if (craft.getEnergy() <= 0 || craft.getHealth() <= .1 * craft.getMaxHealth()) {
            release(craft);
            AirRaid.dismiss(craft);
            return;
        }
        observe(level);
        if (lost > 160 && AirRaid.dismiss(craft)) return;
        int now = pilot.tickCount;
        Vec3 velocity = VehiclePhysicsApi.getVelocityMps(craft);
        Vec3 motion = velocity == null ? craft.getDeltaMovement() : velocity.scale(1.0 / 20.0);
        Vec3 forward = Vec3.directionFromRotation(0, craft.getYRot());
        if (now >= checkAt) {
            if (craft.distanceToSqr(checkpoint) < 4 && (jet || craft.onGround() || craft.horizontalCollision))
                recoverUntil = now + 40;
            checkpoint = craft.position();
            checkAt = now + 60;
        }
        if (now % 4 == 0) {
            Vec3 course = motion.horizontalDistance() > .1 ? flat(motion).normalize() : forward;
            terrain = floorAhead(level, craft.position(), course, jet ? 50 : 22);
        }
        Vec3 aim = lastSeen;
        if (visible) {
            var target = contact.getRootVehicle();
            Vec3 lead = target.getDeltaMovement().scale(jet ? 24 : craft.distanceTo(target) / 24);
            if (lead.lengthSqr() < 144) aim = aim.add(lead);
        }
        double height = craft.getY() - terrain;
        boolean avoid = height < (jet ? 22 : 12) || now < recoverUntil;
        if (jet) fixedWing(aim, motion, forward, avoid);
        else helicopter(aim, motion, forward, avoid);
    }

    static double floorAhead(ServerLevel level, Vec3 pos, Vec3 course, int distance) {
        double top = AirRaid.ground(level, pos);
        Vec3 side = new Vec3(course.z, 0, -course.x).scale(5);
        for (int i = 0; i <= distance; i += 4) {
            Vec3 point = pos.add(course.scale(i));
            top = Math.max(top, Math.max(AirRaid.ground(level, point),
                    Math.max(AirRaid.ground(level, point.add(side)), AirRaid.ground(level, point.subtract(side)))));
        }
        return top;
    }

    private static Vec3 flat(Vec3 d) { return new Vec3(d.x, 0, d.z); }

    private double turn(Vec3 direction) {
        return Mth.wrapDegrees(Math.toDegrees(Math.atan2(-direction.x, direction.z)) - craft.getYRot());
    }

    private void helicopter(Vec3 aim, Vec3 velocity, Vec3 forward, boolean avoid) {
        Vec3 delta = aim.subtract(craft.position());
        double range = delta.horizontalDistance();
        double yaw = turn(delta);
        double speed = velocity.dot(forward);
        double altitude = Math.max(terrain + 22, aim.y + 23);
        double climb = Mth.clamp((altitude - craft.getY()) * .035, -.19, .30);
        double collective = Mth.clamp(.55 + (climb - velocity.y) * 1.05, .31, .99);
        int keys = craft.getPower() < collective * .12 - .002 ? 4 : craft.getPower() > collective * .12 + .002 ? 32 : 0;
        boolean run = !avoid && visible && range > 44 && range < 112 && speed < .49
                && Math.abs(yaw) < 24 && pilot.tickCount >= breakUntil;
        var rockets = craft.getGunData("Rocket");
        String weapon = craft instanceof Mi24pEntity && (range < 65 || rockets == null || rockets.ammo.get() <= 0)
                ? "Cannon" : "Rocket";
        int slot = weapon.equals("Rocket") ? 0 : 1;
        craft.setWeaponIndex(0, slot);
        Vec3 muzzle = craft.getShootPos(weapon, 1);
        Vec3 ray = aim.subtract(muzzle);
        double pitch = Mth.clamp((range - 67) * .85 - speed * 65, -26, 24);
        if (run) {
            pitch = Math.toDegrees(Math.atan2(-ray.y, ray.horizontalDistance()));
            if (pilot.tickCount >= nextShot && craft.getShootVec(weapon, 1).normalize().dot(ray.normalize()) > .9985
                    && fire(weapon, muzzle, aim, slot == 0 ? 7 : 3)) {
                if (++burst >= (slot == 0 ? 3 : 6)) {
                    burst = 0;
                    nextShot = breakUntil = pilot.tickCount + 58;
                }
            }
        }
        if (avoid) {
            keys = 4;
            pitch = Mth.clamp(-speed * 48, -20, 20);
            if (pilot.tickCount < recoverUntil) yaw = 45;
        } else if (Math.abs(yaw) > 55 || !visible && lost > 60) pitch = -speed * 45;
        double slip = velocity.dot(new Vec3(-forward.z, 0, forward.x));
        double bank = Mth.clamp(-slip * 70, -16, 16);
        steer(keys, yaw, pitch, bank);
    }

    private void fixedWing(Vec3 aim, Vec3 motion, Vec3 forward, boolean avoid) {
        Vec3 delta = aim.subtract(craft.position());
        int now = pilot.tickCount;
        if (now >= breakUntil && delta.horizontalDistance() < 18) {
            departure = forward;
            breakUntil = now + 20;
        }
        double yaw = turn(now < breakUntil ? departure : delta);
        double altitude = Math.max(terrain + 42, aim.y + 46);
        double pitch = Mth.clamp((craft.getY() - altitude) * .5 + motion.y * 16 - 3, -17, 9);
        double bank = Mth.clamp(yaw * .85, -45, 45);
        int keys = motion.horizontalDistance() < 1.8 ? 4 : motion.horizontalDistance() > 2.35 ? 32 : 0;
        if (avoid) {
            keys = 4 | 256;
            pitch = -18;
            bank = 0;
        } else if (visible && now >= nextShot && now >= breakUntil && Math.abs(yaw) < 16
                && !(contact.getRootVehicle() instanceof VehicleEntity v && v.isAerialVehicle())) {
            bomb(aim, motion);
        }
        steer(keys, yaw, pitch, bank);
    }

    private void bomb(Vec3 aim, Vec3 motion) {
        var gun = craft.getGunData("Pylon4");
        if (gun == null || gun.selectedAmmoType.get() != 2) return;
        craft.setWeaponIndex(0, 4);
        var muzzle = craft.getShootPos("Pylon4", 1);
        Vec3 d = aim.subtract(muzzle);
        double gravity = craft.getProjectileGravity("Pylon4");
        if (gravity <= 0 || d.y >= -16) return;
        var speed = motion.normalize().scale(craft.getProjectileVelocity("Pylon4"));
        double time = (speed.y + Math.sqrt(speed.y * speed.y - 2 * gravity * d.y)) / gravity;
        if (speed.horizontalDistance() < .5 || d.dot(flat(speed)) <= 0
                || flat(speed.scale(time).subtract(d)).lengthSqr() > 7 * 7) return;
        if (fire("Pylon4", muzzle, aim, 12)) {
            departure = flat(motion).normalize();
            breakUntil = pilot.tickCount + 38;
            nextShot = pilot.tickCount + 90;
        }
    }

    private boolean fire(String weapon, Vec3 from, Vec3 aim, double radius) {
        var gun = craft.getGunData(weapon);
        if (gun == null || !weapon.equals(craft.getGunName(0)) || !gun.canShoot(craft.getAmmoSupplier())
                || !CombatSenses.clear(craft, from, aim) || FireLanes.blocked(pilot, from, aim, radius)) return false;
        craft.vehicleShoot(pilot, weapon, null, aim);
        nextShot = pilot.tickCount + (int)Math.ceil(1200.0 / Math.max(1, craft.vehicleWeaponRpm(weapon)));
        return true;
    }

    private void steer(int keys, double yaw, double pitch, double bank) {
        double roll = craft.getAttitudeRoll(1);
        if (roll < bank - 4) keys |= 2;
        if (roll > bank + 4) keys |= 1;
        double error = pitch - craft.getAttitudePitch(1);
        input(craft, (short) keys, Mth.clamp(yaw / 14, -1.5, 1.5),
                Mth.clamp(error / (jet ? 16 : 9), -1.5, 1.5));
    }
}
