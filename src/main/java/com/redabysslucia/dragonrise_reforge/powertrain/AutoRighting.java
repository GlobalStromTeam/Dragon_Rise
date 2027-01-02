package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.atsuishio.superbwarfare.data.vehicle.subdata.VehicleType;
import com.google.common.collect.MapMaker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import org.joml.Vector3f;
import java.util.Map;

/** Server-side roll assist. Keep the native assembly, joints, passengers and snapshot stream intact. */
final class AutoRighting {
    private static final Map<VehicleEntity, Attempt> ATTEMPTS = new MapMaker().weakKeys().makeMap();
    private static final int REST_TICKS = 24;
    private static final double START_COS = Math.cos(Math.toRadians(72));
    private static final double FINISH_COS = Math.cos(Math.toRadians(12));

    private static final class Attempt {
        int rest, cooldown, attempts, age, stalled, lostContact;
        Vec3 heading, lastStart;
        double direction, best;
        void stop(boolean success) {
            heading = null;
            age = rest = stalled = lostContact = 0;
            cooldown = success ? 80 : 100 * attempts;
        }
    }

    private AutoRighting() {}

    static boolean eligible(VehicleEntity v) {
        // The towable PaK 40 has a ground drivetrain but is a Defense emplacement.
        return AdvancedDriving.ground(v) && v.computed().getType() != VehicleType.DEFENSE;
    }

    static void tick(VehicleEntity v) {
        var physics = VehiclePhysics.INSTANCE;
        if (!(v.level() instanceof ServerLevel level)) return;
        var q = physics.currentRotation(v);
        var state = ATTEMPTS.get(v);
        if (q == null || !q.isFinite()) {
            if (state != null) ATTEMPTS.remove(v);
            return;
        }
        // Fast path for upright traffic. Only a tipped vehicle needs model and terrain checks.
        if (state == null && 1-2*(q.x*q.x+q.z*q.z) > START_COS) return;
        if (!eligible(v) || !physics.hasGroundDrive(v) || !v.isAlive() || v.isWreck() || v.getHealth() <= 0) {
            if (state != null) ATTEMPTS.remove(v);
            return;
        }
        var up = q.transformPositiveY(new Vector3f());
        if (state == null) {
            state = new Attempt();
            ATTEMPTS.put(v, state);
        }
        if (state.cooldown > 0) { state.cooldown--; return; }
        if (state.heading == null && up.y > START_COS) {
            if (up.y > .75) ATTEMPTS.remove(v);
            state.rest = 0;
            return;
        }
        var nose = q.transformPositiveZ(new Vector3f());
        Vec3 spin = physics.currentAngularVelocity(v);
        Vec3 velocity = physics.currentVelocity(v);
        if (spin == null || velocity == null || !Double.isFinite(spin.lengthSqr()+velocity.lengthSqr())
                || Math.abs(nose.y) > .68 || v.isPassenger() || v.isTowingAny() || !v.getTowedByUUID().isBlank()
                || v.isInWater() || v.isInLava() || v.isNoGravity()) {
            if (state.heading != null) state.stop(false);
            state.rest = 0;
            return;
        }

        boolean contact = physics.isGrounded(v);
        if (state.heading == null) {
            // Wheels and roof panels can lose contact for a few samples while settling.
            if (velocity.lengthSqr() > 1.44 || spin.lengthSqr() > .16) {
                state.rest = 0;
                return;
            }
            if (!contact) {
                if (++state.lostContact > 6) state.rest = 0;
                return;
            }
            state.lostContact = 0;
            if (state.attempts >= 3) {
                if (v.position().distanceToSqr(state.lastStart) < 4) return;
                state.attempts = 0;
            }
            if (++state.rest < REST_TICKS) return;
            state.heading = new Vec3(nose.x,0,nose.z).normalize();
            Vec3 right = right(state.heading);
            double side = up.x*right.x + up.z*right.z;
            state.direction = side >= 0 ? 1 : -1;
            state.best = up.y;
            if (!clear(level,v,state.heading,state.direction)) {
                state.direction *= -1;
                if (up.y > -.90 || !clear(level,v,state.heading,state.direction)) {
                    // A wall is not a failed motor attempt. Recheck slowly in case it is removed.
                    state.stop(false);
                    state.cooldown = 60;
                    return;
                }
            }
            state.attempts++;
            state.lastStart = v.position();
        }
        if (++state.age > 120 || velocity.lengthSqr() > 49 || spin.lengthSqr() > 12.25
                || velocity.y > 3.4 || Math.abs(velocity.dot(state.heading)) > 2.5) {
            state.stop(false);
            return;
        }
        if (!contact) {
            if (++state.lostContact > 18) state.stop(false);
            return;
        }
        state.lostContact = 0;
        if (up.y > state.best+.025) { state.best = up.y; state.stalled = 0; }
        if (++state.stalled > 30 || (state.age%6 == 0 && up.y < .70 && !clear(level,v,state.heading,state.direction))) {
            state.stop(false);
            return;
        }
        Vec3 forward = state.heading, right = right(forward);
        double remaining = Math.atan2(up.x*right.x + up.z*right.z,up.y);
        double pitch = Math.asin(Mth.clamp(nose.y,-1,1));
        double yaw = Math.atan2(nose.x*right.x+nose.z*right.z,nose.x*forward.x+nose.z*forward.z);
        if (Math.abs(yaw) > 1.05) { state.stop(false); return; }

        // Velocity servo in world space. Lock the side through the +/-pi discontinuity.
        double rate = Math.min(1.75, 3.5/Math.max(1,v.getBbWidth()*.50));
        double roll = up.y < -.5 ? state.direction*rate : Mth.clamp(remaining*2.6,-rate,rate);
        var wanted = forward.scale(roll).add(right.scale(Mth.clamp(pitch*2,-.65,.65)))
                .add(0,Mth.clamp(-yaw*2,-.65,.65),0);
        var change = wanted.subtract(spin);
        double limit = Math.min(1.4,.25+state.age*.13);
        if (change.lengthSqr() > limit*limit) change = change.normalize().scale(limit);
        physics.angularImpulse(v,change);
        if (up.y > FINISH_COS) state.stop(true);
    }

