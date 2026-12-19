package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.client.RenderHelper;
import com.atsuishio.superbwarfare.client.overlay.weapon.LandVehicleHud;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = LandVehicleHud.class, remap = false)
public class LandVehicleHudMixin {
    // 0.8.10 由 Kotlin 默认参数重载绘制整张 tv_frame。只跳过这个调用，保留指南针和车况图层。
    @Redirect(method = "render", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/atsuishio/superbwarfare/client/RenderHelper;blit$default("
                    + "Lcom/atsuishio/superbwarfare/client/RenderHelper;Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/resources/ResourceLocation;FFFFIFILjava/lang/Object;)V"))
    private void dragonrise$hideScanlines(RenderHelper helper, PoseStack pose, ResourceLocation texture,
                                         float x, float y, float width, float height, int argb, float z,
                                         int defaultMask, Object marker) {
    }
}
