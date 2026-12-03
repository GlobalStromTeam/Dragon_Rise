package com.redabysslucia.dragonrise_reforge.item;

import com.redabysslucia.dragonrise_reforge.init.ModItems;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * "手里有没有对讲机"的判定——快捷口令的唯一开关。
 *
 * <p>客户端与服务端共用这一处判定：</p>
 * <ul>
 *   <li>客户端：{@code QuickVoiceClient} 每 tick 调一次，决定 Z / X / C 是否放给菜单；</li>
 *   <li>服务端：两个语音包的处理里各调一次，改包也绕不过去。</li>
 * </ul>
 *
 * <p>主手、副手都算——一手拿对讲机、一手拿枪是常见握法。手上放下对讲机的下一 tick，
 * 已经打开的菜单会被 {@code QuickVoiceClient} 关掉。</p>
 */
public final class RadioGate {

    private RadioGate() {
    }

    /**
     * 这个玩家手上拿着对讲机吗（主手或副手）。
     *
     * @param player 玩家（客户端 LocalPlayer / 服务端 ServerPlayer 都行）
     * @return 任一只手拿着对讲机则 true
     */
    public static boolean holdsRadio(Player player) {
        if (player == null) {
            return false;
        }
        return isRadio(player.getMainHandItem()) || isRadio(player.getOffhandItem());
    }

    /**
     * 单个物品栈是不是对讲机。
     *
     * @param stack 物品栈
     * @return 是对讲机则 true
     */
    private static boolean isRadio(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ModItems.RADIO.get());
    }
}
