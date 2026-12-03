package com.redabysslucia.dragonrise_reforge.sound;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.RegistryObject;

/**
 * 快捷口令语音包里的"单片"音频（接敌段 / 方位角数字 / 近距离）。
 *
 * <p>报距那一段是 50 m 一档的梯子，档位多、还会增减，单独放在 {@link RangeVoice}。</p>
 *
 * <p>每个常量 = 一个独立 ogg（{@link ModVoiceSounds#SOUNDS}）+ 它的真实时长（毫秒，取自 ffprobe）。
 * 时长用来给拼接排期：下一片从"上一片 + 时长 + 间隔"开始，所以念出来是一句连贯的话，
 * 而不是一堆挤在一起或隔着长长空白的声音。</p>
 *
 * <p>时长一律<b>向上取整</b>——宁可比实际长几毫秒（多出一点停顿），也不要短（会把下一个字盖掉）。
 * 换音频时记得同步改这里的数字。</p>
 */
public enum VoiceClip {

    // ---------------------------------------------------------------- 接敌段（五选一，只念一次）

    /** Target.（0.425 s） */
    CONTACT_5(ModVoiceSounds.VOICE_CONTACT_5, 430),
    /** Target.（0.389 s） */
    CONTACT_1(ModVoiceSounds.VOICE_CONTACT_1, 395),
    /** Range.（0.768 s） */
    CONTACT_2(ModVoiceSounds.VOICE_CONTACT_2, 775),
    /** Range.（0.850 s） */
    CONTACT_3(ModVoiceSounds.VOICE_CONTACT_3, 855),
    /** Range.（0.874 s） */
    CONTACT_4(ModVoiceSounds.VOICE_CONTACT_4, 880),

    // ---------------------------------------------------------------- 方位角数字 0-9

    /** 数字 0（0.447 s） */
    DIGIT_0(ModVoiceSounds.VOICE_DIGIT_0, 450),
    /** 数字 1（0.353 s） */
    DIGIT_1(ModVoiceSounds.VOICE_DIGIT_1, 355),
    /** 数字 2（0.348 s） */
    DIGIT_2(ModVoiceSounds.VOICE_DIGIT_2, 350),
    /** 数字 3（0.369 s） */
    DIGIT_3(ModVoiceSounds.VOICE_DIGIT_3, 370),
    /** 数字 4（0.313 s） */
    DIGIT_4(ModVoiceSounds.VOICE_DIGIT_4, 315),
    /** 数字 5（0.232 s） */
    DIGIT_5(ModVoiceSounds.VOICE_DIGIT_5, 235),
    /** 数字 6（0.558 s） */
    DIGIT_6(ModVoiceSounds.VOICE_DIGIT_6, 560),
    /** 数字 7（0.439 s） */
    DIGIT_7(ModVoiceSounds.VOICE_DIGIT_7, 440),
    /** 数字 8（0.186 s） */
    DIGIT_8(ModVoiceSounds.VOICE_DIGIT_8, 190),
    /** 数字 9（0.432 s） */
    DIGIT_9(ModVoiceSounds.VOICE_DIGIT_9, 435),

    // ---------------------------------------------------------------- 近距离（200 m 以内，四选一）

    /** Point blank!（1.008 s） */
    CLOSE_1(ModVoiceSounds.VOICE_CLOSE_1, 1010),
    /** Point blank.（1.044 s） */
    CLOSE_2(ModVoiceSounds.VOICE_CLOSE_2, 1045),
    /** Point blank.（1.070 s） */
    CLOSE_3(ModVoiceSounds.VOICE_CLOSE_3, 1070),
    /** Near.（0.746 s） */
    CLOSE_4(ModVoiceSounds.VOICE_CLOSE_4, 750),

    // ---------------------------------------------------------------- 攻击：呼叫 + 弹种 + 目标 + 结果

