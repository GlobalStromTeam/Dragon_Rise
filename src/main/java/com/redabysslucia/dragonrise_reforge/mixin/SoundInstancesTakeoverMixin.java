package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.sound.SoundHandle;
import com.redabysslucia.dragonrise_reforge.powertrain.AdvancedDriving;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 0.8.10 在服务器上生成地面引擎循环音。只让出怠速和带载循环给客户端转速音，
 * 启动、停机、能耗、轮椅和非地面载具继续走 SBW。
 */
@Mixin(targets = "com.atsuishio.superbwarfare.physics.ground.GroundEngineAudio", remap = false)
public abstract class SoundInstancesTakeoverMixin {
    @Shadow @Final private VehicleEntity vehicle;

    @Inject(method = "layer", at = @At("HEAD"), cancellable = true)
    private void dragonrise$replaceEngineLoops(CallbackInfoReturnable<SoundHandle> cir) {
        if (AdvancedDriving.ground(vehicle)) cir.setReturnValue(null);
    }
}
