package com.redabysslucia.dragonrise_reforge.events;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class DefenderAdvancement {
    private static final ResourceLocation DEFENDER = new ResourceLocation(Dragonrise_reforge.MODID, "defender");
    private static final ResourceLocation BETTER_TOMORROW = new ResourceLocation(Dragonrise_reforge.MODID, "better_tomorrow");

    private DefenderAdvancement() {}

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) check(player);
    }

    /** 汇总原版按实体类型保存的击杀数，兼容已有存档。 */
    public static void check(ServerPlayer player) {
        long kills = 0;
        for (var type : ModEntities.TERRORISTS) {
            kills += player.getStats().getValue(Stats.ENTITY_KILLED, type.get());
        }
        if (kills > 10) award(player, DEFENDER);
        if (kills > 100) award(player, BETTER_TOMORROW);
    }

    private static void award(ServerPlayer player, ResourceLocation id) {
        var advancement = player.serverLevel().getServer().getAdvancements().getAdvancement(id);
        if (advancement != null && !player.getAdvancements().getOrStartProgress(advancement).isDone()) {
            player.getAdvancements().award(advancement, "protect");
        }
    }
}
