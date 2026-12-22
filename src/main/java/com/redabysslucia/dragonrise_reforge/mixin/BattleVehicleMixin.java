package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.events.BattleScores;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VehicleEntity.class)
public abstract class BattleVehicleMixin {
    @Unique private String dragonrise$attacker;
    @Unique private long dragonrise$creditUntil;
    @Unique private float dragonrise$beforeHit;
    @Unique private boolean dragonrise$reported;

    @Inject(method = "baseTick", at = @At("TAIL"))
    private void dragonrise$status(CallbackInfo ci) {
        BattleScores.vehicleTick((VehicleEntity)(Object)this);
    }

    @Inject(method = "onHurt", at = @At("HEAD"), remap = false)
    private void dragonrise$beforeDamage(float amount, Entity source, boolean send, CallbackInfo ci) {
        if (send) dragonrise$beforeHit = ((VehicleEntity)(Object)this).getHealth();
    }

    @Inject(method = "onHurt", at = @At("RETURN"), remap = false)
    private void dragonrise$afterDamage(float amount, Entity source, boolean send, CallbackInfo ci) {
        var car = (VehicleEntity)(Object)this;
        if (!send || car.level().isClientSide || car.isWreck() || dragonrise$beforeHit <= 0) return;
        float loss = dragonrise$beforeHit - Math.max(0, car.getHealth());
        if (loss <= 0) return;
        var player = BattleScores.player(source);
        dragonrise$attacker = player == null ? null : player.getScoreboardName();
        dragonrise$creditUntil = car.level().getGameTime() + 200;
        BattleScores.damage(player, loss);
    }

    // SBW sets isWreck before calling destroy, including on hulls discarded in this same tick.
    @Inject(method = "destroy", at = @At("HEAD"), remap = false)
    private void dragonrise$destroyed(CallbackInfo ci) {
        var car = (VehicleEntity)(Object)this;
        if (dragonrise$reported || !car.isWreck() || !(car.level() instanceof ServerLevel level)) return;
        dragonrise$reported = true;
        BattleScores.destroyed(car, level.getGameTime() <= dragonrise$creditUntil ? dragonrise$attacker : null);
    }

    @Inject(method = "generateWreckageLoot", at = @At("HEAD"), remap = false, cancellable = true)
    private void dragonrise$noDrops(CallbackInfo ci) {
        if (((VehicleEntity)(Object)this).getTags().contains("dr_no_drop")) ci.cancel();
    }
}
