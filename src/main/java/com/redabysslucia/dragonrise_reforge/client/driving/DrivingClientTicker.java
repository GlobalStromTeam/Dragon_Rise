package com.redabysslucia.dragonrise_reforge.client.driving;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.audio.VehicleAudioManager;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.powertrain.AdvancedDriving;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 客户端每 tick 推进 {@link VehicleRpm}。
 *
 * <p>用 {@code TickEvent.ClientTickEvent}（PHASE.END）而不是渲染 tick：
 * 物理快照已经插值，声音与仪表共用同一读数。
 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class DrivingClientTicker {

    private DrivingClientTicker() {
    }

    /** 仅叠加本地第一人称镜头的细微横滚，不改变瞄准方向、炮塔、碰撞或车身速度。 */
    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.isPaused() || !mc.options.bobView().get()
                || !mc.options.getCameraType().isFirstPerson() || event.getCamera().getEntity() != mc.player
                || !(mc.player.getVehicle() instanceof VehicleEntity v) || !AdvancedDriving.isDriver(v, mc.player)) return;
        float lug = VehicleRpm.of(v).lug();
        if (lug < 0.01f) return;
        double phase = (v.tickCount + event.getPartialTick()) * 1.77;
        event.setRoll(event.getRoll() + (float) (0.22 * lug * Math.sin(phase)));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            VehicleRpm.clear();
            VehicleAudioManager.clear();
            return;
        }
        if (mc.isPaused()) return;

        VehicleRpm.tickAll(mc);
        VehicleAudioManager.tick(mc);
    }
}
