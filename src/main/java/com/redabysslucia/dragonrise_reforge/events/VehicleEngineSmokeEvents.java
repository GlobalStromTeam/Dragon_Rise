package com.redabysslucia.dragonrise_reforge.events;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.utils.EngineSmokeBones;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 引擎排气粒子的客户端驱动。
 *
 * <p>不去给 superb 的 {@code VehicleEntity#tick} 打 mixin，而是每 tick 扫一遍客户端世界里
 * 可视范围内的载具：这样对**所有**载具（superb 自带的 + 本项目的）一视同仁，
 * 也不用关心 SBW 内部方法在 SRG/官方名之间怎么重映射。
 *
 * <p>扫描成本 = 一次实体表遍历 + 每台载具一个 {@code instanceof} 和一次距离平方比较，
 * 只有「车上有玩家」的载具才会继续往下走（取模型条目、解析骨骼、算矩阵）。
 */
@Mod.EventBusSubscriber(bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class VehicleEngineSmokeEvents {

    /** 只在离玩家这么近（格）的载具上产生粒子；再远看不见，白白算矩阵 */
    private static final double MAX_DISTANCE_SQR = 128.0 * 128.0;

    /** 调试自检是否已经跑过（`-Ddragonrise.enginesmoke.debug=true`） */
    private static boolean selfChecked;

    private VehicleEngineSmokeEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        // 调试自检：不需要进世界——客户端资源重载（我们这边 + superb 的烘焙）在标题界面就已经跑完。
        // 两个监听器先后顺序不保证，所以 debugSelfCheck() 返回 false（模型还没烘焙）时下个 tick 再试。
        if (!selfChecked && EngineSmokeBones.debugEnabled() && !EngineSmokeBones.knownNames().isEmpty()) {
            selfChecked = EngineSmokeBones.debugSelfCheck();
        }

        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null || minecraft.isPaused()) {
            return;
        }

        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof VehicleEntity vehicle) || entity.isRemoved()) {
                continue;
            }
            if (entity.distanceToSqr(minecraft.player) > MAX_DISTANCE_SQR) {
                continue;
            }
            EngineSmokeBones.tick(vehicle);
        }
    }
}
