package com.redabysslucia.dragonrise_reforge.network.message;

import com.redabysslucia.dragonrise_reforge.entities.WheelAimedArtillery;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record M106ElevationMessage(int vehicleId, float scroll) {
    public static void encode(M106ElevationMessage message, FriendlyByteBuf buffer) {
        buffer.writeVarInt(message.vehicleId);
        buffer.writeFloat(message.scroll);
    }

    public static M106ElevationMessage decode(FriendlyByteBuf buffer) {
        return new M106ElevationMessage(buffer.readVarInt(), buffer.readFloat());
    }

    public static void handle(M106ElevationMessage message, Supplier<NetworkEvent.Context> context) {
        var ctx = context.get();
        ctx.enqueueWork(() -> {
            var player = ctx.getSender();
            if (player != null && player.getVehicle() instanceof WheelAimedArtillery carrier
                    && carrier.getId() == message.vehicleId) {
                carrier.adjustElevation(player, message.scroll);
            }
        });
        ctx.setPacketHandled(true);
    }
}
