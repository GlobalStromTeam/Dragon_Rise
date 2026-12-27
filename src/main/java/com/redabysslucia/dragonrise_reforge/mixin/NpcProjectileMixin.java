package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.projectile.FastThrowableProjectile;
import com.redabysslucia.dragonrise_reforge.entities.ArmedNpc;
import com.redabysslucia.dragonrise_reforge.entities.LoadedFlight;
import com.redabysslucia.dragonrise_reforge.entities.PatrolTankEntity;
import com.redabysslucia.dragonrise_reforge.entities.ProjectileFlight;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NPC fire and unguided ordnance stay inside ready terrain. Player missiles retain SBW guidance and tickets. */
@Mixin(FastThrowableProjectile.class)
public abstract class NpcProjectileMixin {
    @Unique private boolean dragonrise$identified;
    @Unique private boolean dragonrise$local;
    @Unique private boolean dragonrise$lastSegment;
    @Unique private boolean dragonrise$shortened;
    @Unique private Vec3 dragonrise$start;

    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true, require = 1)
    private void dragonrise$limitFlight(CallbackInfo ci) {
        var shot = (FastThrowableProjectile)(Object)this;
        if (!(shot.level() instanceof ServerLevel level)) return;
        if (!dragonrise$identified) {
            dragonrise$identified = true;
            var owner = shot.getOwner();
            boolean localRound = ProjectileFlight.local(shot);
            dragonrise$local = localRound || owner instanceof ArmedNpc
                    || owner instanceof PatrolTankEntity tank && tank.getActiveDriver() instanceof ArmedNpc;
            if (shot.forceLoadChunk() || localRound) {
                int cap = ProjectileFlight.maxTicks(shot);
                if (cap < shot.getLife()) {
                    shot.setLife(cap);
                    dragonrise$shortened = true;
                }
            }
        }
        // SBW's high-altitude fallback calls tick() without advancing tickCount.
        // SyncedTick advances there too and survives saving/loading.
        if (shot.forceLoadChunk() && shot.getSyncedTick() > shot.getLife()) {
            shot.discard();
            ci.cancel();
            return;
        }
        if (!dragonrise$local) return;
        dragonrise$start = shot.position();
        dragonrise$clip(shot, level, ci);
    }

    // AP penetration can reset position during onHit. Forge setPosRaw synchronously
    // requests the destination chunk, so recheck a changed origin before the second move.
    @Inject(method = "projectileMove", remap = false, at = @At("HEAD"), cancellable = true, require = 1)
    private void dragonrise$afterImpact(Level level, CallbackInfo ci) {
        if (!dragonrise$local) return;
        var shot = (FastThrowableProjectile)(Object)this;
        if (shot.isRemoved()) ci.cancel();
        else if (shot.position() != dragonrise$start) dragonrise$clip(shot, level, ci);
    }

    @Unique
    private void dragonrise$clip(FastThrowableProjectile shot, Level level, CallbackInfo ci) {
        var motion = shot.getDeltaMovement();
        double fraction = LoadedFlight.projectileLimit(level, shot.position(), motion);
        if (fraction <= 0) {
            shot.discard();
            ci.cancel();
        } else if (fraction < 1) {
            // Still let SBW resolve hits on this side of the boundary.
            shot.setDeltaMovement(motion.scale(fraction));
            dragonrise$lastSegment = true;
        }
    }

    @Redirect(method = "tick()V", require = 1, at = @At(value = "INVOKE", remap = false,
            target = "Lcom/atsuishio/superbwarfare/entity/projectile/FastThrowableProjectile;forceLoadChunk()Z"))
    private boolean dragonrise$needsTickets(FastThrowableProjectile shot) {
        return !dragonrise$local && !shot.isRemoved() && shot.forceLoadChunk();
    }

    @Inject(method = "tick()V", at = @At("RETURN"), require = 1)
    private void dragonrise$endFlight(CallbackInfo ci) {
        if (!dragonrise$local) return;
        var shot = (FastThrowableProjectile)(Object)this;
        // Discard at the safety cap before SBW's tickCount > life explosion. Native shorter
        // fuses still run normally. Non-always-ticking rounds must not freeze in lazy chunks.
        if (dragonrise$lastSegment || dragonrise$shortened && shot.getSyncedTick() >= shot.getLife()
                || !shot.isAlwaysTicking() && !((ServerLevel)shot.level()).isPositionEntityTicking(shot.blockPosition())) {
            shot.discard();
        }
    }
}
