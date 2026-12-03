package com.redabysslucia.dragonrise_reforge.network;

import com.redabysslucia.dragonrise_reforge.commander.CommanderVoicePhrase;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * 把一条语音时间轴发给"能听到的人"（服务端用）。
 *
 * <p>原版（ywzj_redhammer）分"在车上 / 徒步"两种声源；本项目改成<b>对讲机口径</b>：
 * 手持对讲机的人就是发报台，声源在脚下，同一世界里 {@value #RADIO_RADIUS} 格内的玩家都收得到
 * （自己一定在内）。坐在载具里也一样——坐车不影响对讲机。</p>
 *
 * <p>索敌和攻击两套口令都走这里。</p>
 */
public final class VoiceBroadcaster {

    /** 对讲机的广播半径（格） */
    private static final double RADIO_RADIUS = 64.0D;

    private VoiceBroadcaster() {
    }

    /**
     * 广播一条语音，并（可选）给听的人发一行聊天提示。
     *
     * @param sender 发出口令的玩家
     * @param segments 语音时间轴
     * @param tagId 条目 id，只用于显示/调试（-1 = 不属于任何顶层条目）
     * @param message 聊天提示；null 表示这次不放文字
     */
    public static void broadcast(ServerPlayer sender, List<CommanderVoicePhrase.Segment> segments,
                                 int tagId, Component message) {
        if (segments.isEmpty() || !(sender.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 origin = new Vec3(sender.getX(), sender.getY() + 1.0D, sender.getZ());
        double radiusSqr = RADIO_RADIUS * RADIO_RADIUS;
        List<ServerPlayer> listeners = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (player == sender || player.distanceToSqr(sender) <= radiusSqr) {
                listeners.add(player);
            }
        }
        if (listeners.isEmpty()) {
            listeners.add(sender);
        }

        ResourceLocation[] sounds = new ResourceLocation[segments.size()];
        int[] offsets = new int[segments.size()];
        int[] durations = new int[segments.size()];
        for (int i = 0; i < segments.size(); i++) {
            sounds[i] = segments.get(i).sound();
            offsets[i] = segments.get(i).offsetMs();
            durations[i] = segments.get(i).durationMs();
        }
        QuickVoiceBroadcastPacket packet = new QuickVoiceBroadcastPacket(tagId, 0, 0,
                origin.x, origin.y, origin.z, sounds, offsets, durations);
        for (ServerPlayer listener : listeners) {
            ModNetwork.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(() -> listener), packet);
            if (message != null) {
                listener.sendSystemMessage(message);
            }
        }
    }
}
