package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.toolgun.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.atsuishio.superbwarfare.data.gun.GunData;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4d;
import java.util.Map;

@Mixin(VehicleEntity.class)
abstract class ToolVehicleMixin implements Tuning.Holder {
    @Unique private Tuning dr$tuning;
    @Unique private Float dr$savedHp;
    public Float dr$takeHealth() { Float hp=dr$savedHp; dr$savedHp=null; return hp; }

    // SBW clamps Health before Forge's join event can restore the per-save maximum.
    @Inject(method="readAdditionalSaveData",at=@At("TAIL"))
    private void dr$rememberHealth(net.minecraft.nbt.CompoundTag tag,org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (tag.contains("Health",99)) dr$savedHp=tag.getFloat("Health");
    }
    @Unique private Map<String,GunData> dr$bound;
    public Tuning dr$getTuning() { return dr$tuning; }
    public void dr$setTuning(Tuning t) { dr$tuning=t; dr$bound=null; }

    @Inject(remap=false,method="getGunDataMap", at=@At("RETURN"))
    private void dr$bind(CallbackInfoReturnable<Map<String,GunData>> ci) {
        if (dr$tuning == null || !dr$tuning.hasWeapons() || dr$bound == ci.getReturnValue()) return;
        dr$bound=ci.getReturnValue();
        Weapons.bind(dr$bound,dr$tuning.values);
    }

    @Inject(remap=false,method="getSeatTransform", at=@At("RETURN"), cancellable=true)
    private void dr$seat(int seat, float ticks, CallbackInfoReturnable<Matrix4d> ci) {
        if (dr$tuning==null) return;
        Vec3 d=dr$tuning.offset((VehicleEntity)(Object)this,seat,"seat",ticks);
        ci.setReturnValue(new Matrix4d(ci.getReturnValue()).translateLocal(d.x,d.y,d.z));
    }

    // Only influence normal boarding after SBW has checked locks, teams, passenger capacity and wrecks.
    @org.spongepowered.asm.mixin.injection.Redirect(method="interact",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/player/Player;startRiding(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean dr$entrance(net.minecraft.world.entity.player.Player player,net.minecraft.world.entity.Entity mount) {
        var v=(VehicleEntity)(Object)this;
        if (dr$tuning==null || mount!=v || v.getEntityIndexOverride()!=null) return player.startRiding(mount);
        int choice=-1;
        double nearest=2.25;
        for (int i=0;i<v.getMaxPassengers();i++) {
            if (v.getNthEntity(i)!=null || dr$tuning.values.getOrDefault("s"+i+".boarding",0d)!=1) continue;
            double distance=player.distanceToSqr(v.position().add(dr$tuning.offset(v,i,"entry",1)));
            if (distance<nearest) { choice=i; nearest=distance; }
        }
        if (choice<0) return player.startRiding(mount);
        int seat=choice;
        v.setEntityIndexOverride(passenger -> passenger==player ? seat : -1);
        try { return player.startRiding(mount); }
        finally { v.setEntityIndexOverride(null); }
    }

    @Inject(remap=false,method="getDismountLocationForIndex", at=@At("RETURN"), cancellable=true)
    private void dr$exit(LivingEntity passenger, int seat, CallbackInfoReturnable<Vec3> ci) {
        if (dr$tuning==null) return;
        var v=(VehicleEntity)(Object)this;
        Vec3 dest=ci.getReturnValue().add(dr$tuning.offset(v,seat,"exit",1));
        if (dest.equals(ci.getReturnValue())) return;
        var placement=com.atsuishio.superbwarfare.entity.vehicle.utils.VehicleDismountUtils.findSafePlacement(v,passenger,dest);
        if (placement!=null) {
            passenger.setPose(placement.getPose());
            ci.setReturnValue(placement.getPosition());
        }
    }
}
