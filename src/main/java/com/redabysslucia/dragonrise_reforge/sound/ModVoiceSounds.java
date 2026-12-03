package com.redabysslucia.dragonrise_reforge.sound;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 快捷口令的语音音效注册表（从 ywzj_redhammer 搬过来）。
 *
 * <p>对应的 ogg 在 {@code assets/dragonrise_reforge/sounds/commander/voice/*.ogg}，
 * 名字与 {@code assets/dragonrise_reforge/sounds.json} 里的键一一对应。</p>
 *
 * <p><b>注意：</b>所有这些 {@link RegistryObject} 必须是顶层 {@code static final} 字段。
 * {@link DeferredRegister} 只在 {@code RegisterEvent} 触发的那一刻收集"当时已经注册过"的条目，
 * 藏进嵌套类 / 枚举的静态初始化会导致音效静默丢失。</p>
 *
 * <p>报距梯子（300-2000 m，一档一个音效）是数据表，统一由 {@link RangeVoice} 注册，见下面的静态块。</p>
 */
public final class ModVoiceSounds {

    /** 语音音效延迟注册表 */
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Dragonrise_reforge.MODID);

    // ---------------------------------------------------------------- 快捷口令：接敌（索敌）

    /** 索敌：接敌段候选 5（Target.） */
    public static final RegistryObject<SoundEvent> VOICE_CONTACT_5 = register("commander_voice_contact_5");
    /** 索敌：接敌段候选 1（Target.） */
    public static final RegistryObject<SoundEvent> VOICE_CONTACT_1 = register("commander_voice_contact_1");
    /** 索敌：接敌段候选 2（Range.） */
    public static final RegistryObject<SoundEvent> VOICE_CONTACT_2 = register("commander_voice_contact_2");
    /** 索敌：接敌段候选 3（Range.） */
    public static final RegistryObject<SoundEvent> VOICE_CONTACT_3 = register("commander_voice_contact_3");
    /** 索敌：接敌段候选 4（Range.） */
    public static final RegistryObject<SoundEvent> VOICE_CONTACT_4 = register("commander_voice_contact_4");

    // ---------------------------------------------------------------- 快捷口令：方位角数字

    /** 方位角数字 0 */
    public static final RegistryObject<SoundEvent> VOICE_DIGIT_0 = register("commander_voice_digit_0");
    /** 方位角数字 1 */
    public static final RegistryObject<SoundEvent> VOICE_DIGIT_1 = register("commander_voice_digit_1");
    /** 方位角数字 2 */
    public static final RegistryObject<SoundEvent> VOICE_DIGIT_2 = register("commander_voice_digit_2");
    /** 方位角数字 3 */
    public static final RegistryObject<SoundEvent> VOICE_DIGIT_3 = register("commander_voice_digit_3");
    /** 方位角数字 4 */
    public static final RegistryObject<SoundEvent> VOICE_DIGIT_4 = register("commander_voice_digit_4");
    /** 方位角数字 5 */
    public static final RegistryObject<SoundEvent> VOICE_DIGIT_5 = register("commander_voice_digit_5");
    /** 方位角数字 6 */
    public static final RegistryObject<SoundEvent> VOICE_DIGIT_6 = register("commander_voice_digit_6");
    /** 方位角数字 7 */
    public static final RegistryObject<SoundEvent> VOICE_DIGIT_7 = register("commander_voice_digit_7");
    /** 方位角数字 8 */
    public static final RegistryObject<SoundEvent> VOICE_DIGIT_8 = register("commander_voice_digit_8");
    /** 方位角数字 9 */
    public static final RegistryObject<SoundEvent> VOICE_DIGIT_9 = register("commander_voice_digit_9");

    // ---------------------------------------------------------------- 快捷口令：近距离（300 m 内）

    /** 近距离：Point blank! */
    public static final RegistryObject<SoundEvent> VOICE_CLOSE_1 = register("commander_voice_close_1");
    /** 近距离：Point blank. */
    public static final RegistryObject<SoundEvent> VOICE_CLOSE_2 = register("commander_voice_close_2");
    /** 近距离：Point blank. */
    public static final RegistryObject<SoundEvent> VOICE_CLOSE_3 = register("commander_voice_close_3");
    /** 近距离：Near. */
    public static final RegistryObject<SoundEvent> VOICE_CLOSE_4 = register("commander_voice_close_4");

    // ---------------------------------------------------------------- 快捷口令：攻击（二级菜单选出来的短句）

    /** 攻击：呼叫炮手（Gunner.） */
    public static final RegistryObject<SoundEvent> VOICE_GUNNER = register("commander_voice_gunner");
    /** 攻击：穿甲弹（Sabot.） */
    public static final RegistryObject<SoundEvent> VOICE_SABOT = register("commander_voice_sabot");
    /** 攻击：导弹（Missile.） */
    public static final RegistryObject<SoundEvent> VOICE_MISSILE = register("commander_voice_missile");
    /** 攻击：烟雾弹（Smoke.） */
    public static final RegistryObject<SoundEvent> VOICE_SMOKE = register("commander_voice_smoke");
    /** 攻击：目标坦克（Tank!） */
    public static final RegistryObject<SoundEvent> VOICE_TANK = register("commander_voice_tank");
    /** 攻击：目标装甲车（PC.） */
    public static final RegistryObject<SoundEvent> VOICE_PC = register("commander_voice_pc");
    /** 攻击：目标卡车（Truck.） */
    public static final RegistryObject<SoundEvent> VOICE_TRUCK = register("commander_voice_truck");
    /** 攻击结果：命中 1（Impact. On target.） */
    public static final RegistryObject<SoundEvent> VOICE_HIT_1 = register("commander_voice_hit_1");
    /** 攻击结果：命中 2（Nice shot.） */
    public static final RegistryObject<SoundEvent> VOICE_HIT_2 = register("commander_voice_hit_2");
    /** 攻击结果：未命中 1（Miss.） */
    public static final RegistryObject<SoundEvent> VOICE_MISS_1 = register("commander_voice_miss_1");
    /** 攻击结果：未命中 2（On target. No kill.） */
    public static final RegistryObject<SoundEvent> VOICE_MISS_2 = register("commander_voice_miss_2");

    static {
        // 报距梯子：commander_voice_range_300 … _2000，一档一个音效（数据表在 RangeVoice）
        // 必须写在这里，保证条目在 RegisterEvent 之前就已注册。
        RangeVoice.register(SOUNDS);
    }

    private ModVoiceSounds() {
    }

    /**
     * 注册一个可变作用距离的音效。
     *
     * @param name 音效名（= sounds.json 里的键）
     * @return 注册对象
     */
    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                new ResourceLocation(Dragonrise_reforge.MODID, name)));
    }

    /**
     * 挂到 MOD 总线。
     *
     * @param modEventBus MOD 事件总线
     */
    public static void register(IEventBus modEventBus) {
        SOUNDS.register(modEventBus);
    }
}
