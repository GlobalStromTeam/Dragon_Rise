package com.redabysslucia.dragonrise_reforge.mixin;

import com.redabysslucia.dragonrise_reforge.client.VehicleNightVision;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LightTexture.class)
public class VehicleNightVisionLightMixin {
    // 1.20.1 的局部变量 9 是原版夜视/潮涌能量的亮度系数，在进入光照表循环前写入。
    @ModifyVariable(method = "updateLightTexture", at = @At("STORE"), index = 9)
    private float dr$vehicleNightVisionScale(float original) {
        return VehicleNightVision.usesFullScreenLight() ? 1.0F : original;
    }
}
