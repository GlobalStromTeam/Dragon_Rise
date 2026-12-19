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
    }

    public static DrivingSyncMessage decode(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        UUID uuid = buf.readUUID();
        var state = new DrivingState(buf.readVarInt(), buf.readEnum(DrivingState.Mode.class),
                buf.readVarInt(), buf.readBoolean());
        return new DrivingSyncMessage(id, uuid, state);
    }

    public static void handle(DrivingSyncMessage msg, Supplier<NetworkEvent.Context> ctx) {
        var context = ctx.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.redabysslucia.dragonrise_reforge.client.AdvancedDrivingClient.receive(msg)));
        context.setPacketHandled(true);
    }
}
