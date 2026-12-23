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

// Empty id clears the connection, absent point removes an id. No persistent server state.
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public record MarkerPacket(ResourceLocation dimension, String id, Point point) {
    record Point(double x, double y, double z, int rgb, String label) {}

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Dragonrise_reforge.MODID, "world_markers"), () -> "1", "1"::equals, "1"::equals);

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent event) {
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
        buf.writeBoolean(point != null);
        if (point != null) {
            buf.writeDouble(point.x).writeDouble(point.y).writeDouble(point.z).writeInt(point.rgb);
            buf.writeUtf(point.label, 128);
        }
    }

    static MarkerPacket decode(FriendlyByteBuf buf) {
        return new MarkerPacket(buf.readResourceLocation(), buf.readUtf(128), buf.readBoolean()
                ? new Point(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readInt(), buf.readUtf(128))
                : null);
    }
}
