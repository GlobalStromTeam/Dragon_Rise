package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.client.camera.VehicleBoneCamera;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.event.ClientEventHandler;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.client.event.ViewportEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Preserve SBW's native view offset when replacing the vanilla orientation with a rigid seat pose. */
@Mixin(value = VehicleBoneCamera.class, remap = false)
public abstract class VehicleBoneViewMixin {
    @Unique private static float dragonrise$nativePitch;
    @Unique private static float dragonrise$nativeYaw;

    @Inject(method = "clearFrame", at = @At("HEAD"))
    private static void dragonrise$clear(CallbackInfo ci) {
        dragonrise$nativePitch = dragonrise$nativeYaw = 0;
    }

    // SBW records the shaken angles at NORMAL. At LOWEST the Camera still has its original
    // angles: Forge only calls setAnglesInternal after the event has returned.
    @Inject(method = "onComputeCameraAngles", at = @At("HEAD"))
    private void dragonrise$rememberNativeOffset(ViewportEvent.ComputeCameraAngles event, CallbackInfo ci) {
        if (!VehicleBoneCamera.activeThisFrame || ClientEventHandler.shakeTime <= 0) return;
        var player = Minecraft.getInstance().player;
        var camera = event.getCamera();
        if (player == null || camera.getEntity() != player || !(player.getVehicle() instanceof VehicleEntity vehicle)
                || !Dragonrise_reforge.MODID.equals(EntityType.getKey(vehicle.getType()).getNamespace())) return;
        dragonrise$nativePitch = ClientEventHandler.cameraPitch - camera.getXRot();
        dragonrise$nativeYaw = ClientEventHandler.cameraYaw - camera.getYRot();
    }

    // Remove only the base rotation from the view stack. Using the post-event angles here
    // also inverts the shake. Leave the bone transform, Camera and shot pose untouched.
    @ModifyArg(method = "applyViewCorrection", index = 0, at = @At(value = "INVOKE",
            target = "Ljava/lang/Math;toRadians(D)D", ordinal = 1))
    private static double dragonrise$basePitch(double pitch) {
        return pitch - dragonrise$nativePitch;
    }

    @ModifyArg(method = "applyViewCorrection", index = 0, at = @At(value = "INVOKE",
            target = "Ljava/lang/Math;toRadians(D)D", ordinal = 2))
    private static double dragonrise$baseYaw(double yaw) {
        return yaw - dragonrise$nativeYaw;
    }
}
