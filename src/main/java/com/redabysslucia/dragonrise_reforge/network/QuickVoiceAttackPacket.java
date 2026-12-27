package com.redabysslucia.dragonrise_reforge.network;

import net.minecraft.network.FriendlyByteBuf;
// import net.minecraft.network.chat.Component;
// import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import com.redabysslucia.dragonrise_reforge.commander.AttackAmmo;
import com.redabysslucia.dragonrise_reforge.commander.AttackResult;
import com.redabysslucia.dragonrise_reforge.commander.AttackTarget;
// import com.redabysslucia.dragonrise_reforge.commander.CommanderVoicePhrase;
// import com.redabysslucia.dragonrise_reforge.item.RadioGate;

// import java.util.List;
// import java.util.Map;
// import java.util.UUID;
// import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 攻击口令：客户端每选完一级就往服务端报一次，服务端拼好那一段语音再广播。
 *
 * <p>整套交互分三拍，对应三个 {@code stage}：</p>
 * <ol>
 *   <li>{@link #STAGE_START}：刚选中"攻击" → 念 <b>Gunner.</b>，然后客户端弹出弹种子菜单；</li>
 *   <li>{@link #STAGE_COMBO}：弹种 + 目标都选完 → 念 <b>Sabot. → Truck.</b> 这样的组合；</li>
 *   <li>{@link #STAGE_RESULT}：命中 / 未命中选完 → 念结果，口令结束。</li>
 * </ol>
 *
 * <p>弹种选完自己不出声（否则跟第二拍重复），这是设计里"组合播放"的意思。</p>
 *
 * <p>每一拍都会在聊天栏留一行对应的文字（炮手 / 穿甲弹-卡车 / 命中），
 * 和语音念的口径一致，静音玩的人也看得懂。</p>
 *
 * @param stage 第几拍（见上面的常量）
 * @param ammoId 弹种 id（第二、三拍要）
 * @param targetId 目标 id（第二、三拍要）
 * @param resultId 命中/未命中 id（第三拍要）
 */
public record QuickVoiceAttackPacket(int stage, int ammoId, int targetId, int resultId) {

    /** 第一拍：叫炮手 */
    public static final int STAGE_START = 0;
    /** 第二拍：弹种 + 目标 */
    public static final int STAGE_COMBO = 1;
    /** 第三拍：命中 / 未命中 */
    public static final int STAGE_RESULT = 2;

    // 同一玩家两次操作的最小间隔（毫秒），防连点
    // private static final long SERVER_COOLDOWN_MS = 150L;

    // 上次收到的操作时间（按玩家）
    // private static final Map<UUID, Long> LAST_SENT_AT = new ConcurrentHashMap<>();

    /**
     * 编码。
     *
     * @param buffer 缓冲区
     */
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(stage);
        buffer.writeVarInt(ammoId);
        buffer.writeVarInt(targetId);
        buffer.writeVarInt(resultId);
    }

    /**
     * 解码。
     *
     * @param buffer 缓冲区
     * @return 包
     */
    public static QuickVoiceAttackPacket decode(FriendlyByteBuf buffer) {
        return new QuickVoiceAttackPacket(buffer.readVarInt(), buffer.readVarInt(),
                buffer.readVarInt(), buffer.readVarInt());
    }

    /**
     * 兼容旧客户端，收到攻击口令后直接忽略。
     *
     * @param contextSupplier 网络上下文
     */
    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.setPacketHandled(true);
        /* 旧的攻击口令与广播，保留供迁移。
        ServerPlayer sender = context.getSender();
        if (sender == null) {
            return;
        }
        // 必须手持对讲机（客户端已经拦过一次，这里是防改包）
        if (!RadioGate.holdsRadio(sender)) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = LAST_SENT_AT.get(sender.getUUID());
        if (last != null && now - last < SERVER_COOLDOWN_MS) {
            return;
        }

        if (stage == STAGE_START) {
            LAST_SENT_AT.put(sender.getUUID(), now);
            // 这一拍念 Gunner.，聊天栏同步留一行"炮手"
            Component message = Component.translatable("message.dragonrise_reforge.voice.attack.start",
                    sender.getDisplayName());
            VoiceBroadcaster.broadcast(sender, CommanderVoicePhrase.buildAttackStart(), -1, message);
            return;
        }

        AttackAmmo ammo = AttackAmmo.byId(ammoId);
        AttackTarget target = AttackTarget.byId(targetId);
        if (ammo == null || target == null) {
            return;
        }
        if (stage == STAGE_COMBO) {
            LAST_SENT_AT.put(sender.getUUID(), now);
            // 这一拍念"弹种 + 目标"，聊天栏就是"穿甲弹-卡车"
            Component message = Component.translatable("message.dragonrise_reforge.voice.attack.combo",
                    sender.getDisplayName(),
                    Component.translatable(ammo.nameKey()),
                    Component.translatable(target.nameKey()));
            VoiceBroadcaster.broadcast(sender,
                    CommanderVoicePhrase.buildAttackCombo(ammo, target), -1, message);
            return;
        }
        if (stage != STAGE_RESULT) {
            return;
        }
        AttackResult result = AttackResult.byId(resultId);
        if (result == null) {
            return;
        }
        LAST_SENT_AT.put(sender.getUUID(), now);
        List<CommanderVoicePhrase.Segment> segments = CommanderVoicePhrase.buildAttackResult(result,
                sender.getRandom().nextInt(result.variantCount()));
        // 命中 / 未命中单独再发一行
        Component message = Component.translatable("message.dragonrise_reforge.voice.attack.result",
                sender.getDisplayName(), Component.translatable(result.nameKey()));
        VoiceBroadcaster.broadcast(sender, segments, -1, message);
        */
    }
}
