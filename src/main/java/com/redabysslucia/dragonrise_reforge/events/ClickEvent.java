package com.redabysslucia.dragonrise_reforge.events;

import com.mojang.blaze3d.platform.InputConstants;
import com.redabysslucia.dragonrise_reforge.entities.SantanaEntity;
import com.redabysslucia.dragonrise_reforge.network.message.SantanaLightMessage;
import com.redabysslucia.dragonrise_reforge.entities.utils.VariableEngineVehicle;
import com.redabysslucia.dragonrise_reforge.init.ModKeyMappings;
import com.redabysslucia.dragonrise_reforge.network.ModNetwork;
import com.redabysslucia.dragonrise_reforge.network.EngineChangeModeMessage;
import net.minecraft.client.Minecraft;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class ClickEvent {
    @SubscribeEvent
    public static void onKeyPressed(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_PRESS) {
            handlePress(InputConstants.getKey(event.getKey(), event.getScanCode()));
        }
    }

    @SubscribeEvent
    public static void onMousePressed(InputEvent.MouseButton.Post event) {
        if (event.getAction() == GLFW.GLFW_PRESS) {
            handlePress(InputConstants.Type.MOUSE.getOrCreate(event.getButton()));
        }
    }

    private static void handlePress(InputConstants.Key input) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (mc.screen != null || player == null || !player.isAlive() || player.isSpectator()
                || input.equals(InputConstants.UNKNOWN)
                || !ModKeyMappings.VEHICLE_SPECIAL.getKeybind().isActiveAndMatches(input)) return;

        var vehicle = player.getVehicle();
        if (vehicle instanceof VariableEngineVehicle vtol && vtol.isAlive()
                && !vtol.isWreck() && vtol.getActiveDriver() == player) {
            ModNetwork.PACKET_HANDLER.sendToServer(new EngineChangeModeMessage());
        } else if (vehicle instanceof SantanaEntity santana && santana.isAlive()
                && !santana.isWreck() && santana.getActiveDriver() == player) {
            ModNetwork.PACKET_HANDLER.sendToServer(new SantanaLightMessage(santana.getId()));
        }
    }
}
