package com.redabysslucia.dragonrise_reforge.network;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.network.message.M106ElevationMessage;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

@SuppressWarnings("removal")
public class ModNetwork {
    private static final String PROTOCOL_VERSION = "2";
    public static final SimpleChannel PACKET_HANDLER = net.minecraftforge.network.NetworkRegistry.newSimpleChannel(new ResourceLocation(Dragonrise_reforge.MODID, Dragonrise_reforge.MODID), () -> PROTOCOL_VERSION, PROTOCOL_VERSION::equals, PROTOCOL_VERSION::equals);

    public static int messageID = 0;

    public static void register() {
        playToServer(EngineChangeModeMessage.class, EngineChangeModeMessage::encode, EngineChangeModeMessage::decode, EngineChangeModeMessage::handler);
        playToServer(com.redabysslucia.dragonrise_reforge.network.message.R6DroneControlMessage.class, com.redabysslucia.dragonrise_reforge.network.message.R6DroneControlMessage::encode, com.redabysslucia.dragonrise_reforge.network.message.R6DroneControlMessage::decode, com.redabysslucia.dragonrise_reforge.network.message.R6DroneControlMessage::handle);
        playToServer(com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSwitchMessage.class, com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSwitchMessage::encode, com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSwitchMessage::decode, com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSwitchMessage::handle);
        playToClient(com.redabysslucia.dragonrise_reforge.network.message.OwnBombMessage.class, com.redabysslucia.dragonrise_reforge.network.message.OwnBombMessage::encode, com.redabysslucia.dragonrise_reforge.network.message.OwnBombMessage::decode, com.redabysslucia.dragonrise_reforge.network.message.OwnBombMessage::handle);
        playToClient(com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSyncMessage.class, com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSyncMessage::encode, com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSyncMessage::decode, com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSyncMessage::handle);
        playToClient(com.redabysslucia.dragonrise_reforge.network.message.MissileLaunchStateMessage.class, com.redabysslucia.dragonrise_reforge.network.message.MissileLaunchStateMessage::encode, com.redabysslucia.dragonrise_reforge.network.message.MissileLaunchStateMessage::decode, com.redabysslucia.dragonrise_reforge.network.message.MissileLaunchStateMessage::handle);
        playToServer(EngineControlPacket.class, EngineControlPacket::encode, EngineControlPacket::decode, EngineControlPacket::handle);
        playToServer(com.redabysslucia.dragonrise_reforge.network.message.SantanaLightMessage.class, com.redabysslucia.dragonrise_reforge.network.message.SantanaLightMessage::encode, com.redabysslucia.dragonrise_reforge.network.message.SantanaLightMessage::decode, com.redabysslucia.dragonrise_reforge.network.message.SantanaLightMessage::handle);
        // 座位 HUD 覆盖表（载具 JSON 的 Seats[i].OverlayTexture）：服务端解析后同步给客户端
        playToClient(com.redabysslucia.dragonrise_reforge.network.message.SeatOverlaySyncMessage.class, com.redabysslucia.dragonrise_reforge.network.message.SeatOverlaySyncMessage::encode, com.redabysslucia.dragonrise_reforge.network.message.SeatOverlaySyncMessage::decode, com.redabysslucia.dragonrise_reforge.network.message.SeatOverlaySyncMessage::handle);
        playToServer(M106ElevationMessage.class, M106ElevationMessage::encode,
                M106ElevationMessage::decode, M106ElevationMessage::handle);
    }

    public static <T> void playToClient(Class<T> messageType, BiConsumer<T, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, T> decoder, BiConsumer<T, Supplier<NetworkEvent.Context>> messageConsumer) {
        PACKET_HANDLER.registerMessage(messageID, messageType, encoder, decoder, messageConsumer, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        messageID++;
    }

    /**
     * 注册无参数、向客户端发送的消息
     */
    @SuppressWarnings("unchecked")
    public static <T> void playToClient(T instance, Consumer<Supplier<NetworkEvent.Context>> messageConsumer) {
        var type = (Class<T>) instance.getClass();
        PACKET_HANDLER.registerMessage(messageID, type, (msg, buf) -> {
        }, (buf) -> instance, (msg, ctx) -> messageConsumer.accept(ctx), Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        messageID++;
    }

    public static <T> void playToServer(Class<T> messageType, BiConsumer<T, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, T> decoder, BiConsumer<T, Supplier<NetworkEvent.Context>> messageConsumer) {
        PACKET_HANDLER.registerMessage(messageID, messageType, encoder, decoder, messageConsumer, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        messageID++;
    }

    /**
     * 注册无参数、向服务器发送的消息
     */
    @SuppressWarnings("unchecked")
    public static <T> void playToServer(T instance, Consumer<Supplier<NetworkEvent.Context>> messageConsumer) {
        var type = (Class<T>) instance.getClass();
        PACKET_HANDLER.registerMessage(messageID, type, (msg, buf) -> {
        }, (buf) -> instance, (msg, ctx) -> messageConsumer.accept(ctx), Optional.of(NetworkDirection.PLAY_TO_SERVER));
        messageID++;
    }
}
