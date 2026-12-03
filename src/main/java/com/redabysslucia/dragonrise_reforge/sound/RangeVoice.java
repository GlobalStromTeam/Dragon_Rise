package com.redabysslucia.dragonrise_reforge.sound;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 报距语音梯子：距离 → "念哪一档"。
 *
 * <p>每档一个 ogg（{@code sounds/commander/voice/range_<米数>.ogg}）+ 一条音效
 * （{@code commander_voice_range_<米数>}）。距离落在哪一档就念哪一档，
 * 所以口令里的距离永远<b>只会是这些整数之一</b>，不会念出一个不存在的数。</p>
 *
 * <p>梯子是 50 m 一档：300-950 每 50 一档，1000 以后每 100 一档（跟素材本身的密度一致）。</p>
 *
 * <p><b>300 m 以内不查这张表</b>：那段距离交给"非常近"那几句（close1-4），见
 * {@code CommanderVoicePhrase#CLOSE_MAX_METERS}。</p>
 *
 * <p><b>为什么没有 1400</b>：素材里的 {@code range-1400m.wav} 实际念的是
 * "Thirteen hundred"（和 1300 那条内容重复，转写确认过），报 1400 会报错数，
 * 所以这一档直接不列——1400 附近的距离会落到 1300 或 1500。</p>
 *
 * <p><b>200 / 250 是拼的</b>：素材里报距录音从 300 起，没有 200/250 的整句。
 * 这两档用同一说话人的数字片拼成 "two-zero-zero" / "two-five-zero"，
 * 以后拿到整句录音直接替换同名 ogg 即可（顺便改 {@link #TABLE} 里的时长）。</p>
 */
public final class RangeVoice {

    /**
     * 档位表：{米数, 时长毫秒}，<b>必须按米数升序</b>。
     * 时长是 ffprobe 量的，向上取整——宁可多留几毫秒，也不要把下一个字盖掉。
     */
    private static final int[][] TABLE = {
            {300, 621},
            {350, 784},
            {400, 730},
            {450, 689},
            {500, 714},
            {550, 1029},
            {600, 1077},
            {650, 1115},
            {700, 1056},
            {750, 1205},
            {800, 898},
            {850, 977},
            {900, 1044},
            {950, 1225},
            {1000, 1129},
            {1100, 1140},
            {1200, 1154},
            {1300, 1125},
            // 1400 缺失（素材那条念的是 thirteen hundred），见类注释
            {1500, 1104},
            {1600, 1200},
            {1700, 1257},
            {1800, 1184},
            {1900, 1184},
            {2000, 947},
    };

    /** 档位 → 时长（毫秒，{@link #register} 里填） */
    private static final Map<Integer, Integer> DURATIONS_MS = new LinkedHashMap<>();

    private RangeVoice() {
    }

    /**
     * 把全部档位注册进音效注册表。
     *
     * <p>由 {@link ModVoiceSounds} 的静态初始化调用——必须早于 {@code RegisterEvent}，
     * 否则条目会静默丢失。</p>
     *
     * @param registry 音效延迟注册表
     */
    public static void register(DeferredRegister<SoundEvent> registry) {
        for (int[] row : TABLE) {
            int meters = row[0];
            ResourceLocation id = soundId(meters);
            registry.register(id.getPath(), () -> SoundEvent.createVariableRangeEvent(id));
            DURATIONS_MS.put(meters, row[1]);
        }
    }

    /**
     * 某档的音效 id。
     *
     * @param meters 米数
     * @return 音效 id
     */
    public static ResourceLocation id(int meters) {
        return soundId(meters);
    }

    /**
     * 某档的时长。
     *
     * @param meters 米数
     * @return 毫秒；未知档位返回 800（够长，不会压到下一段）
     */
    public static int durationMs(int meters) {
        return DURATIONS_MS.getOrDefault(meters, 800);
    }

    /**
     * 距离 → 最接近的档位。
     *
     * <p>比最小档还近的按最小档、比最大档还远的按最大档；正好卡在中间时取<b>更大</b>的那档
     * （宁可多报一点，不少报）。</p>
     *
     * @param distanceMeters 距离（米）
     * @return 档位米数
     */
    public static int bucketFor(int distanceMeters) {
        int best = TABLE[0][0];
        long bestDelta = Long.MAX_VALUE;
        for (int[] row : TABLE) {
            long delta = Math.abs((long) row[0] - (long) distanceMeters);
            if (delta <= bestDelta) {
                bestDelta = delta;
                best = row[0];
            }
        }
        return best;
    }

    /**
     * 音效注册名。
     *
     * @param meters 米数
     * @return id
     */
    private static ResourceLocation soundId(int meters) {
        return new ResourceLocation(Dragonrise_reforge.MODID, "commander_voice_range_" + meters);
    }
}
