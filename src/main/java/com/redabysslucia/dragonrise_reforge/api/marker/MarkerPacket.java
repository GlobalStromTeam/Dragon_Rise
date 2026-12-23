package com.redabysslucia.dragonrise_reforge.api.marker;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.UUID;

// A non-null owner routes the update to the independent task scope layer.
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public record MarkerPacket(ResourceLocation dimension, String id, Point point, UUID scopeOwner) {
    MarkerPacket(ResourceLocation dimension, String id, Point point) {
        this(dimension, id, point, null);
    }
    record Point(double x, double y, double z, int rgb, String label) {}

    static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Dragonrise_reforge.MODID, "world_markers"), () -> "2", "2"::equals, "2"::equals);

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent event) {
        CHANNEL.messageBuilder(ScopeAction.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ScopeAction::encode).decoder(ScopeAction::decode)
                .consumerMainThread((packet, context) -> {
                    var sender = context.get().getSender();
                    if (sender != null) TaskScope.act(sender, packet);
                }).add();
        CHANNEL.messageBuilder(MarkerPacket.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(MarkerPacket::encode).decoder(MarkerPacket::decode)
                .consumerMainThread((packet, context) -> MarkerRenderer.apply(packet)).add();
    }

    void send(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), this);
    }

    void encode(FriendlyByteBuf buf) {
        buf.writeResourceLocation(dimension);
        buf.writeUtf(id, 128);
        buf.writeNullable(scopeOwner, FriendlyByteBuf::writeUUID);
        buf.writeBoolean(point != null);
        if (point != null) {
            buf.writeDouble(point.x).writeDouble(point.y).writeDouble(point.z).writeInt(point.rgb);
            buf.writeUtf(point.label, 128);
        }
    }

    static MarkerPacket decode(FriendlyByteBuf buf) {
        var dimension = buf.readResourceLocation();
        var id = buf.readUtf(128);
        var owner = buf.readNullable(FriendlyByteBuf::readUUID);
        return new MarkerPacket(dimension, id, buf.readBoolean()
                ? new Point(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readInt(), buf.readUtf(128))
                : null, owner);
    }
}
