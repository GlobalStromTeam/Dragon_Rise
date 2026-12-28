package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.AirPhysicsProfile;
import com.atsuishio.superbwarfare.physics.NativeAirPlan;
import com.atsuishio.superbwarfare.physics.NativeTrackedPlan;
import com.atsuishio.superbwarfare.physics.NativeWheeledPlan;
import com.atsuishio.superbwarfare.physics.TrackedPhysicsProfile;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.atsuishio.superbwarfare.physics.WheeledPhysicsProfile;
import com.atsuishio.superbwarfare.physics.ground.GroundDriveConfig;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.utils.VariableEngineVehicle;
import com.redabysslucia.dragonrise_reforge.powertrain.FlightDrive;
import com.redabysslucia.dragonrise_reforge.powertrain.GroundDrive;
import com.redabysslucia.dragonrise_reforge.powertrain.TrackGrounding;
import com.redabysslucia.dragonrise_reforge.util.AdvancedDrivingHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 在游戏线程把载具与即将交给 Spark 的原生驱动配置关联起来。 */
@Mixin(value = VehiclePhysics.class, remap = false)
public abstract class VehicleEnginePhysicsMixin {
    // serverInput 用同一个位图更新实体和原生行走模块，须在两者读取前只转换一次。
    @ModifyVariable(method = "serverInput", at = @At("HEAD"), argsOnly = true, require = 1)
    private short dragonrise$manualKeys(short keys, VehicleEntity vehicle) {
        return AdvancedDrivingHooks.filterKeys(vehicle, keys);
    }

    // 在装配时校正一次，后续的物理快照沿用同一份履带板定位。
    @ModifyVariable(method = "planTrackedAssembly", at = @At("STORE"), require = 1)
    private NativeTrackedPlan dragonrise$seatTracks(NativeTrackedPlan plan, VehicleEntity vehicle,
                                                     TrackedPhysicsProfile profile) {
        if (!profile.getVehicleId().startsWith(Dragonrise_reforge.MODID + ":")) return plan;
        var bones = vehicle.getBoneRuntime();
        return TrackGrounding.align(plan, bones::bindPivotData, bones::bindRotationData, bones::bindCubes);
    }

    // SBW 在两类底盘装配末尾都读取一次实际驱动配置，用它计算涉水参数。
    @Redirect(method = "planWheeledAssembly", require = 1, at = @At(value = "INVOKE", target =
            "Lcom/atsuishio/superbwarfare/physics/NativeWheeledPlan;getDriveConfig()"
            + "Lcom/atsuishio/superbwarfare/physics/ground/GroundDriveConfig;"))
    private GroundDriveConfig dragonrise$bindWheeled(NativeWheeledPlan plan, VehicleEntity vehicle,
                                                       WheeledPhysicsProfile profile) {
        GroundDriveConfig config = plan.getDriveConfig();
        GroundDrive.bind(vehicle, config);
        return config;
    }

    @Redirect(method = "planTrackedAssembly", require = 1, at = @At(value = "INVOKE", target =
            "Lcom/atsuishio/superbwarfare/physics/NativeTrackedPlan;getDriveConfig()"
            + "Lcom/atsuishio/superbwarfare/physics/ground/GroundDriveConfig;"))
    private GroundDriveConfig dragonrise$bindTracked(NativeTrackedPlan plan, VehicleEntity vehicle,
                                                       TrackedPhysicsProfile profile) {
        GroundDriveConfig config = plan.getDriveConfig();
        GroundDrive.bind(vehicle, config);
        return config;
    }

    @Inject(method = "planAirAssembly", at = @At("RETURN"), require = 1)
    private void dragonrise$bindAir(VehicleEntity vehicle, AirPhysicsProfile profile,
                                    CallbackInfoReturnable<NativeAirPlan> cir) {
        if (cir.getReturnValue() != null && vehicle instanceof VariableEngineVehicle vtol && vtol.usesThrustOnly()) {
            FlightDrive.markThrustOnly(cir.getReturnValue().getAirSpec());
        }
    }
}
