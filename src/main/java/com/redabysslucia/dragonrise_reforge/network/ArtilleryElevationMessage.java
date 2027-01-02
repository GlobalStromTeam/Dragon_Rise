package com.redabysslucia.dragonrise_reforge.network;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.WheelAimedArtillery;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ArtilleryElevationMessage(int entityId, float steps) implements CustomPacketPayload {
    public static final Type<ArtilleryElevationMessage> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Dragonrise_reforge.MODID, "artillery_elevation"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ArtilleryElevationMessage> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> { buf.writeVarInt(msg.entityId); buf.writeFloat(msg.steps); },
                    buf -> new ArtilleryElevationMessage(buf.readVarInt(), buf.readFloat()));

    @Override public Type<ArtilleryElevationMessage> type() { return TYPE; }

    public static void handle(ArtilleryElevationMessage message, IPayloadContext context) {
        context.enqueueWork(() -> {
            var player = context.player();
            if (player.getVehicle() instanceof WheelAimedArtillery gun && gun.getId() == message.entityId) {
                gun.adjustElevation(player, message.steps);
            }
        });
    }
}
