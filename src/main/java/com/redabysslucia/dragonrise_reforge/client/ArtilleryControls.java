package com.redabysslucia.dragonrise_reforge.client;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.WheelAimedArtillery;
import com.redabysslucia.dragonrise_reforge.network.ArtilleryElevationMessage;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class ArtilleryControls {
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void scroll(InputEvent.MouseScrollingEvent event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !mc.isWindowActive()) return;
        if (!(mc.player.getVehicle() instanceof WheelAimedArtillery gun) || !gun.isGunner(mc.player)) return;
        float delta = (float) event.getScrollDeltaY();
        if (delta == 0 || !Float.isFinite(delta)) return;
        event.setCanceled(true);
        PacketDistributor.sendToServer(new ArtilleryElevationMessage(gun.getId(), delta));
    }
}
