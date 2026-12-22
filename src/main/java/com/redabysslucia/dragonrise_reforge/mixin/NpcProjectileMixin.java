package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.projectile.FastThrowableProjectile;
import com.redabysslucia.dragonrise_reforge.entities.ArmedNpc;
import com.redabysslucia.dragonrise_reforge.entities.LoadedFlight;
import com.redabysslucia.dragonrise_reforge.entities.PatrolTankEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep NPC fire inside the loaded battle. Player projectiles retain SBW's chunk tickets. */
@Mixin(FastThrowableProjectile.class)
public abstract class NpcProjectileMixin {
    @Unique private boolean dragonrise$identified;
    @Unique private boolean dragonrise$npcRound;
    @Unique private boolean dragonrise$lastSegment;

    @Inject(method = "tick()V", at = @At("HEAD"), require = 1)
    private void dragonrise$limitFlight(CallbackInfo ci) {
        var shot = (FastThrowableProjectile)(Object)this;
        if (shot.level().isClientSide) return;
        if (!dragonrise$identified) {
            dragonrise$identified = true;
            var owner = shot.getOwner();
            dragonrise$npcRound = owner instanceof ArmedNpc
                    || owner instanceof PatrolTankEntity tank && tank.getActiveDriver() instanceof ArmedNpc;
        }
        if (!dragonrise$npcRound) return;
        var motion = shot.getDeltaMovement();
        double fraction = LoadedFlight.limit(shot.level(), shot.position(), motion);
        if (fraction < 1) {
            // Let SBW process collisions before the boundary, even on a high-velocity shell.
            shot.setDeltaMovement(motion.scale(fraction));
            dragonrise$lastSegment = true;
        }
    }

    @Redirect(method = "tick()V", require = 1, at = @At(value = "INVOKE", remap = false,
            target = "Lcom/atsuishio/superbwarfare/entity/projectile/FastThrowableProjectile;forceLoadChunk()Z"))
    private boolean dragonrise$needsTickets(FastThrowableProjectile shot) {
        return !dragonrise$npcRound && shot.forceLoadChunk();
    }

    @Inject(method = "tick()V", at = @At("RETURN"), require = 1)
    private void dragonrise$endFlight(CallbackInfo ci) {
        if (dragonrise$lastSegment) ((FastThrowableProjectile)(Object)this).discard();
    }
}
