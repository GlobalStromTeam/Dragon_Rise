package com.redabysslucia.dragonrise_reforge.item;

// import com.redabysslucia.dragonrise_reforge.init.ModItems;
import net.minecraft.world.entity.player.Player;
// import net.minecraft.world.item.ItemStack;

/** 快捷语音暂未绑定任何设备。旧的双手判定保留供迁移。 */
public final class RadioGate {

    private RadioGate() {
    }

    public static boolean holdsRadio(Player player) {
        return false;
        /*
        if (player == null) {
            return false;
        }
        return isRadio(player.getMainHandItem()) || isRadio(player.getOffhandItem());
        */
    }

    /*
    private static boolean isRadio(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ModItems.RADIO.get());
    }
    */
}
