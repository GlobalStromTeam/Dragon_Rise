package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class TerroristDamage {
    private TerroristDamage() {}

    private static float factor(Entity victim, DamageSource source) {
        if (victim.level().isClientSide) return 1;
        Entity attacker = source.getEntity();
        if (attacker == null) attacker = source.getDirectEntity();
        if (attacker instanceof Projectile projectile) attacker = projectile.getOwner();
        // Vanilla OwnableEntity.getOwner only searches players. A bomber sets its
        // own UUID on a short-lived charge that never joins the world's entity list.
        if (attacker instanceof IedEntity charge && victim.level() instanceof ServerLevel level
                && charge.getOwnerUUID() != null) attacker = level.getEntity(charge.getOwnerUUID());
        return attacker != victim && attacker instanceof TerroristEntity npc ? npc.damageMultiplier() : 1;
    }

    public static float scale(Entity victim, DamageSource source, float damage) {
        float multiplier = factor(victim, source);
        return multiplier == 1 ? damage : Math.min(Float.MAX_VALUE, damage * multiplier);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void suppress(LivingAttackEvent event) {
        if (factor(event.getEntity(), event.getSource()) == 0) event.setCanceled(true);
    }

    // After SBW has divided damage between passenger and hull. Each penetration
    // and regular component passes this boundary once. Vehicles have their own hook.
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void damage(LivingDamageEvent event) {
        float amount = event.getAmount();
        float adjusted = scale(event.getEntity(), event.getSource(), amount);
        if (adjusted != amount) event.setAmount(adjusted);
    }
}
