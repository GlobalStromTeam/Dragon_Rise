package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.event.ClientEventHandler;
import com.redabysslucia.dragonrise_reforge.entities.AbstractRemotePilotDrone;
import com.redabysslucia.dragonrise_reforge.util.RemotePilotHelper;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/** 0.8.10 的平板由服务端异步接通。等原版同步骑乘视角后，仅为新会话选择一次初始镜头。 */
@Mixin(value = ClientEventHandler.class, remap = false)
public class MonitorItemCameraMixin {
    @Unique private UUID dragonrise$lastRemoteAircraft;

    @Inject(method = "updateCameraPerspective(Z)V", at = @At("RETURN"))
    private void dragonrise$selectRemoteCamera(boolean inVehicle, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        AbstractRemotePilotDrone aircraft = inVehicle && mc.player != null
                ? RemotePilotHelper.remoteAircraft(mc.player) : null;
        if (aircraft == null) {
            dragonrise$lastRemoteAircraft = null;
            return;
        }
        if (aircraft.getUUID().equals(dragonrise$lastRemoteAircraft)) return;
        dragonrise$lastRemoteAircraft = aircraft.getUUID();
        CameraType wanted = aircraft.dr$thirdPersonHud() ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON;
        if (mc.options.getCameraType() != wanted) {
            mc.options.setCameraType(wanted);
            mc.gameRenderer.checkEntityPostEffect(wanted.isFirstPerson() ? mc.getCameraEntity() : null);
            mc.levelRenderer.needsUpdate();
        }
    }
}
