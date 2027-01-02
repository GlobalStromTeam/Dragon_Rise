package com.redabysslucia.dragonrise_reforge.client;

import com.atsuishio.superbwarfare.client.overlay.VehicleCrosshairOverlay;
import com.atsuishio.superbwarfare.client.overlay.VehicleMainWeaponHudOverlay;
import com.atsuishio.superbwarfare.event.ClientEventHandler;
import com.atsuishio.superbwarfare.init.ModMobEffects;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.WheelAimedArtillery;
import com.redabysslucia.dragonrise_reforge.network.ModNetwork;
import com.redabysslucia.dragonrise_reforge.network.message.M106ElevationMessage;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class M106Controls {
    private M106Controls() {}

    @Nullable
    public static WheelAimedArtillery gunnerVehicle() {
        var player = Minecraft.getInstance().player;
        return player != null && player.getVehicle() instanceof WheelAimedArtillery vehicle
                && vehicle.isMortarGunner(player) ? vehicle : null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        var mc = Minecraft.getInstance();
        if (mc.screen != null || !mc.isWindowActive() || mc.player == null) return;
        var vehicle = gunnerVehicle();
        if (vehicle == null || ClientEventHandler.canAdjustCameraDistance(mc.player)
                || mc.player.hasEffect(ModMobEffects.SHOCK.get())) return;
        float delta = (float) event.getScrollDelta();
        if (!Float.isFinite(delta) || delta == 0f) return;
        event.setCanceled(true);
        ModNetwork.PACKET_HANDLER.sendToServer(new M106ElevationMessage(vehicle.getId(), delta));
    }

    @SubscribeEvent
    public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
        var overlay = event.getOverlay().overlay();
        if ((overlay == VehicleMainWeaponHudOverlay.INSTANCE || overlay == VehicleCrosshairOverlay.INSTANCE)
                && gunnerVehicle() != null) event.setCanceled(true);
    }
}
