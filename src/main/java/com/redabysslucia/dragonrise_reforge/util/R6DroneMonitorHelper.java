package com.redabysslucia.dragonrise_reforge.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Compatibility helper for DragonRise's standalone R6/Attack ground drones on SBW 0.8.10+.
 * SBW 0.8.10 moved vehicle remote control to RemoteBindingData/RCEntity and removed
 * MonitorItem.USING / LINKED / LINKED_DRONE / link() / disLink().
 */
public final class R6DroneMonitorHelper {
    public static final String USING = "Using";
    public static final String LINKED = "Linked";
    public static final String LINKED_DRONE = "LinkedDrone";

    private R6DroneMonitorHelper() {}

    public static void link(ItemStack stack, String uuid) {
        CompoundTag tag = stack.getOrCreateTag();
        tag.putBoolean(LINKED, true);
        tag.putString(LINKED_DRONE, uuid);
    }

    public static void disLink(ItemStack stack, Player player) {
        CompoundTag tag = stack.getTag();
        if (tag != null) {
            tag.putBoolean(USING, false);
            tag.putBoolean(LINKED, false);
            tag.remove(LINKED_DRONE);
        }
    }
}
