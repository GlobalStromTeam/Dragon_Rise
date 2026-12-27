package com.redabysslucia.dragonrise_reforge.network.message;

import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** 自动挡和手动挡共用服务端选定的槽位。UUID 防止迟到的包命中重用的实体 ID。 */
public record DrivingSyncMessage(int entityId, UUID uuid, DrivingState state) {
    public static void encode(DrivingSyncMessage msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.entityId);
        buf.writeUUID(msg.uuid);
        buf.writeVarInt(msg.state.driverId());
        buf.writeEnum(msg.state.mode());
        buf.writeVarInt(msg.state.slot());
        buf.writeBoolean(msg.state.stalled());
        // 旧协议 2 快照到此结束。可选尾字节为 5 位负载和 1 位换挡状态。
        if (msg.state.loadStep() >= 0) {
            buf.writeByte(msg.state.loadStep() | (msg.state.shifting() ? 0x20 : 0));
        }
    }

    public static DrivingSyncMessage decode(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        UUID uuid = buf.readUUID();
        int driver = buf.readVarInt();
        var mode = buf.readEnum(DrivingState.Mode.class);
        int slot = buf.readVarInt();
        boolean stalled = buf.readBoolean();
        int sample = buf.isReadable() ? buf.readUnsignedByte() : -1;
        var state = new DrivingState(driver, mode, slot, stalled,
                sample < 0 ? -1 : sample & DrivingState.MAX_LOAD, sample >= 0 && (sample & 0x20) != 0);
        return new DrivingSyncMessage(id, uuid, state);
    }

    public static void handle(DrivingSyncMessage msg, Supplier<NetworkEvent.Context> ctx) {
        var context = ctx.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.redabysslucia.dragonrise_reforge.client.AdvancedDrivingClient.receive(msg)));
        context.setPacketHandled(true);
    }
}
