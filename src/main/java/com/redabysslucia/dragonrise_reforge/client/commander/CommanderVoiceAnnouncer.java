package com.redabysslucia.dragonrise_reforge.client.commander;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
// import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
// import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
// import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.network.QuickVoiceBroadcastPacket;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 快捷口令在客户端的播放队列。
 *
 * <p>服务端发来的是一整条时间轴（音效 id + 相对开头的偏移 + 本片时长）。这里把它们塞进一个队列，
 * 每 tick 递减剩余时间，归零的那一片立刻播——于是整句口令是<b>连读</b>的，
 * 而且各片的播放时机不再受网络抖动影响（只有整句的开头会有一点延迟）。</p>
 *
 * <p>一个 tick 按 50 ms 计（原版 20 tps 的名义值），入队时把偏移四舍五入到 tick 网格上——
 * 每片最多偏 25 ms，听不出来，但也不会像"向上取整"那样系统性往后拖。</p>
 *
 * <p><b>不叠音</b>：新的一条口令如果赶上队列里还有没念完的，会整体往后排，
 * 而不是跟上一句同时响。攻击口令是分三拍触发的（Gunner. → 弹种+目标 → 命中/未命中），
 * 玩家手快的时候第二拍和第三拍本来就容易撞上，这条规则保证它们永远一句接一句。</p>
 */
// 快捷语音停用，保留播放队列供迁移。
// @Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CommanderVoiceAnnouncer {

    /** 音量（略大于 1，隔着车体也听得清） */
    private static final float VOLUME = 1.5F;
    /** 音调 */
    private static final float PITCH = 1.0F;
    /** 一个 tick 对应的毫秒数 */
    private static final int TICK_MS = 50;
    /** 两条口令之间的最小间隔（毫秒） */
    private static final int GAP_BETWEEN_ANNOUNCEMENTS_MS = 200;

    /** 待播队列（客户端主线程独占） */
    private static final List<Pending> QUEUE = new ArrayList<>();

    private CommanderVoiceAnnouncer() {
    }

    /**
     * 排队一片待播语音。
     */
    private static final class Pending {

        /** 还剩多少毫秒该播 */
        private int remainingMs;
        /** 这一片本身多长 */
        private final int durationMs;
        /** 音效 */
        private final SoundEvent sound;
        /** 声源 X */
        private final double x;
        /** 声源 Y */
        private final double y;
        /** 声源 Z */
        private final double z;

        private Pending(SoundEvent sound, int durationMs, double x, double y, double z) {
            this.sound = sound;
            this.durationMs = durationMs;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /**
     * 收下一条广播，按时间轴排期（队列没空就接在后面）。
     *
     * @param packet 广播包
     */
    public static void schedule(QuickVoiceBroadcastPacket packet) {
        int count = Math.min(packet.sounds().length,
                Math.min(packet.offsetsMs().length, packet.durationsMs().length));
        if (count <= 0) {
            return;
        }
        // 队列里还有没念完的先把它念完，再轮到这一条（+ 一个小间隔）
        int baseOffset = 0;
        for (Pending pending : QUEUE) {
            baseOffset = Math.max(baseOffset, pending.remainingMs + pending.durationMs);
        }
        if (baseOffset > 0) {
            baseOffset += GAP_BETWEEN_ANNOUNCEMENTS_MS;
        }
        for (int i = 0; i < count; i++) {
            SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(packet.sounds()[i]);
            if (sound == null) {
                continue;
            }
            Pending pending = new Pending(sound, packet.durationsMs()[i],
                    packet.x(), packet.y(), packet.z());
            // 对齐到 tick 网格（四舍五入），误差比向上取整小一半
            pending.remainingMs = baseOffset
                    + Math.round(packet.offsetsMs()[i] / (float) TICK_MS) * TICK_MS;
            QUEUE.add(pending);
        }
    }

    /**
     * 每 tick 推进队列，到点的播放。
     *
     * @param event 客户端 tick 事件
     */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            QUEUE.clear();
            return;
        }
        if (QUEUE.isEmpty()) {
            return;
        }
        Iterator<Pending> iterator = QUEUE.iterator();
        while (iterator.hasNext()) {
            Pending pending = iterator.next();
            pending.remainingMs -= TICK_MS;
            if (pending.remainingMs <= 0) {
                minecraft.level.playLocalSound(pending.x, pending.y, pending.z, pending.sound,
                        SoundSource.NEUTRAL, VOLUME, PITCH, false);
                iterator.remove();
            }
        }
    }

    /**
     * 清空队列（退出世界时用）。
     */
    public static void clear() {
        QUEUE.clear();
    }
}