    private static Vec3 right(Vec3 heading) { return new Vec3(heading.z,0,-heading.x); }

    // Require a loaded, solid landing strip with headroom. Never force-load terrain or delete blocks.
    private static boolean clear(ServerLevel level, VehicleEntity v, Vec3 heading, double direction) {
        Vec3 side = right(heading).scale(-direction);
        double radius = Mth.clamp(v.getBbWidth()*.45,.7,3);
        double height = Math.max(v.getBbHeight(),radius*1.65);
        var origin = v.position().add(0,1,0);
        double base = Double.NaN;
        double spacing = radius/Math.ceil(radius);
        int steps = (int)Math.ceil(radius);
        for (int row=0;row<=2*steps+2;row++) for (int col=0;col<=2*steps;col++) {
            int along = (row%2 == 0 ? -1 : 1)*((row+1)/2);
            var p = origin.add(heading.scale(along*spacing)).add(side.scale(col*spacing));
            var pos = BlockPos.containing(p);
            if (!level.hasChunksAt(pos.offset(-1,0,-1),pos.offset(1,0,1))
                    || !level.getWorldBorder().isWithinBounds(pos)) return false;
            var hit = level.clip(new ClipContext(p,p.add(0,-height-3,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,v));
            if (hit.getType()!=HitResult.Type.BLOCK || hit.getDirection()!=Direction.UP
                    || !level.getFluidState(hit.getBlockPos()).isEmpty()) return false;
            Vec3 ground = hit.getLocation();
            if (Double.isNaN(base)) base = ground.y;
            if (Math.abs(ground.y-base) > .65) return false;
            var column = new AABB(ground.add(-.51,.08,-.51),ground.add(.51,height+.4,.51));
            if (column.maxY>=level.getMaxBuildHeight() || !level.noCollision(v,column)) return false;
        }
        return true;
    }
}
