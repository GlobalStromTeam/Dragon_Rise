package com.redabysslucia.dragonrise_reforge.client;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.WheelAimedArtillery;
import com.redabysslucia.dragonrise_reforge.network.message.M106ElevationMessage;
import com.redabysslucia.dragonrise_reforge.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.client.event.InputEvent;

@EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class ArtilleryControls {
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void scroll(InputEvent.MouseScrollingEvent event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !mc.isWindowActive()) return;
        if (!(mc.player.getVehicle() instanceof WheelAimedArtillery gun) || !gun.isGunner(mc.player)) return;
        float delta = (float) event.getScrollDelta();
        if (delta == 0 || !Float.isFinite(delta)) return;
        event.setCanceled(true);
        ModNetwork.PACKET_HANDLER.sendToServer(new M106ElevationMessage(gun.getId(), delta));
    }
}
