package com.redabysslucia.dragonrise_reforge.client.audio;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 客户端每 tick 推进 {@link VehicleRpm}。
 *
 * <p>用 {@code TickEvent.ClientTickEvent}（PHASE.END）而不是渲染 tick：
 * 转速是逻辑状态，音效实例在 tick 里读它，渲染插值由 {@link VehicleRpm#rpmLerp(float)} 负责。
 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class VehicleRpmTicker {

    private VehicleRpmTicker() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            VehicleRpm.clear();
            return;
        }
        if (mc.isPaused()) return;

        VehicleRpm.tickAll(mc);
        VehicleAudioManager.tick(mc);
    }
}
