package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.util.AdvancedDrivingHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 0.8.10 的 localInput 在构造网络包之前执行。两端在 processInput 各转换一次原始键位，
 * 不改写网络包中的车辆 ID、采样序号、时间戳或飞机摇杆数据。
 */
@Mixin(value = VehicleEntity.class, remap = false)
public abstract class VehicleMovementMessageAdvancedMixin {
    @ModifyVariable(method = "processInput(S)V", at = @At("HEAD"), argsOnly = true, require = 1, remap = false)
    private short dragonrise$manualKeys(short keys) {
        return AdvancedDrivingHooks.filterKeys((VehicleEntity) (Object) this, keys);
    }
}
