package com.redabysslucia.dragonrise_reforge.client;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.F35BEntity;
import com.redabysslucia.dragonrise_reforge.init.ModKeyMappings;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class F35BDisplayHandler {
    private static F35BEntity currentJet(Minecraft client) {
        var player = client.player;
        if (client.screen != null || player == null || player.isSpectator()) return null;
        if (player.getVehicle() instanceof F35BEntity jet && !jet.isWreck()
                && jet.getFirstPassenger() == player) return jet;
        return null;
    }

    @SubscribeEvent
    public static void status(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        var jet = currentJet(mc);
        if (jet == null) return;
        boolean open = jet.isInternalSelected();
        var display = Component.translatable("hud.dragonrise_reforge.f35b.bay",
                Math.round(100 * jet.getBayProgress(event.getPartialTick())));
        var mode = Component.translatable("hud.dragonrise_reforge.f35b.flight",
                ModKeyMappings.ENGINE_CHANGE_MODE_TOGGLE.getKeybind().getTranslatedKeyMessage(),
                Math.round(100 * jet.getVtolProgress(event.getPartialTick())));
        var gui = event.getGuiGraphics();
        gui.drawString(mc.font, mode, 8, gui.guiHeight() - 62, 0xB0C9D0);
        gui.drawString(mc.font, display, 8, gui.guiHeight() - 51, open ? 0xF2C77B : 0xADE0BC);
    }
}
