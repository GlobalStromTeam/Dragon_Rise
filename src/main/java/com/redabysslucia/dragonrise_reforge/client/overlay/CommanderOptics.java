package com.redabysslucia.dragonrise_reforge.client.overlay;

import com.atsuishio.superbwarfare.client.RenderHelper;
import com.atsuishio.superbwarfare.config.server.MiscConfig;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.event.ClickEventHandler;
import com.atsuishio.superbwarfare.event.ClientEventHandler;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Observation stations have a turret but no GunData. Never give them a dummy weapon. */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class CommanderOptics {
    private static final ResourceLocation RETICLE =
            new ResourceLocation("superbwarfare", "textures/overlay/vehicle/crosshair/common_cross.png");
    private static VehicleEntity zoomOwner;
    private static int zoomSeat = -1;

    private CommanderOptics() {}

    private static VehicleEntity observerVehicle(Player player) {
        if (player == null || !player.isAlive() || player.isSpectator()
                || !(player.getVehicle() instanceof VehicleEntity vehicle)) return null;
        if (!Dragonrise_reforge.MODID.equals(EntityType.getKey(vehicle.getType()).getNamespace())) return null;
        // Includes Strv 103's WheelChair drivetrain as well as conventional tracked/wheeled vehicles.
        if (!vehicle.computed().getEngineType().getUsesGroundMotor()) return null;
        var seat = vehicle.getSeat(player);
        if (seat == null || !seat.weapons().isEmpty() || !seat.getBanHand()) return null;
        // Puma, Merkava and Strv 103 retain the original observation station ID.
        var stations = seat.turrets();
        if (stations.size() != 1) return null;
        return switch (stations.get(0)) {
            case "commander", "passenger" -> vehicle;
            default -> null;
        };
    }

    public static boolean press(Player player) {
        VehicleEntity vehicle = observerVehicle(player);
        if (vehicle == null) {
            release();
            return false;
        }
        zoomOwner = vehicle;
        zoomSeat = vehicle.getSeatIndex(player);
        ClientEventHandler.zoomVehicle = true;
        return true;
    }

    public static boolean release() {
        if (zoomOwner == null) return false;
        zoomOwner = null;
        zoomSeat = -1;
        ClientEventHandler.zoomVehicle = false;
        ClickEventHandler.switchZoom = false;
        return true;
    }

    @SubscribeEvent
    public static void checkSeat(TickEvent.ClientTickEvent event) {
        if (zoomOwner == null || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (!ClientEventHandler.zoomVehicle || mc.screen != null || !mc.isWindowActive()
                || observerVehicle(mc.player) != zoomOwner || zoomOwner.getSeatIndex(mc.player) != zoomSeat) {
            release();
        }
    }

    // SBW divides by getDefaultZoom (1 without GunData) and then records the resulting FOV.
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void zoom(ViewportEvent.ComputeFov event) {
        if (zoomOwner == null || !ClientEventHandler.zoomVehicle || !event.usedConfiguredFov()) return;
        var player = Minecraft.getInstance().player;
        if (observerVehicle(player) == zoomOwner && zoomOwner.getSeatIndex(player) == zoomSeat) {
            event.setFOV(event.getFOV() / 8.0);
        }
    }

    static void render(Player player, GuiGraphics graphics, int width, int height) {
        VehicleEntity vehicle = observerVehicle(player);
        if (vehicle == null || MiscConfig.HIDE_COMBAT_HUD.get() || Minecraft.getInstance().options.hideGui) return;
        float side = Math.min(width, height);
        RenderHelper.INSTANCE.blit(graphics.pose(), RETICLE, (width - side) / 2, (height - side) / 2,
                side, side, 0xff000000 | vehicle.getHudColor(), 0f);
    }
}
