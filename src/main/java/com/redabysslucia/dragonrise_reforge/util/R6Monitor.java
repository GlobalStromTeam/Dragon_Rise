package com.redabysslucia.dragonrise_reforge.util;

import com.atsuishio.superbwarfare.item.misc.MonitorItem;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.special.R6DroneEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** R6 是独立实体。使用隔离的遥控标记，普通 SBW 平板继续由 RemoteControl 管理。 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class R6Monitor {
    public static final String LINKED_DRONE = "DragonriseR6Drone";
    public static final String LINKED = "DragonriseR6Linked";
    public static final String USING = "DragonriseR6Using";

    private R6Monitor() {}

    public static boolean isLinked(ItemStack stack) {
        var tag = stack.getTag();
        return stack.getItem() instanceof MonitorItem && tag != null && tag.getBoolean(LINKED)
                && !tag.getString(LINKED_DRONE).isEmpty();
    }

    public static boolean isUsing(ItemStack stack) {
        return isLinked(stack) && stack.getTag().getBoolean(USING);
    }

    public static void link(ItemStack stack, String id) {
        var tag = stack.getOrCreateTag();
        tag.putString(LINKED_DRONE, id);
        tag.putBoolean(LINKED, true);
        tag.putBoolean(USING, false);
    }

    public static void unlink(ItemStack stack) {
        stack.removeTagKey(USING);
        stack.removeTagKey(LINKED);
        stack.removeTagKey(LINKED_DRONE);
    }

    public static void use(Player player, ItemStack stack) {
        if (!(player instanceof ServerPlayer server) || !isLinked(stack)) return;
        var drone = R6DroneEntity.findServerDrone(server.serverLevel(), stack.getTag().getString(LINKED_DRONE));
        if (player.isShiftKeyDown()) {
            if (drone != null) drone.releaseController(player);
            unlink(stack);
            return;
        }
        boolean enable = drone != null && drone.getController() == player && player.getMainHandItem() == stack
                && !player.isPassenger() && !isUsing(stack);
        stack.getOrCreateTag().putBoolean(USING, enable);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack != player.getMainHandItem() && isUsing(stack)) stack.removeTagKey(USING);
        }
    }
}
