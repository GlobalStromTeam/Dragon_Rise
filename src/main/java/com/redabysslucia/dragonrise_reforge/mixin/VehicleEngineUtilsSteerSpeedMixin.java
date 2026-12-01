package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineInfo;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.entity.vehicle.utils.VehicleEngineUtils;
import com.redabysslucia.dragonrise_reforge.util.VehiclePowertrain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 让「转速」决定「转向速度」：低转时履带车/轮式车打方向变慢，红线时恢复原速。
 *
 * <p>SBW 的转向角速度来自数据字段 {@code EngineInfo.SteeringSpeed}，
 * 在 {@code VehicleEngineUtils.trackEngine / wheelEngine} 里被读一次（局部变量），
 * 之后参与 yaw 增量计算。这里把这次读取重定向成
 * {@code 原值 × VehiclePowertrain.steerSpeedFactor(entity)}：
 *
 * <pre>
 *   倍率 = steer_speed_floor + (1 − steer_speed_floor) × 转速归一化
 *        履带默认 0.25（怠速）→ 1.00（3000 转）
 * </pre>
 *
 * <p>倍率是**由同步状态算出的确定性函数**（车速 + 油门 + EngineInfo），
 * 服务端与客户端得到同一个值，不会因为客户端 ticker 没跑而出现两侧预测不一致。
 *
 * <p>{@code require = 0}：纯手感增强，SBW 改实现时最多是"没有这个效果"，不会让游戏起不来。
 */
@Mixin(value = VehicleEngineUtils.class, remap = false)
public class VehicleEngineUtilsSteerSpeedMixin {

    private static boolean dragonrise$logged;

    /** 首次生效时打一行日志，方便确认注入确实挂上了 */
    private static void dragonrise$logOnce() {
        if (!dragonrise$logged) {
            dragonrise$logged = true;
            com.redabysslucia.dragonrise_reforge.Dragonrise_reforge.LOGGER.info(
                    "[DR-AUDIO] 转速→转向速度 已生效（SteeringSpeed 已被 VehiclePowertrain.steerSpeedFactor 缩放）");
        }
    }

    /** 履带的转向角速度 */
    @Redirect(
            method = "trackEngine(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;Lcom/atsuishio/superbwarfare/data/vehicle/subdata/EngineInfo$Track;)V",
            at = @At(value = "INVOKE",
                    target = "Lcom/atsuishio/superbwarfare/data/vehicle/subdata/EngineInfo$Track;getSteeringSpeed()F"),
            require = 0,
            remap = false
    )
    private static float dragonrise$trackSteering(EngineInfo.Track receiver, VehicleEntity vehicle, EngineInfo.Track engineInfo) {
        dragonrise$logOnce();
        return receiver.getSteeringSpeed() * VehiclePowertrain.steerSpeedFactor(vehicle);
    }

    /** 轮式的转向角速度 */
    @Redirect(
            method = "wheelEngine(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;Lcom/atsuishio/superbwarfare/data/vehicle/subdata/EngineInfo$Wheel;)V",
            at = @At(value = "INVOKE",
                    target = "Lcom/atsuishio/superbwarfare/data/vehicle/subdata/EngineInfo$Wheel;getSteeringSpeed()F"),
            require = 0,
            remap = false
    )
    private static float dragonrise$wheelSteering(EngineInfo.Wheel receiver, VehicleEntity vehicle, EngineInfo.Wheel engineInfo) {
        dragonrise$logOnce();
        return receiver.getSteeringSpeed() * VehiclePowertrain.steerSpeedFactor(vehicle);
    }

    /**
     * 进阶模式的高速转向限制：在 {@code wheelEngine} 收尾处按车速把 {@code rudderRot} 夹小，
     * 并把被削掉的偏航量补回 {@code yRot}（只限舵角、不改行进方向）。
     *
     * <p>对应 1.21.1 桑塔纳那套速度敏感转向：低速 1.5 倍舵角、接近参考车速只剩 0.2 倍。
     */
    @Inject(
            method = "wheelEngine(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;Lcom/atsuishio/superbwarfare/data/vehicle/subdata/EngineInfo$Wheel;)V",
            at = @At("TAIL"),
            require = 0,
            remap = false
    )
    private static void dragonrise$wheelSteerLimit(VehicleEntity vehicle, EngineInfo.Wheel engineInfo, CallbackInfo ci) {
        boolean clamped = VehiclePowertrain.applyHighSpeedSteerLimit(vehicle);
        if (clamped && !dragonrise$steerLogged) {
            dragonrise$steerLogged = true;
            com.redabysslucia.dragonrise_reforge.Dragonrise_reforge.LOGGER.info(
                    "[DR-STEER] 高速转向限制已生效（rudderRot 被按车速夹取）");
        }
    }

    private static boolean dragonrise$steerLogged;
}
