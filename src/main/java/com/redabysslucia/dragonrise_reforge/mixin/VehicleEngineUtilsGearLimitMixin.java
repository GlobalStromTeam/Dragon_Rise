package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineInfo;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.entity.vehicle.utils.VehicleEngineUtils;
import com.redabysslucia.dragonrise_reforge.util.VehiclePowertrain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 让「挡位 + 转速」真正影响卓越前线的动力：缩放 {@code EngineInfo.MaxForwardSpeedRate}。
 *
 * <p>SBW 的速度目标是 {@code maxForwardSpeedRate × power}，所以把这一个值改掉，
 * 就等于改了这辆车的加速度与最高车速：
 * <pre>
 *   系数 = 挡位限速系数 × 扭矩系数
 *        挡位限速 = (当前挡 + 1) / 前进挡数     // 1 挡只能跑到顶速的 1/6
 *        扭矩系数 = 0.40 + 0.60 × 转速归一化     // 怠速没劲，红线满劲
 * </pre>
 *
 * <p>自动挡下这两个系数与车速天然自洽（车速本来就落在当前挡的区间里），
 * 所以**不改变原版手感**；只有手动挂错挡时才会被"限速/没劲"惩罚。
 *
 * <p>两端都会调用（{@code trackEngine} 服务端与客户端预测各跑一次），
 * 系数由同步量算出，不会造成两侧预测分叉。
 */
@Mixin(value = VehicleEngineUtils.class, remap = false)
public class VehicleEngineUtilsGearLimitMixin {

    @Redirect(
            method = "trackEngine(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;Lcom/atsuishio/superbwarfare/data/vehicle/subdata/EngineInfo$Track;)V",
            at = @At(value = "INVOKE",
                    target = "Lcom/atsuishio/superbwarfare/data/vehicle/subdata/EngineInfo$Track;getMaxForwardSpeedRate()F"),
            require = 0,
            remap = false
    )
    private static float dragonrise$trackGearLimit(EngineInfo.Track receiver, VehicleEntity vehicle, EngineInfo.Track engineInfo) {
        return receiver.getMaxForwardSpeedRate() * VehiclePowertrain.drivetrainFactor(vehicle);
    }

    @Redirect(
            method = "wheelEngine(Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;Lcom/atsuishio/superbwarfare/data/vehicle/subdata/EngineInfo$Wheel;)V",
            at = @At(value = "INVOKE",
                    target = "Lcom/atsuishio/superbwarfare/data/vehicle/subdata/EngineInfo$Wheel;getMaxForwardSpeedRate()F"),
            require = 0,
            remap = false
    )
    private static float dragonrise$wheelGearLimit(EngineInfo.Wheel receiver, VehicleEntity vehicle, EngineInfo.Wheel engineInfo) {
        return receiver.getMaxForwardSpeedRate() * VehiclePowertrain.drivetrainFactor(vehicle);
    }
}
