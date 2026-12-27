package com.redabysslucia.dragonrise_reforge.client.commander;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
// import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
// import net.minecraftforge.fml.common.Mod;
// import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.commander.QuickVoiceGroup;
import org.lwjgl.glfw.GLFW;

/**
 * 快捷口令的按键映射：Z / X / C 三个键位。
 *
 * <p>三个键一一对应 {@link QuickVoiceGroup}：<b>Z = 索敌</b>（现在唯一有内容的一组），
 * X / C 先占位（按下去会开菜单，但里面写着"暂未开放"），等以后有第二、第三组口令时直接往里加条目。</p>
 *
 * <p>注意：{@link RegisterKeyMappingsEvent} 是 MOD 总线事件，必须用
 * {@code bus = Mod.EventBusSubscriber.Bus.MOD}，否则按键永远不会注册（按键无效）。
 * 按键的消费处理在 {@link QuickVoiceClient}（FORGE 总线）。</p>
 */
// 便携电台停用快捷语音，不注册 Z / X / C。
// @Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT,
//         bus = Mod.EventBusSubscriber.Bus.MOD)
public final class QuickVoiceKeys {

    /** 按键分类 */
    private static final String CATEGORY = "key.categories.dragonrise_reforge.voice";

    /** Z 键：索敌 */
    public static final KeyMapping OPEN_Z = new KeyMapping(
            "key.dragonrise_reforge.voice_z",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_Z,
            CATEGORY);

    /** X 键：预留 */
    public static final KeyMapping OPEN_X = new KeyMapping(
            "key.dragonrise_reforge.voice_x",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_X,
            CATEGORY);

    /** C 键：预留 */
    public static final KeyMapping OPEN_C = new KeyMapping(
            "key.dragonrise_reforge.voice_c",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_C,
            CATEGORY);

    private QuickVoiceKeys() {
    }

    /**
     * 注册按键映射。
     *
     * @param event 注册事件
     */
    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        /*
        event.register(OPEN_Z);
        event.register(OPEN_X);
        event.register(OPEN_C);
        */
    }

    /**
     * 该键位是否就是某个分组键（菜单开着时再按一次就关掉）。
     *
     * @param keyCode GLFW 键码
     * @return 对应分组；不是分组键返回 null
     */
    public static QuickVoiceGroup groupOf(int keyCode) {
        if (OPEN_Z.getKey().getValue() == keyCode) {
            return QuickVoiceGroup.Z;
        }
        if (OPEN_X.getKey().getValue() == keyCode) {
            return QuickVoiceGroup.X;
        }
        if (OPEN_C.getKey().getValue() == keyCode) {
            return QuickVoiceGroup.C;
        }
        return null;
    }
}
