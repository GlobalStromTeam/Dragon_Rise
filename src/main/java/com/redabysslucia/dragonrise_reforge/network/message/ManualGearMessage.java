package com.redabysslucia.dragonrise_reforge.network.message;

import com.redabysslucia.dragonrise_reforge.network.ModNetwork;
import com.redabysslucia.dragonrise_reforge.util.AdvancedDriving;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 → 服务端：报告当前手动挡位槽位（0..maxGear 前进，-1 = N，-2 = R）。
 *
 * <p>高级模式下挡位不再由车速决定，两端必须看到同一个值，否则换挡顿挫（服务端）
 * 和音效（客户端）会错位。这里用 {@link AdvancedDriving} 维护的 entityId → gear 表同步。
 */
public class ManualGearMessage {

    private final int entityId;
    private final int gear;

    public ManualGearMessage(int entityId, int gear) {
        this.entityId = entityId;
        this.gear = gear;
    }

    public static void encode(ManualGearMessage msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.entityId);
        buf.writeVarInt(msg.gear);
    }

    public static ManualGearMessage decode(FriendlyByteBuf buf) {
        return new ManualGearMessage(buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(ManualGearMessage msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) {
                return;
            }
            // 只接受"自己正坐着的那辆载具"的挡位报告，避免任意改别人的车
            if (player.getVehicle() == null || player.getVehicle().getId() != msg.entityId) {
                return;
            }
            AdvancedDriving.setSlot(msg.entityId, msg.gear);
        });
        context.setPacketHandled(true);
    }

    public static void send(int entityId, int gear) {
        ModNetwork.PACKET_HANDLER.sendToServer(new ManualGearMessage(entityId, gear));
    }
}
