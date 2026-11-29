package com.redabysslucia.dragonrise_reforge.client;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.client.audio.VehicleAudioSpec;
import com.redabysslucia.dragonrise_reforge.util.VehicleGearRatio;
import com.redabysslucia.dragonrise_reforge.util.VehiclePowertrain;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 桑塔纳专用调试监控：每 5 tick 打印一次动力总成用到的全部中间量。
 *
 * <p>只在玩家**正坐着桑塔纳**时输出，不影响其他载具，也不进服务端日志（避免刷屏）。
 * 定位"1 挡 6000 转却连跳到 5 挡"这类问题时，一眼就能看出是哪一环算错：
 * <pre>
 *   kmh / gear / rpm          —— 当前实际值
 *   top[..]                   —— 每个挡的顶速（gearForSpeed 就在比这个）
 *   ratios / k / topKmh / rate —— 挡位表的原始参数
 * </pre>
 * 用完把 {@link #ENABLED} 改回 false 即可。
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class SantanaDebug {

    /** 总开关 */
    private static final boolean ENABLED = true;
    /** 打印周期（tick） */
    private static final int INTERVAL = 5;
    /** 只监控这个载具 id */
    private static final String TARGET = "santana";

    private static int tick;

    private SantanaDebug() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ENABLED || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (!(mc.player.getVehicle() instanceof VehicleEntity vehicle)) {
            return;
        }
        ResourceLocation id = EntityType.getKey(vehicle.getType());
        if (id == null || !TARGET.equals(id.getPath())) {
            return;
        }
        if (++tick % INTERVAL != 0) {
            return;
        }

        VehicleAudioSpec spec = VehiclePowertrain.specFor(vehicle);
        float[] ratios = VehicleGearRatio.of(vehicle);
        double mps = VehiclePowertrain.signedMps(vehicle);
        double kmh = Math.abs(mps * 3.6);
        int gear = VehiclePowertrain.instantGear(vehicle);
        float rpm = VehiclePowertrain.instantRpm(vehicle);

        StringBuilder top = new StringBuilder();
        for (int i = 0; i < ratios.length; i++) {
            if (i > 0) {
                top.append(',');
            }
            top.append(String.format("%.1f", VehicleGearRatio.topSpeedOf(vehicle, i)));
        }
        StringBuilder ratio = new StringBuilder();
        for (int i = 0; i < ratios.length; i++) {
            if (i > 0) {
                ratio.append(',');
            }
            ratio.append(String.format("%.2f", ratios[i]));
        }

        Dragonrise_reforge.LOGGER.info(
                "[DR-SANTANA] t={} kmh={} mps={} gear={} rpm={} power={} stalled={} "
                        + "top=[{}] ratios=[{}] k={} topKmh={} maxRate={} idle={} maxRpm={} gears={} drive={}",
                vehicle.tickCount,
                String.format("%.2f", kmh),
                String.format("%.4f", mps),
                gear + 1,
                (int) rpm,
                String.format("%.2f", vehicle.getPower()),
                VehiclePowertrain.isStalled(vehicle),
                top,
                ratio,
                String.format("%.2f", VehicleGearRatio.k(vehicle)),
                String.format("%.2f", VehiclePowertrain.topKmh(vehicle)),
                String.format("%.3f", VehiclePowertrain.maxForwardSpeedRate(vehicle)),
                (int) spec.idleRpm(),
                (int) spec.maxRpm(),
                spec.forwardGears(),
                String.format("%.2f", VehiclePowertrain.drivetrainFactor(vehicle)));
    }
}
