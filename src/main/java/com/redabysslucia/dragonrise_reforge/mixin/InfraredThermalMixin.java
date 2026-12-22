package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.client.renderer.scope.ScopeThermalRenderer;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.redabysslucia.dragonrise_reforge.client.InfraredRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 让 SBW 的整屏热成像和镜内热成像自行决定显示区域、放大倍率和冷热颜色。 */
@Mixin(value = ScopeThermalRenderer.class, remap = false)
public abstract class InfraredThermalMixin {
    @Shadow private static TextureTarget target;
    @Shadow private static TextureTarget worldDepth;
    @Shadow private static TextureTarget handDepth;
    @Shadow private static boolean hasWorldDepth;
    @Shadow private static boolean hasHandDepth;
    @Shadow private static boolean fullScreen;

    @Inject(method = "renderMaskToTarget", at = @At("TAIL"))
    private void dr$infraredHeat(CallbackInfo ci) {
        InfraredRenderer.renderThermal(target, hasWorldDepth ? worldDepth : null,
                fullScreen && hasHandDepth ? handDepth : null);
    }
}
