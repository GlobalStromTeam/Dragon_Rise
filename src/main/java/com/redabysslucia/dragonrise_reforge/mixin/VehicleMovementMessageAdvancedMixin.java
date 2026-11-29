package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.network.message.send.VehicleMovementMessage;
import com.redabysslucia.dragonrise_reforge.client.AdvancedDrivingClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 在 {@code VehicleMovementMessage} 构造时改写输入位掩码，给「载具操作高级模式」让路。
 *
 * <p>SBW 的位映射（{@code VehicleEntity#processInput}）：
 * <pre>
 *   bit 32  → downInputDown  ← sbw_addition 的 SlowDriveBridge 读它做"慢速模式"（Shift）
 *   bit 256 → sprintInputDown ← SBW 原版"Ctrl 加力"
 * </pre>
 * 高级模式把这两个位清掉，Shift/Ctrl 就交给我们做升/降挡，不再触发加力与慢速。
 *
 * <p>只在客户端构造（发往服务端）时改，服务端不做任何处理。
 */
@Mixin(value = VehicleMovementMessage.class, remap = false)
public class VehicleMovementMessageAdvancedMixin {

    @ModifyVariable(method = "<init>(S)V", at = @At("HEAD"), argsOnly = true, remap = false)
    private static short dragonrise$filterAdvancedKeys(short keys) {
        return AdvancedDrivingClient.filterKeys(keys);
    }
}
