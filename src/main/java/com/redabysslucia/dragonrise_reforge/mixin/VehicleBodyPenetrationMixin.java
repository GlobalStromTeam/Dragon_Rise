package com.redabysslucia.dragonrise_reforge.mixin;

import cn.solarmoon.spark_core.physics.PhysicsHost;
import com.atsuishio.superbwarfare.physics.ModuleParts;
import com.atsuishio.superbwarfare.physics.NativeAssemblyModule;
import com.atsuishio.superbwarfare.physics.NativeHullPlan;
import com.atsuishio.superbwarfare.physics.TrackedDriveModule;
import com.atsuishio.superbwarfare.physics.TurretMountModule;
import com.atsuishio.superbwarfare.physics.VehicleBody;
import com.jme3.bullet.objects.PhysicsRigidBody;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.events.ObbTerrainFilter;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 每次原生刚体装配拥有独立的地形过滤与回推状态。 */
@Mixin(value = VehicleBody.class, remap = false)
public abstract class VehicleBodyPenetrationMixin {
    @Unique
    private ObbTerrainFilter dr$terrain;
    @Unique
    private boolean dr$penErrorLogged;

    @Redirect(method = "buildNativeAssembly", require = 1, at = @At(value = "INVOKE", target =
            "Lcom/atsuishio/superbwarfare/physics/NativeAssemblyModule;constructOnServerThread("
            + "Ljava/lang/String;Lcn/solarmoon/spark_core/physics/PhysicsHost;"
            + "Lcom/jme3/bullet/objects/PhysicsRigidBody;Lcom/atsuishio/superbwarfare/physics/NativeHullPlan;"
            + "Lnet/minecraft/world/phys/Vec3;Lorg/joml/Quaternionf;)Lcom/atsuishio/superbwarfare/physics/ModuleParts;"))
    private ModuleParts dr$configureTerrain(NativeAssemblyModule module, String tag, PhysicsHost host,
            PhysicsRigidBody hull, NativeHullPlan plan, Vec3 position, Quaternionf rotation) {
        var parts = module.constructOnServerThread(tag, host, hull, plan, position, rotation);
        VehicleBody self = (VehicleBody) (Object) this;
        if (self.getGroundModule() == null || !self.getVehicleId().startsWith(Dragonrise_reforge.MODID + ":")) {
            return parts;
        }
        if (module == self.getGroundModule()) {
            dr$terrain = new ObbTerrainFilter(host.getPhysicsLevel(), hull, plan,
                    module instanceof TrackedDriveModule tracked ? tracked : null, parts.getBodies());
        } else if (module instanceof TurretMountModule) {
            parts.getBodies().forEach(ObbTerrainFilter::ignoreTerrain);
        }
        return parts;
    }

    @Inject(method = "capture", at = @At("TAIL"), require = 1)
    private void dr$limitPenetration(CallbackInfo ci) {
        if (dr$terrain == null) return;
        VehicleBody self = (VehicleBody) (Object) this;
        if (self.getClosed()) return;
        try {
            dr$terrain.afterSolve(self.getCurrentSample(), self.getMassKg());
        } catch (RuntimeException error) {
            if (!dr$penErrorLogged) {
                dr$penErrorLogged = true;
                Dragonrise_reforge.LOGGER.error("OBB penetration push-back failed for {}", self.getVehicleId(), error);
            }
        }
    }
}
