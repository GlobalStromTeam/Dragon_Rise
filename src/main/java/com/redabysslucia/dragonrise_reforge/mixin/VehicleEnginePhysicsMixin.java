package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsModel;
import com.atsuishio.superbwarfare.data.vehicle.DefaultVehicleData;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.CollisionPart;
import com.atsuishio.superbwarfare.physics.RigidState;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.atsuishio.superbwarfare.physics.VehiclePhysicsSettings;
import com.atsuishio.superbwarfare.physics.VehiclePhysicsSpec;
import com.atsuishio.superbwarfare.physics.WheelStationSpec;
import com.atsuishio.superbwarfare.physics.tracked.TrackedDriveCommand;
import com.atsuishio.superbwarfare.physics.tracked.TrackedVehicleSpec;
import com.atsuishio.superbwarfare.physics.water.AmphibiousWaterSpec;
import com.atsuishio.superbwarfare.physics.water.AmphibiousWaterSpecResolver;
import com.redabysslucia.dragonrise_reforge.entities.RoadTransportEntity;
import com.redabysslucia.dragonrise_reforge.entities.utils.VariableEngineVehicle;
import com.redabysslucia.dragonrise_reforge.events.ObbTerrainFilter;
import com.redabysslucia.dragonrise_reforge.powertrain.Clutch;
import com.redabysslucia.dragonrise_reforge.powertrain.FlightDrive;
import com.redabysslucia.dragonrise_reforge.powertrain.GroundDrive;
import com.redabysslucia.dragonrise_reforge.powertrain.Steering;
import com.redabysslucia.dragonrise_reforge.util.GroundComEnforcer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** 游戏线程。常规车辆 tick 和服务器收到输入后立即刷新的路径必须服从相同的离合状态。 */
@Mixin(value = VehiclePhysics.class, remap = false)
public abstract class VehicleEnginePhysicsMixin {
    @Inject(method = "buildSpec", at = @At("RETURN"), require = 1)
    private void dragonrise$bindTransmission(Entity entity, RigidState state, VehiclePhysicsModel model,
                                              CallbackInfoReturnable<VehiclePhysicsSpec> cir) {
        if (entity instanceof VehicleEntity vehicle) {
            GroundDrive.bind(vehicle, cir.getReturnValue().getTransmissionSpec());
            if (vehicle instanceof VariableEngineVehicle vtol && vtol.usesThrustOnly()) {
                FlightDrive.markThrustOnly(cir.getReturnValue().getAirSpec());
            }
            // 本模组地面载具：OBB 编译出的 CHASSIS 组碰撞体不再与地形（方块地形 / 履带三角网格）碰撞
            ObbTerrainFilter.markIfApplicable(vehicle, cir.getReturnValue());
            // 本模组轮式载具：重心强制落到所有轮胎/轮站的中间
            GroundComEnforcer.enforce(vehicle, cir.getReturnValue());
        }
    }

    @Redirect(method = "buildSpec", require = 1, at = @At(value = "INVOKE", target =
            "Lcom/atsuishio/superbwarfare/physics/water/AmphibiousWaterSpecResolver;resolve("
            + "Ljava/lang/String;Lcom/atsuishio/superbwarfare/data/vehicle/DefaultVehicleData;"
            + "Lcom/atsuishio/superbwarfare/physics/VehiclePhysicsSettings;Ljava/util/List;Ljava/util/List;"
            + "Lcom/atsuishio/superbwarfare/physics/tracked/TrackedVehicleSpec;DD)"
            + "Lcom/atsuishio/superbwarfare/physics/water/AmphibiousWaterSpec;"))
    private AmphibiousWaterSpec dragonrise$water(AmphibiousWaterSpecResolver resolver, String id,
            DefaultVehicleData data, VehiclePhysicsSettings settings, List<CollisionPart> parts,
            List<WheelStationSpec> wheels, TrackedVehicleSpec tracked, double halfWidth, double height,
            Entity entity, RigidState state, VehiclePhysicsModel model) {
        var spec = resolver.resolve(id, data, settings, parts, wheels, tracked, halfWidth, height);
        return entity instanceof RoadTransportEntity road ? road.limitWaterSpeed(spec) : spec;
    }

    @Redirect(method = {"control", "refreshDriveInput"}, require = 2,
            at = @At(value = "INVOKE", target = "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;forwardInputDown()Z"))
    private boolean dragonrise$forward(VehicleEntity vehicle) {
        return vehicle.forwardInputDown() && Clutch.connected(vehicle, false);
    }

    @Redirect(method = {"control", "refreshDriveInput"}, require = 2,
            at = @At(value = "INVOKE", target = "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;backInputDown()Z"))
    private boolean dragonrise$reverse(VehicleEntity vehicle) {
        return vehicle.backInputDown() && Clutch.connected(vehicle, true);
    }

    // 0.8.10 的履带常规 tick 直接用左右键创建 TrackedDriveCommand，绕过 computeGroundSteer。
    @Redirect(method = {"control", "refreshDriveInput"}, require = 2,
            at = @At(value = "INVOKE", target = "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;leftInputDown()Z"))
    private boolean dragonrise$left(VehicleEntity vehicle) {
        return vehicle.leftInputDown() && Clutch.canSteer(vehicle);
    }

    @Redirect(method = {"control", "refreshDriveInput"}, require = 2,
            at = @At(value = "INVOKE", target = "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;rightInputDown()Z"))
    private boolean dragonrise$right(VehicleEntity vehicle) {
        return vehicle.rightInputDown() && Clutch.canSteer(vehicle);
    }

    @Inject(method = "computeGroundSteer", at = @At("RETURN"), cancellable = true, require = 1)
    private void dragonrise$limitSteer(VehicleEntity vehicle, EngineType engine, double input,
                                        CallbackInfoReturnable<Double> cir) {
        if (engine == EngineType.WHEEL || engine == EngineType.TRACK) {
            cir.setReturnValue(Steering.demand(vehicle, cir.getReturnValueD()));
        }
    }

    // 0.8.10 的履带常规 tick 在 control 末尾再用原始左右键重建一次 TrackedDriveCommand，
    // 会覆盖 computeGroundSteer 处理过的转向值；这里同样过一遍 Steering.demand，
    // 让转速→转向速度倍率对履带物理生效。
    @Redirect(method = "control", require = 1,
            at = @At(value = "NEW", target = "com/atsuishio/superbwarfare/physics/tracked/TrackedDriveCommand"))
    private TrackedDriveCommand dragonrise$trackedDemand(float throttle, float steer, boolean brake, boolean powered,
                                                         VehicleEntity vehicle) {
        return new TrackedDriveCommand(throttle, (float) Steering.demand(vehicle, steer), brake, powered);
    }
}
