package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.client.overlay.weapon.FpvDroneHud;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.entities.AbstractRemotePilotDrone;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 附属遥控飞机已有专用 HUD，保留其他 RC 载具的原版 FPV 仪表。 */
@Mixin(value = FpvDroneHud.class, remap = false)
public class DroneHudRemoteSuppressMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void dragonrise$suppressForOurAircraft(VehicleEntity vehicle, Player player, ForgeGui gui,
                                                   GuiGraphics graphics, float partialTick,
                                                   int width, int height, CallbackInfo ci) {
        if (vehicle instanceof AbstractRemotePilotDrone) ci.cancel();
    }
}
