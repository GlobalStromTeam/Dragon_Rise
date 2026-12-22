package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.client.overlay.MortarInfoOverlay;
import com.atsuishio.superbwarfare.client.overlay.OverlayTraceHandler;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.client.M106Controls;
import com.redabysslucia.dragonrise_reforge.entities.M106Entity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

import javax.annotation.Nullable;

/** Select the seated gunner's artillery only inside SBW's HUD. Leave the shared ray trace intact. */
@Mixin(value = MortarInfoOverlay.class, remap = false)
public abstract class MortarInfoOverlayMixin {
    @Unique
    @Nullable
    private static VehicleEntity dragonrise$howitzer() {
        var player = Minecraft.getInstance().player;
        if (player == null || !(player.getVehicle() instanceof VehicleEntity vehicle)
                || vehicle.getType() != ModEntities.M109G.get() || vehicle.isWreck()
                || !player.isAlive() || player.isSpectator()) return null;
        int seat = vehicle.getSeatIndex(player);
        return seat == 0 && "Cannon".equals(vehicle.getGunName(seat)) ? vehicle : null;
    }

    @Redirect(method = {"shouldRender", "preRender"}, require = 2,
            at = @At(value = "FIELD", target = "Lcom/atsuishio/superbwarfare/client/overlay/OverlayTraceHandler;playerReachEntity:Lnet/minecraft/world/entity/Entity;"))
    private Entity dragonrise$mortarInUse() {
        var carrier = M106Controls.gunnerVehicle();
        if (carrier != null) return carrier;
        var howitzer = dragonrise$howitzer();
        if (howitzer != null) return howitzer;
        var hit = OverlayTraceHandler.playerReachEntity;
        return hit instanceof M106Entity ? null : hit;
    }

    @Redirect(method = {"shouldRender", "preRender"}, require = 2, at = @At(value = "INVOKE",
            target = "Lcom/atsuishio/superbwarfare/entity/vehicle/base/VehicleEntity;showMortarInfoOverlay()Z"))
    private boolean dragonrise$showArtilleryInfo(VehicleEntity vehicle) {
        return vehicle.showMortarInfoOverlay() || vehicle == dragonrise$howitzer();
    }

    // SBW looks up direction, velocity and gravity separately using the same weapon key.
    @ModifyConstant(method = "preRender", constant = @Constant(stringValue = "Main"), require = 3)
    private String dragonrise$artilleryWeapon(String original) {
        return dragonrise$howitzer() != null ? "Cannon" : original;
    }

    // The HUD uses signed Minecraft pitch (up is negative). RangeTool expects elevation.
    @ModifyArg(method = "preRender", index = 0, at = @At(value = "INVOKE",
            target = "Lcom/atsuishio/superbwarfare/tools/RangeTool;getRange(DDD)D"))
    private double dragonrise$rangeElevation(double pitch) {
        // A depressed howitzer has no forward impact at muzzle height.
        if (dragonrise$howitzer() != null) return Math.max(0.0, -pitch);
        return M106Controls.gunnerVehicle() == null ? pitch : Math.abs(pitch);
    }
}