    /** Gunner.（0.426 s） */
    GUNNER(ModVoiceSounds.VOICE_GUNNER, 430),
    /** Sabot.（0.480 s） */
    SABOT(ModVoiceSounds.VOICE_SABOT, 485),
    /** Missile.（0.363 s） */
    MISSILE(ModVoiceSounds.VOICE_MISSILE, 370),
    /** Smoke.（0.412 s） */
    SMOKE(ModVoiceSounds.VOICE_SMOKE, 415),
    /** Tank!（0.500 s） */
    TANK(ModVoiceSounds.VOICE_TANK, 505),
    /** PC.（0.614 s） */
    PC(ModVoiceSounds.VOICE_PC, 620),
    /** Truck.（0.500 s） */
    TRUCK(ModVoiceSounds.VOICE_TRUCK, 505),
    /** Impact. On target.（1.196 s） */
    HIT_1(ModVoiceSounds.VOICE_HIT_1, 1200),
    /** Nice shot.（0.639 s） */
    HIT_2(ModVoiceSounds.VOICE_HIT_2, 645),
    /** Miss.（0.509 s） */
    MISS_1(ModVoiceSounds.VOICE_MISS_1, 515),
    /** On target. No kill.（1.343 s） */
    MISS_2(ModVoiceSounds.VOICE_MISS_2, 1350);

    /** 接敌段的五个候选（每次随机抽一个，只念一次） */
    private static final VoiceClip[] CONTACT = {CONTACT_5, CONTACT_1, CONTACT_2, CONTACT_3, CONTACT_4};

    /** 0-9 的下标查表（顺序与 {@link #DIGIT_0}…{@link #DIGIT_9} 一致） */
    private static final VoiceClip[] DIGITS = {DIGIT_0, DIGIT_1, DIGIT_2, DIGIT_3,
            DIGIT_4, DIGIT_5, DIGIT_6, DIGIT_7, DIGIT_8, DIGIT_9};

    /** 200 m 以内的近距离语音（随机挑一个） */
    private static final VoiceClip[] CLOSE = {CLOSE_1, CLOSE_2, CLOSE_3, CLOSE_4};

    /** 命中（随机挑一句） */
    private static final VoiceClip[] HIT = {HIT_1, HIT_2};

    /** 未命中（随机挑一句） */
    private static final VoiceClip[] MISS = {MISS_1, MISS_2};

    /** 注册对象 */
    private final RegistryObject<SoundEvent> holder;
    /** 时长（毫秒） */
    private final int durationMs;

    VoiceClip(RegistryObject<SoundEvent> holder, int durationMs) {
        this.holder = holder;
        this.durationMs = durationMs;
    }

    /**
     * 音效的注册名（跨端传输用 id，而不是对象）。
     *
     * @return 音效 id
     */
    public ResourceLocation id() {
        return holder.getId();
    }

    /**
     * 时长。
     *
     * @return 毫秒
     */
    public int durationMs() {
        return durationMs;
    }

    /**
     * 数字 0-9 对应的语音片。
     *
     * @param digit 数字（会被取绝对值后模 10）
     * @return 数字语音
     */
    public static VoiceClip digit(int digit) {
        return DIGITS[Math.floorMod(digit, 10)];
    }

    /**
     * 接敌段的语音片（五选一）。
     *
     * @param index 变体下标（会被收敛到 0-4）
     * @return 接敌语音
     */
    public static VoiceClip contact(int index) {
        return CONTACT[Math.floorMod(index, CONTACT.length)];
    }

    /**
     * 接敌段的候选数量。
     *
     * @return 数量
     */
    public static int contactCount() {
        return CONTACT.length;
    }

    /**
     * 200 m 以内的近距离语音（四选一）。
     *
     * @param index 变体下标（会被收敛到 0-3）
     * @return 近距离语音
     */
    public static VoiceClip close(int index) {
        return CLOSE[Math.floorMod(index, CLOSE.length)];
    }

    /**
     * 近距离语音的变体数量。
     *
     * @return 数量
     */
    public static int closeCount() {
        return CLOSE.length;
    }

    /**
     * 命中语音（二选一）。
     *
     * @param index 变体下标（会被收敛到 0-1）
     * @return 命中语音
     */
    public static VoiceClip hit(int index) {
        return HIT[Math.floorMod(index, HIT.length)];
    }

    /**
     * 命中语音的变体数量。
     *
     * @return 数量
     */
    public static int hitCount() {
        return HIT.length;
    }

    /**
     * 未命中语音（二选一）。
     *
     * @param index 变体下标（会被收敛到 0-1）
     * @return 未命中语音
     */
    public static VoiceClip miss(int index) {
        return MISS[Math.floorMod(index, MISS.length)];
    }

    /**
     * 未命中语音的变体数量。
     *
     * @return 数量
     */
    public static int missCount() {
        return MISS.length;
    }
}
