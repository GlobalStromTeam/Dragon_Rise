package com.redabysslucia.dragonrise_reforge.client;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.Mv22bEntity;
import com.redabysslucia.dragonrise_reforge.init.ModKeyMappings;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class Mv22bDisplayHandler {
    @SubscribeEvent
    public static void status(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || mc.player == null || mc.player.isSpectator()
                || !(mc.player.getVehicle() instanceof Mv22bEntity plane)
                || plane.isWreck() || plane.getActiveDriver() != mc.player) return;

        boolean vertical = plane.getCurrentEngineType() == EngineType.HELICOPTER;
        int angle = Math.round(90f * (1f - plane.getConversion(event.getPartialTick())));
        var message = Component.translatable("hud.dragonrise_reforge.mv22b." + (vertical ? "vtol" : "airplane"),
                ModKeyMappings.ENGINE_CHANGE_MODE_TOGGLE.getKeybind().getTranslatedKeyMessage(), angle);
        var gui = event.getGuiGraphics();
        gui.drawString(mc.font, message, 8, gui.guiHeight() - 62, 0xB0C9D0);
    }
}
