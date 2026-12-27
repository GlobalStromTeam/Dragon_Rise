package com.redabysslucia.dragonrise_reforge.client.commander;

// import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.commander.QuickVoiceGroup;
import com.redabysslucia.dragonrise_reforge.item.RadioGate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
// import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
// import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * 快捷口令的输入处理（FORGE 总线）：<b>只认键盘，不碰鼠标</b>。
 *
 * <p>没有 Screen：菜单是 {@link QuickVoiceOverlay} 画的 HUD 叠层，状态在 {@link QuickVoiceMenu} 里，
 * 所以打开菜单时原版不会释放鼠标，视角照常能转。</p>
 *
 * <h2>数字键为什么这么绕</h2>
 * <p>直觉写法是监听 {@link InputEvent.Key} 再 {@code setCanceled(true)}，但这在 1.20.1 上<b>拦不住原版</b>：
 * 那套取消只影响 Forge 自己的钩子，{@code KeyboardHandler} 早已把这次按下计进
 * {@link KeyMapping#consumeClick()} 的计数，紧接着 {@code Minecraft#handleKeybinds()} 照常消费，
 * 于是菜单开着、快捷栏照样被切走。</p>
 *
 * <p>真正管用的做法是<b>抢在 {@code handleKeybinds} 之前把计数吃掉</b>两种通道一起上，互相兜底：</p>
 * <ol>
 *   <li>{@link InputEvent.Key}：按键一进来就处理选择，并置一个"本 tick 已处理"的标记；</li>
 *   <li>{@code ClientTickEvent.START}（在 {@code Minecraft#tick()} 开头，早于 {@code handleKeybinds()}）：
 *       把快捷栏键的点击消费掉——<b>这一步是快捷栏不动的原因</b>；如果上面那次没生效（标记为假），
 *       这里再补一次选择，保证不漏。</li>
 * </ol>
 *
 * <ul>
 *   <li>Z / X / C：开/关菜单（手持对讲机时）</li>
 *   <li>1-9 与小键盘 1-9：选择条目，不切快捷栏</li>
 *   <li>退格：退回上一级；Esc：交给原版（弹暂停界面时菜单自动收起）</li>
 * </ul>
 */
// 便携电台停用快捷语音，不再监听按键或拦截快捷栏数字键。
// @Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class QuickVoiceClient {

    /** 本次 tick 里被 {@link InputEvent.Key} 当作菜单输入处理过的键码（-1 = 没有） */
    private static int handledKeyCode = -1;

    private QuickVoiceClient() {
    }

    /**
     * 每 tick 的输入处理。
     *
     * <p>{@code START} 抢数字键（必须早于 {@code handleKeybinds}），{@code END} 管开关与状态清理。</p>
     *
     * @param event 客户端 tick 事件
     */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            seizeHotbarDigits();
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            CommanderVoiceAnnouncer.clear();
            QuickVoiceMenu.close();
            return;
        }
        boolean able = RadioGate.holdsRadio(minecraft.player);
        // 对讲机放下 / 开着别的界面（背包、聊天…）：菜单直接收掉，免得压在后面
        if (!able || minecraft.screen != null) {
            QuickVoiceMenu.close();
        }
        boolean allowed = able;
        consume(QuickVoiceKeys.OPEN_Z, QuickVoiceGroup.Z, allowed);
        consume(QuickVoiceKeys.OPEN_X, QuickVoiceGroup.X, allowed);
        consume(QuickVoiceKeys.OPEN_C, QuickVoiceGroup.C, allowed);
    }

    /**
     * 菜单开着时，把快捷栏键这一次的点击抢在 {@code handleKeybinds} 之前吃掉。
     *
     * <p><b>注意最后一击</b>：让菜单关掉的那次选择，键盘事件已经把菜单关了，
     * 所以这里不能拿"菜单还开着吗"当门槛——否则那一下的计数没被吃掉，
     * {@code handleKeybinds} 就把它当成切快捷栏。判定改成"这次按键是不是被我们当菜单输入处理过"。</p>
     */
    private static void seizeHotbarDigits() {
        int code = handledKeyCode;
        handledKeyCode = -1;
        KeyMapping[] slots = Minecraft.getInstance().options.keyHotbarSlots;

        // ① 键盘事件已经处理过这个键：把它对应的快捷栏计数清掉（不选，已经选过了）
        if (code >= 0) {
            for (int i = 0; i < slots.length && i < 9; i++) {
                if (slots[i].getKey().getValue() == code) {
                    while (slots[i].consumeClick()) {
                        // 只清计数
                    }
                }
            }
        }

        // ② 菜单还开着（键盘事件没赶上 / 选了但没关菜单）：按槽位兜底选择，同样把计数吃掉
        if (!QuickVoiceMenu.isOpen()) {
            return;
        }
        for (int i = 0; i < slots.length && i < 9; i++) {
            if (!slots[i].consumeClick()) {
                continue;
            }
            QuickVoiceMenu.select(i);
            while (slots[i].consumeClick()) {
                // 同一槽位重复点击也吃掉
            }
            if (!QuickVoiceMenu.isOpen()) {
                // 这一下把菜单关了：其余槽位的计数也清掉，免得顺手切了快捷栏
                for (int j = 0; j < slots.length && j < 9; j++) {
                    while (slots[j].consumeClick()) {
                        // 只清计数
                    }
                }
                return;
            }
        }
    }

    /**
     * 消费某个分组键的按下次数。
     *
     * @param key 按键
     * @param group 按键对应的分组
     * @param allowed 当前是否允许使用快捷口令
     */
    private static void consume(KeyMapping key, QuickVoiceGroup group, boolean allowed) {
        while (key.consumeClick()) {
            if (!allowed) {
                continue;
            }
            if (QuickVoiceMenu.isOpen()) {
                // 菜单开着：再按一次（任意分组键）就关掉
                QuickVoiceMenu.close();
            } else {
                QuickVoiceMenu.open(group);
            }
        }
    }

    /**
     * 键盘事件：数字键（含小键盘）选择、退格回退。
     *
     * <p>这里的选择是"提前处理"，快捷栏的计数由 {@link #seizeHotbarDigits()} 在同一 tick 的开头清掉。</p>
     *
     * @param event 键盘输入事件
     */
    @SubscribeEvent
    public static void onKeyInput(InputEvent.Key event) {
        if (!QuickVoiceMenu.isOpen() || event.getAction() != GLFW.GLFW_PRESS) {
            return;
        }
        int key = event.getKey();
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            QuickVoiceMenu.back();
            return;
        }
        int index = digitIndex(key);
        if (index >= 0) {
            QuickVoiceMenu.select(index);
            // 记下这次键码：即使 select 把菜单关掉了，下一个 tick 开头也要把这次点击从快捷栏手里抢回来
            handledKeyCode = key;
        }
    }

    /**
     * GLFW 键码 → 菜单条目下标。
     *
     * @param key GLFW 键码
     * @return 0-8（对应数字 1-9）；不是数字键返回 -1
     */
    private static int digitIndex(int key) {
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9) {
            return key - GLFW.GLFW_KEY_1;
        }
        if (key >= GLFW.GLFW_KEY_KP_1 && key <= GLFW.GLFW_KEY_KP_9) {
            return key - GLFW.GLFW_KEY_KP_1;
        }
        return -1;
    }
}
