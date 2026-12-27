package com.redabysslucia.dragonrise_reforge.client;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.blaze3d.platform.InputConstants;
import com.redabysslucia.dragonrise_reforge.network.DrivingNetwork;
import com.redabysslucia.dragonrise_reforge.network.message.DrivingSyncMessage;
import com.redabysslucia.dragonrise_reforge.powertrain.AdvancedDriving;
import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState.Mode;
import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState;
import com.redabysslucia.dragonrise_reforge.powertrain.Transmission;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 采样升降挡按键、上报驾驶偏好并接收服务端驾驶状态。 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = com.redabysslucia.dragonrise_reforge.Dragonrise_reforge.MODID,
        value = Dist.CLIENT)
public final class AdvancedDrivingClient {

    private static boolean prevShiftDown;
    private static boolean prevCtrlDown;
    private static VehicleEntity driving;
    private static Mode preference;
    private static int shiftCooldown;
    private static int retry;

    private AdvancedDrivingClient() {
    }

    public static void receive(DrivingSyncMessage msg) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(msg.entityId()) instanceof VehicleEntity vehicle
                && vehicle.getUUID().equals(msg.uuid())) {
            DrivingState.accept(vehicle, msg.state());
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.player.getVehicle() instanceof VehicleEntity vehicle)
                || !AdvancedDriving.isDriver(vehicle, mc.player)) {
            driving = null;
            preference = null;
            shiftCooldown = retry = 0;
            return;
        }
        long window = mc.getWindow().getWindow();
        boolean shift = InputConstants.isKeyDown(window, mc.options.keyShift.getKey().getValue());
        boolean ctrl = InputConstants.isKeyDown(window, mc.options.keySprint.getKey().getValue());
        int step = shift && !prevShiftDown ? 1 : ctrl && !prevCtrlDown ? -1 : 0;
        prevShiftDown = shift;
        prevCtrlDown = ctrl;
        Mode wanted = AdvancedDriving.clientPreference();
        var state = DrivingState.get(vehicle);
        boolean ready = state != null && state.driverId() == mc.player.getId()
                && state.mode() == Transmission.typeOf(vehicle).shiftMode(AdvancedDriving.effective(wanted));
        if (driving != vehicle || wanted != preference || (!ready && --retry <= 0)) {
            driving = vehicle;
            preference = wanted;
            shiftCooldown = 0;
            retry = 20;
            DrivingNetwork.request(vehicle.getId(), wanted, 0);
            return;
        }
        if (shiftCooldown > 0) shiftCooldown--;
        if (ready && state.mode() != Mode.AUTO && mc.screen == null && step != 0 && shiftCooldown == 0) {
            DrivingNetwork.request(vehicle.getId(), wanted, step);
            shiftCooldown = Transmission.SHIFT_TICKS;
        }
    }
}
