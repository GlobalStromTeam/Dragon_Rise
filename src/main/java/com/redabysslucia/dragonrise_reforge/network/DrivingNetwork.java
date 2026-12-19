package com.redabysslucia.dragonrise_reforge.network;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.network.message.DrivingSyncMessage;
import com.redabysslucia.dragonrise_reforge.network.message.ManualGearMessage;
import com.redabysslucia.dragonrise_reforge.network.message.PowertrainSyncMessage;
import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState;
import com.redabysslucia.dragonrise_reforge.powertrain.PowertrainSpecLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

/** 驾驶请求、状态广播、追踪补发和数据包同步。消息编号统一由 ModNetwork 按原顺序注册。 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class DrivingNetwork {
    private DrivingNetwork() {}

    public static void request(int entityId, DrivingState.Mode preference, int step) {
        ModNetwork.PACKET_HANDLER.sendToServer(new ManualGearMessage(entityId, preference, step));
    }

    public static void broadcast(VehicleEntity vehicle, DrivingState state) {
        ModNetwork.PACKET_HANDLER.send(PacketDistributor.TRACKING_ENTITY.with(() -> vehicle),
                new DrivingSyncMessage(vehicle.getId(), vehicle.getUUID(), state));
    }

    public static void sendCurrent(ServerPlayer player, VehicleEntity vehicle) {
        DrivingState state = DrivingState.get(vehicle);
        if (state != null) {
            ModNetwork.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(() -> player),
                    new DrivingSyncMessage(vehicle.getId(), vehicle.getUUID(), state));
        }
    }

    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getTarget() instanceof VehicleEntity vehicle) {
            sendCurrent(player, vehicle);
        }
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        var player = event.getPlayer();
        var target = player == null ? PacketDistributor.ALL.noArg() : PacketDistributor.PLAYER.with(() -> player);
        ModNetwork.PACKET_HANDLER.send(target, new PowertrainSyncMessage(PowertrainSpecLoader.snapshot()));
    }
}
