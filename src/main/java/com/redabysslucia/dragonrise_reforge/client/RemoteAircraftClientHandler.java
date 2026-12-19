package com.redabysslucia.dragonrise_reforge.client;

import com.atsuishio.superbwarfare.event.ClientEventHandler;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.util.RemotePilotHelper;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** SBW 的 RC 会话已负责开火和切换武器，这里只补充自定义相机横滚。 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class RemoteAircraftClientHandler {
    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        var aircraft = RemotePilotHelper.remoteAircraft(Minecraft.getInstance().player);
        if (aircraft != null) ClientEventHandler.cameraRoll = aircraft.getRoll((float) event.getPartialTick());
    }
}
