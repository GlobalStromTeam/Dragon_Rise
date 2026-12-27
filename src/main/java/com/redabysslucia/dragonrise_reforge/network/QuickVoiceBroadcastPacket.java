package com.redabysslucia.dragonrise_reforge.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
// import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import com.redabysslucia.dragonrise_reforge.client.commander.CommanderVoiceAnnouncer;

import java.util.function.Supplier;

/**
 * 快捷口令广播：服务端 → 能听到的玩家。
 *
 * <p>包里带的是一整条<b>语音时间轴</b>（每片的音效 id + 相对本句开头的偏移 + 本片时长），
 * 而不是让服务端按节拍一片一片发。好处是每片的网络抖动不会叠进口播节奏里：
 * 客户端收齐后本地排期，念出来的就是一句连贯的话。</p>
 *
 * <p>带上"本片时长"是为了让客户端知道<b>整句什么时候念完</b>——下一条口令要接在后面念，
 * 而不是叠上来（比如选完目标马上报命中，那两段就不该同时响）。</p>
 *
 * @param optionId 条目 id（只用于显示/调试，-1 = 不属于任何顶层条目）
 * @param bearing 方位角（度，只用于显示/调试）
 * @param distance 距离（米，只用于显示/调试）
 * @param x 声源 X
 * @param y 声源 Y
 * @param z 声源 Z
 * @param sounds 每片的音效 id
 * @param offsetsMs 每片相对开头的偏移（毫秒）
 * @param durationsMs 每片的时长（毫秒）
 */
public record QuickVoiceBroadcastPacket(int optionId, int bearing, int distance,
                                       double x, double y, double z,
                                       ResourceLocation[] sounds, int[] offsetsMs, int[] durationsMs) {

    /**
     * 编码。
     *
     * @param buffer 缓冲区
     */
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(optionId);
        buffer.writeVarInt(bearing);
        buffer.writeVarInt(distance);
        buffer.writeDouble(x);
        buffer.writeDouble(y);
        buffer.writeDouble(z);
        buffer.writeVarInt(sounds.length);
        for (int i = 0; i < sounds.length; i++) {
            buffer.writeResourceLocation(sounds[i]);
            buffer.writeVarInt(offsetsMs[i]);
            buffer.writeVarInt(durationsMs[i]);
        }
    }

    /**
     * 解码。
     *
     * @param buffer 缓冲区
     * @return 包
     */
    public static QuickVoiceBroadcastPacket decode(FriendlyByteBuf buffer) {
        int optionId = buffer.readVarInt();
        int bearing = buffer.readVarInt();
        int distance = buffer.readVarInt();
        double x = buffer.readDouble();
        double y = buffer.readDouble();
        double z = buffer.readDouble();
        int count = Math.min(buffer.readVarInt(), 256);
        ResourceLocation[] sounds = new ResourceLocation[count];
        int[] offsetsMs = new int[count];
        int[] durationsMs = new int[count];
        for (int i = 0; i < count; i++) {
            sounds[i] = buffer.readResourceLocation();
            offsetsMs[i] = buffer.readVarInt();
            durationsMs[i] = buffer.readVarInt();
        }
        return new QuickVoiceBroadcastPacket(optionId, bearing, distance, x, y, z,
                sounds, offsetsMs, durationsMs);
    }

    /**
     * 兼容旧服务端，收到语音广播后直接忽略。
     *
     * <p>用 {@link DistExecutor#unsafeRunWhenOn} 把客户端类藏进内层 lambda——
     * 专服加载这个包类时不会去解析 {@link CommanderVoiceAnnouncer}。</p>
     *
     * @param contextSupplier 网络上下文
     */
    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.setPacketHandled(true);
        // 快捷语音停用，旧端的广播不再进入本地播放队列。
        // DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> CommanderVoiceAnnouncer.schedule(this));
    }
}
