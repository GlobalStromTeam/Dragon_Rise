package com.redabysslucia.dragonrise_reforge.network.message;

import com.redabysslucia.dragonrise_reforge.powertrain.DrivingServer;
import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState.Mode;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** 只上报偏好和单步操作。step=0 用于接管驾驶席或更改偏好。 */
public record ManualGearMessage(int entityId, Mode preference, int step) {
    public static void encode(ManualGearMessage msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.entityId);
        buf.writeEnum(msg.preference);
        buf.writeByte(msg.step);
    }

    public static ManualGearMessage decode(FriendlyByteBuf buf) {
        return new ManualGearMessage(buf.readVarInt(), buf.readEnum(Mode.class), buf.readByte());
    }

    public static void handle(ManualGearMessage msg, Supplier<NetworkEvent.Context> ctx) {
        var context = ctx.get();
        var sender = context.getSender();
        if (sender != null) context.enqueueWork(() -> DrivingServer.request(sender, msg.entityId, msg.preference, msg.step));
        context.setPacketHandled(true);
    }
}
