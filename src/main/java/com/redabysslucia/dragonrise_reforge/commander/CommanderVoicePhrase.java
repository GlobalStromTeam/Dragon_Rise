package com.redabysslucia.dragonrise_reforge.commander;

import net.minecraft.resources.ResourceLocation;
import com.redabysslucia.dragonrise_reforge.sound.RangeVoice;
import com.redabysslucia.dragonrise_reforge.sound.VoiceClip;

import java.util.ArrayList;
import java.util.List;

/**
 * 快捷口令的语音拼接方案：把若干段语音排成一条时间轴。
 *
 * <p>以"索敌"为例，念出来是：</p>
 * <pre>
 *   [接敌段] 从 contact1-5 里随机抽一句，只念一次
 *   [方位角] 三位数字，逐位念（140 → 一、四、零）
 *   [距离段] 300 m 以内随机给一句 Point blank / Near（"非常近"），
 *            否则报 {@link RangeVoice} 梯子里最接近的一档（300/350/…/2000）
 * </pre>
 *
 * <p>每片记录的是"相对于本句开头的偏移毫秒"。客户端收到后按偏移排期播放，
 * 因此拼接是<b>真正的连读</b>：下一片从上一片念完 + 一个小间隔开始，不靠固定节拍猜。</p>
 */
public final class CommanderVoicePhrase {

    /** 接敌段与方位角之间、方位角与距离段之间的停顿（毫秒） */
    public static final int GAP_BETWEEN_SECTIONS_MS = 160;

    /** 方位角逐位数字之间的停顿（毫秒）——比段间停顿短，念成一串数字 */
    public static final int GAP_BETWEEN_DIGITS_MS = 40;

    /** 小于这个距离（米）算"非常近"，用 close 语音而不是报距 */
    public static final int CLOSE_MAX_METERS = 300;

    /** 距离上限（米），超出按上限算（也用来挡住客户端乱填的数） */
    public static final int MAX_DISTANCE_METERS = 10000;

    private CommanderVoicePhrase() {
    }

    /**
     * 语音时间轴上的一片。
     *
     * @param sound 音效 id
     * @param offsetMs 相对本句开头的偏移（毫秒）
     * @param durationMs 这一片本身多长（毫秒）——客户端靠它算"整句什么时候念完"，
     *                   好把下一条口令排在后面而不是叠上来
     */
    public record Segment(ResourceLocation sound, int offsetMs, int durationMs) {
    }

    /**
     * 拼接用的内部单位：一个音效 + 它有多长。
     *
     * @param sound 音效 id
     * @param durationMs 时长（毫秒）
     */
    private record Piece(ResourceLocation sound, int durationMs) {
    }

    /**
     * 拼一整句。
     *
     * @param option 菜单条目（决定用哪套"开头段"）
     * @param bearingDegrees 方位角（度，任意值，内部会折算到 0-359）
     * @param distanceMeters 准星离玩家的距离（米）
     * @param contactVariant 接敌段的变体下标（服务端摇一次，保证所有乘员听到同一句）
     * @param closeVariant 近距离语音的变体下标（同上）
     * @return 排好序的语音时间轴
     */
    public static List<Segment> build(QuickVoiceOption option, int bearingDegrees, int distanceMeters,
                                      int contactVariant, int closeVariant) {
        List<Segment> segments = new ArrayList<>();
        int cursor = 0;
        if (option == QuickVoiceOption.CONTACT) {
            // 接敌段：contact1-5 五选一，只念一次（不是五句连读）
            cursor = add(segments, cursor, piece(VoiceClip.contact(contactVariant)), GAP_BETWEEN_SECTIONS_MS);
        }
        // 方位角：三位数字（000-359），逐位念
        int bearing = normalizeBearing(bearingDegrees);
        cursor = add(segments, cursor, piece(VoiceClip.digit(bearing / 100)), GAP_BETWEEN_DIGITS_MS);
        cursor = add(segments, cursor, piece(VoiceClip.digit(bearing / 10 % 10)), GAP_BETWEEN_DIGITS_MS);
        cursor = add(segments, cursor, piece(VoiceClip.digit(bearing % 10)), GAP_BETWEEN_SECTIONS_MS);
        // 距离段：收尾，后面不再留停顿
        Piece range = rangePiece(distanceMeters, closeVariant);
        segments.add(new Segment(range.sound(), cursor, range.durationMs()));
        return segments;
    }

