package com.redabysslucia.dragonrise_reforge.events;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModSounds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class ShatterAdvancement {
    private static final ResourceLocation ID = new ResourceLocation(Dragonrise_reforge.MODID, "ptsd_level_1");
    private static final int NEAR_RADIUS = 16;
    private static final int FORWARD_RANGE = 32;

    private ShatterAdvancement() {}

    public static void trigger(ServerLevel level, Vec3 origin) {
        var advancement = level.getServer().getAdvancements().getAdvancement(ID);
        if (advancement == null) return;

        for (var player : level.players()) {
            if (player.isAlive() && !player.isSpectator() && inRange(player, origin)) {
                player.getAdvancements().award(advancement, "witness");
            }
        }
    }

    private static boolean inRange(ServerPlayer player, Vec3 origin) {
        double distanceSqr = player.distanceToSqr(origin);
        if (distanceSqr <= NEAR_RADIUS * NEAR_RADIUS) return true;
        if (distanceSqr > FORWARD_RANGE * FORWARD_RANGE) return false;
        // 视线两侧各 45°，前向距离至少等于垂直于视线的偏移量。
        double forward = player.getLookAngle().dot(origin.subtract(player.position()));
        return forward > 0 && 2 * forward * forward >= distanceSqr;
    }

    @SubscribeEvent
    public static void onEarned(AdvancementEvent.AdvancementEarnEvent event) {
        if (ID.equals(event.getAdvancement().getId()) && event.getEntity() instanceof ServerPlayer player) {
            player.playNotifySound(ModSounds.PTSD_UNLOCK.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        }
    }
}
