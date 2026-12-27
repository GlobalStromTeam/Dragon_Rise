package com.redabysslucia.dragonrise_reforge.network;

import net.minecraft.network.FriendlyByteBuf;
// import net.minecraft.network.chat.Component;
// import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
// import com.redabysslucia.dragonrise_reforge.commander.CommanderVoicePhrase;
import com.redabysslucia.dragonrise_reforge.commander.QuickVoiceGroup;
import com.redabysslucia.dragonrise_reforge.commander.QuickVoiceOption;
// import com.redabysslucia.dragonrise_reforge.sound.VoiceClip;
// import com.redabysslucia.dragonrise_reforge.item.RadioGate;

// import java.util.List;
// import java.util.Map;
// import java.util.UUID;
// import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 快捷口令请求（索敌这一类"一按就发"的条目）：客户端按下数字键 → 服务端。
 *
 * <p>方位角与距离是<b>客户端算的</b>——它们来自本地相机的视线方向与射线落点，
 * 服务端没有同样的相机，所以只能由客户端报上来（服务端只做范围裁剪 + 频率限制）。</p>
 *
 * <p>服务端收到后：校验条目合法 → 拼语音时间轴（接敌段/近距离段都在这一步摇一次随机，
 * 保证全车听同一句）→ 交给 {@link VoiceBroadcaster} 发给"能听到的人"。</p>
 *
 * <p>攻击那套三级子菜单走的是 {@link QuickVoiceAttackPacket}，不在这里。</p>
 *
 * @param groupId 分组 id（{@link QuickVoiceGroup#id()}）
 * @param optionId 条目 id（{@link QuickVoiceOption#id()}）
 * @param bearing 方位角（度，0-359，越界会被折算）
 * @param distance 准星离玩家的距离（米）
 */
public record QuickVoiceRequestPacket(int groupId, int optionId, int bearing, int distance) {

    // 同一玩家两次口令的最小间隔（毫秒），防连点刷屏
    // private static final long SERVER_COOLDOWN_MS = 400L;

    // 上次收到快捷口令的时间（按玩家）
    // private static final Map<UUID, Long> LAST_SENT_AT = new ConcurrentHashMap<>();

    /**
     * 编码。
     *
     * @param buffer 缓冲区
     */
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(groupId);
        buffer.writeVarInt(optionId);
        buffer.writeVarInt(bearing);
        buffer.writeVarInt(distance);
    }

    /**
     * 解码。
     *
     * @param buffer 缓冲区
     * @return 包
     */
    public static QuickVoiceRequestPacket decode(FriendlyByteBuf buffer) {
        return new QuickVoiceRequestPacket(buffer.readVarInt(), buffer.readVarInt(),
                buffer.readVarInt(), buffer.readVarInt());
    }

    /**
     * 兼容旧客户端，收到索敌口令后直接忽略。
     *
     * @param contextSupplier 网络上下文
     */
    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.setPacketHandled(true);
        /* 旧的索敌口令与广播，保留供迁移。
        ServerPlayer sender = context.getSender();
        if (sender == null) {
            return;
        }
        // 必须手持对讲机（客户端已经拦过一次，这里是防改包）
        if (!RadioGate.holdsRadio(sender)) {
            return;
        }
        QuickVoiceGroup group = QuickVoiceGroup.byId(groupId);
        QuickVoiceOption option = QuickVoiceOption.byId(optionId);
        if (group == null || option == null || !group.options().contains(option)) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = LAST_SENT_AT.get(sender.getUUID());
        if (last != null && now - last < SERVER_COOLDOWN_MS) {
            return;
        }
        LAST_SENT_AT.put(sender.getUUID(), now);

        int safeBearing = CommanderVoicePhrase.normalizeBearing(bearing);
        int safeDistance = Math.max(0, Math.min(distance, CommanderVoicePhrase.MAX_DISTANCE_METERS));
        List<CommanderVoicePhrase.Segment> segments = CommanderVoicePhrase.build(option, safeBearing,
                safeDistance, sender.getRandom().nextInt(VoiceClip.contactCount()),
                sender.getRandom().nextInt(VoiceClip.closeCount()));
        // 聊天栏只报大概数：够远就报四舍五入后的档位，近了就写"非常近"——和语音念的口径一致
        Component rangeText = CommanderVoicePhrase.isCloseRange(safeDistance)
                ? Component.translatable("message.dragonrise_reforge.voice.distance_close")
                : Component.literal(CommanderVoicePhrase.reportedRange(safeDistance) + " m");
        Component message = Component.translatable("message.dragonrise_reforge.voice.alert",
                sender.getDisplayName(), Component.translatable(option.nameKey()), safeBearing, rangeText);
        VoiceBroadcaster.broadcast(sender, segments, option.id(), message);
        */
    }
}