    // ------------------------------------------------------------------ 攻击口令（三级子菜单）

    /**
     * 攻击 · 第一句：选中"攻击"时先叫炮手。
     *
     * @return 只含 Gunner. 的时间轴
     */
    public static List<Segment> buildAttackStart() {
        return single(VoiceClip.GUNNER);
    }

    /**
     * 攻击 · 第二句：弹种 + 目标，连起来念（Sabot. → Truck.）。
     *
     * <p>这一步要等"弹种"和"目标"都选完才出声，所以弹种自己选中的时候是静音的。</p>
     *
     * @param ammo 弹种
     * @param target 目标类型
     * @return 两片的时间轴
     */
    public static List<Segment> buildAttackCombo(AttackAmmo ammo, AttackTarget target) {
        List<Segment> segments = new ArrayList<>();
        int cursor = add(segments, 0, piece(ammo.clip()), GAP_BETWEEN_SECTIONS_MS);
        segments.add(new Segment(target.clip().id(), cursor, target.clip().durationMs()));
        return segments;
    }

    /**
     * 攻击 · 第三句：命中 / 未命中（各有两种录音，随机挑一句）。
     *
     * @param result 命中还是未命中
     * @param variant 变体下标（服务端摇一次，保证所有乘员听到同一句）
     * @return 只含一片的时间轴
     */
    public static List<Segment> buildAttackResult(AttackResult result, int variant) {
        return single(result.clip(variant));
    }

    /**
     * 单片时间轴。
     *
     * @param clip 语音片
     * @return 时间轴
     */
    private static List<Segment> single(VoiceClip clip) {
        List<Segment> segments = new ArrayList<>();
        segments.add(new Segment(clip.id(), 0, clip.durationMs()));
        return segments;
    }

    /**
     * 距离 → 收尾那一片。
     *
     * <p>{@value #CLOSE_MAX_METERS} m 以内用"非常近"那几句；够远了就报
     * {@link RangeVoice} 梯子里最接近的一档。</p>
     *
     * @param distanceMeters 距离（米）
     * @param closeVariant 近距离变体下标
     * @return 距离段
     */
    private static Piece rangePiece(int distanceMeters, int closeVariant) {
        if (isCloseRange(distanceMeters)) {
            return piece(VoiceClip.close(closeVariant));
        }
        int bucket = RangeVoice.bucketFor(distanceMeters);
        return new Piece(RangeVoice.id(bucket), RangeVoice.durationMs(bucket));
    }

    /**
     * 这个距离是不是按"非常近"念（不报数）。
     *
     * @param distanceMeters 距离（米）
     * @return 是否走 close 语音
     */
    public static boolean isCloseRange(int distanceMeters) {
        return distanceMeters < CLOSE_MAX_METERS;
    }

    /**
     * 这个距离最终会报成多少米（四舍五入到最接近的档位）。
     *
     * <p>聊天栏那行用的就是它——和语音念的口径一致，不报准数。</p>
     *
     * @param distanceMeters 实测距离（米）
     * @return 报出去的米数；"非常近"时返回 {@link #CLOSE_MAX_METERS} 以内的原值，
     *         调用方应先用 {@link #isCloseRange} 判断
     */
    public static int reportedRange(int distanceMeters) {
        return isCloseRange(distanceMeters) ? distanceMeters : RangeVoice.bucketFor(distanceMeters);
    }

    /**
     * 把任意角度折算到 0-359。
     *
     * <p>原点正南、向右转为正（与 MC 偏航一致），换成三位数字直接逐位念。</p>
     *
     * @param degrees 角度
     * @return 0-359
     */
    public static int normalizeBearing(int degrees) {
        return Math.floorMod(degrees, 360);
    }

    /**
     * 语音片 → 内部拼接单位。
     *
     * @param clip 语音片
     * @return 拼接单位
     */
    private static Piece piece(VoiceClip clip) {
        return new Piece(clip.id(), clip.durationMs());
    }

    /**
     * 往时间轴上追加一片。
     *
     * @param segments 时间轴
     * @param cursor 当前偏移
     * @param piece 语音片
     * @param gapAfterMs 念完这片后再空多少毫秒
     * @return 新的当前偏移
     */
    private static int add(List<Segment> segments, int cursor, Piece piece, int gapAfterMs) {
        segments.add(new Segment(piece.sound(), cursor, piece.durationMs()));
        return cursor + piece.durationMs() + gapAfterMs;
    }
}
