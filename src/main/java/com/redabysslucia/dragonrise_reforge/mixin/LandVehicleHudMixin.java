package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.client.RenderHelper;
import com.atsuishio.superbwarfare.client.overlay.weapon.LandVehicleHud;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redabysslucia.dragonrise_reforge.client.hud.VehicleHUD;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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

    // 主武器 HUD（creative/HTML 信息栏生效时唯一保留的陆战 HUD）：左侧信息列已有
    // 血量(centerY-46)与诱饵(centerY-36)，转速接在下面同一列，落在 centerY-22。
    // 注入点选在 renderWeaponInfoFirst 之后，保证只在第一人称/开镜、且 HUD 真正绘制的分支里生效。
    @Inject(method = "render", require = 1,
            at = @At(value = "INVOKE", shift = At.Shift.AFTER,
                    target = "Lcom/atsuishio/superbwarfare/client/overlay/VehicleMainWeaponHudOverlay;"
                            + "renderWeaponInfoFirst(Lnet/minecraft/client/gui/GuiGraphics;"
                            + "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;"
                            + "Lnet/minecraft/world/entity/player/Player;"
                            + "Lcom/atsuishio/superbwarfare/data/gun/GunData;"
                            + "Lnet/minecraft/client/gui/Font;III)V"))
    private void dragonrise$renderRpm(VehicleEntity vehicle, Player player, ForgeGui gui, GuiGraphics guiGraphics,
                                      float partialTick, int screenWidth, int screenHeight, CallbackInfo ci) {
        VehicleHUD.renderReadout(guiGraphics, vehicle, screenWidth / 2 - 165, screenHeight / 2 - 22, partialTick);
    }
}
