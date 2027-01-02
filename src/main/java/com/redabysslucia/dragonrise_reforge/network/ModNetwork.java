package com.redabysslucia.dragonrise_reforge.network;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.sensor.SensorPackets;
import com.redabysslucia.dragonrise_reforge.spawner.SpawnerPackets;
import com.redabysslucia.dragonrise_reforge.network.message.DrivingSyncMessage;
import com.redabysslucia.dragonrise_reforge.network.message.InfraredSyncMessage;
import com.redabysslucia.dragonrise_reforge.network.message.M106ElevationMessage;
import com.redabysslucia.dragonrise_reforge.network.message.PowertrainSyncMessage;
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
    private static final String PROTOCOL_VERSION = "6";
    public static final SimpleChannel PACKET_HANDLER = net.minecraftforge.network.NetworkRegistry.newSimpleChannel(new ResourceLocation(Dragonrise_reforge.MODID, Dragonrise_reforge.MODID), () -> PROTOCOL_VERSION, PROTOCOL_VERSION::equals, PROTOCOL_VERSION::equals);

    public static int messageID = 0;

    public static void register() {
        playToServer(EngineChangeModeMessage.class, EngineChangeModeMessage::encode, EngineChangeModeMessage::decode, EngineChangeModeMessage::handler);
        playToServer(com.redabysslucia.dragonrise_reforge.network.message.R6DroneControlMessage.class, com.redabysslucia.dragonrise_reforge.network.message.R6DroneControlMessage::encode, com.redabysslucia.dragonrise_reforge.network.message.R6DroneControlMessage::decode, com.redabysslucia.dragonrise_reforge.network.message.R6DroneControlMessage::handle);
        playToServer(com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSwitchMessage.class, com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSwitchMessage::encode, com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSwitchMessage::decode, com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSwitchMessage::handle);
        playToServer(com.redabysslucia.dragonrise_reforge.network.message.SantanaLightMessage.class, com.redabysslucia.dragonrise_reforge.network.message.SantanaLightMessage::encode, com.redabysslucia.dragonrise_reforge.network.message.SantanaLightMessage::decode, com.redabysslucia.dragonrise_reforge.network.message.SantanaLightMessage::handle);
        playToClient(com.redabysslucia.dragonrise_reforge.network.message.OwnBombMessage.class, com.redabysslucia.dragonrise_reforge.network.message.OwnBombMessage::encode, com.redabysslucia.dragonrise_reforge.network.message.OwnBombMessage::decode, com.redabysslucia.dragonrise_reforge.network.message.OwnBombMessage::handle);
        playToServer(com.redabysslucia.dragonrise_reforge.network.message.ManualGearMessage.class, com.redabysslucia.dragonrise_reforge.network.message.ManualGearMessage::encode, com.redabysslucia.dragonrise_reforge.network.message.ManualGearMessage::decode, com.redabysslucia.dragonrise_reforge.network.message.ManualGearMessage::handle);
        playToClient(com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSyncMessage.class, com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSyncMessage::encode, com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSyncMessage::decode, com.redabysslucia.dragonrise_reforge.network.message.RemoteSeatSyncMessage::handle);
        playToClient(DrivingSyncMessage.class, DrivingSyncMessage::encode, DrivingSyncMessage::decode, DrivingSyncMessage::handle);
        playToClient(PowertrainSyncMessage.class, PowertrainSyncMessage::encode, PowertrainSyncMessage::decode, PowertrainSyncMessage::handle);
        // 座位 HUD 覆盖表（载具 JSON 的 Seats[i].OverlayTexture）：服务端解析后同步给客户端
        playToClient(com.redabysslucia.dragonrise_reforge.network.message.SeatOverlaySyncMessage.class, com.redabysslucia.dragonrise_reforge.network.message.SeatOverlaySyncMessage::encode, com.redabysslucia.dragonrise_reforge.network.message.SeatOverlaySyncMessage::decode, com.redabysslucia.dragonrise_reforge.network.message.SeatOverlaySyncMessage::handle);
        // 保留协议 2 的三个快捷语音包编号，旧端发来的消息仅确认接收，后续消息编号不变。
        playToServer(QuickVoiceRequestPacket.class, QuickVoiceRequestPacket::encode,
                QuickVoiceRequestPacket::decode, (msg, ctx) -> msg.handle(ctx));
        playToServer(QuickVoiceAttackPacket.class, QuickVoiceAttackPacket::encode,
                QuickVoiceAttackPacket::decode, (msg, ctx) -> msg.handle(ctx));
        playToClient(QuickVoiceBroadcastPacket.class, QuickVoiceBroadcastPacket::encode,
                QuickVoiceBroadcastPacket::decode, (msg, ctx) -> msg.handle(ctx));
        playToServer(M106ElevationMessage.class, M106ElevationMessage::encode,
                M106ElevationMessage::decode, M106ElevationMessage::handle);
        SpawnerPackets.register();
        SensorPackets.register();
        playToClient(InfraredSyncMessage.class, InfraredSyncMessage::encode,
                InfraredSyncMessage::decode, InfraredSyncMessage::handle);
        com.redabysslucia.dragonrise_reforge.toolgun.ToolPackets.register();
        com.redabysslucia.dragonrise_reforge.toolgun.SpawnTool.register();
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
