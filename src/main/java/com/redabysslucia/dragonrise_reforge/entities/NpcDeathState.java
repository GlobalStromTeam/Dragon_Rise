package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.projectile.ProjectileEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModDamageTypes;
import com.atsuishio.superbwarfare.tools.DamageTypeTool;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.TerroristEntity.DeathEffect;
import com.redabysslucia.dragonrise_reforge.events.ShatterAdvancement;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/** One authoritative death decision for both combatants and unarmed civilians. */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class NpcDeathState {
    private static final DeathEffect[] EFFECTS = DeathEffect.values();
    private final PathfinderMob mob;
    private final EntityDataAccessor<CompoundTag> deathData;
    private int criticalAttacker = -1;
    private long criticalTick;
    private DamageSource criticalStrike;
    private DamageSource overkill;
    private DamageSource fullHealthHeadshot;
    private int pendingBullet = -1;
    private long pendingTick;
    private boolean pendingFull;

    NpcDeathState(PathfinderMob mob, EntityDataAccessor<CompoundTag> deathData) {
        this.mob = mob;
        this.deathData = deathData;
    }

    private static NpcDeathState of(Entity entity) {
        if (entity instanceof ArmedNpc npc) return npc.combat().death;
        if (entity instanceof CivilianEntity civilian) return civilian.death;
        return null;
    }

    boolean hiddenInVehicle() {
        if (!(mob.getVehicle() instanceof VehicleEntity vehicle)) return false;
        int index = vehicle.getSeatIndex(mob);
        return index < 0 || vehicle.hidePassenger(index) || vehicle.isEnclosed(index);
    }

    DeathEffect deathEffect() {
        return EFFECTS[mob.getEntityData().get(deathData).getByte("Kind")];
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void recordCriticalHit(CriticalHitEvent event) {
        var state = of(event.getTarget());
        if (state == null || state.mob.level().isClientSide) return;
        var player = event.getEntity();
        boolean critical = event.getResult() == Event.Result.ALLOW
                || (event.getResult() == Event.Result.DEFAULT && event.isVanillaCritical());
        state.criticalAttacker = critical && !player.getMainHandItem().isEmpty() ? player.getId() : -1;
        state.criticalTick = state.mob.level().getGameTime();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void recordFinalDamage(LivingDamageEvent event) {
        // After armour, resistance and absorption, before health is clamped to zero.
        var state = of(event.getEntity());
        if (state != null && !state.mob.level().isClientSide)
            state.overkill = event.getAmount() > state.mob.getMaxHealth() ? event.getSource() : null;
    }

    @FunctionalInterface
    interface DamageHandler { boolean apply(DamageSource source, float amount); }

    // SBW ProjectileEntity.performDamage calls hurt twice, first penetration, then normal.
    // Only that exact ordered pair may share the victim's pre-hit health. Never group by shooter.
    private boolean beganAtFullHealth(DamageSource source) {
        int previousBullet = pendingBullet;
        pendingBullet = -1;
        if (!(mob instanceof TerroristEntity) || mob.level().isClientSide || !mob.isAlive()
                || !DamageTypeTool.isHeadshotDamage(source)) return false;
        boolean full = mob.getHealth() == mob.getMaxHealth();
        if (source.getDirectEntity() instanceof ProjectileEntity bullet) {
            long now = mob.level().getGameTime();
            if (source.is(ModDamageTypes.GUN_FIRE_HEADSHOT_ABSOLUTE)) {
                pendingBullet = bullet.getId();
                pendingTick = now;
                pendingFull = full;
            } else if (source.is(ModDamageTypes.GUN_FIRE_HEADSHOT)
                    && previousBullet == bullet.getId() && pendingTick == now) {
                return pendingFull;
            }
        }
        return full;
    }

    boolean hurt(DamageSource source, float amount, DamageHandler vanilla) {
        DamageSource previous = overkill;
        DamageSource previousStrike = criticalStrike;
        DamageSource previousHeadshot = fullHealthHeadshot;
        boolean melee = source.getDirectEntity() instanceof Player player && player == source.getEntity()
                && (source.is(DamageTypes.PLAYER_ATTACK) || DamageTypeTool.isMeleeDamage(source));
        criticalStrike = melee && source.getDirectEntity().getId() == criticalAttacker
                && mob.level().getGameTime() == criticalTick ? source : null;
        if (melee) criticalAttacker = -1;
        overkill = null;
        fullHealthHeadshot = beganAtFullHealth(source) ? source : null;
        try {
            return vanilla.apply(source, amount);
        } finally {
            overkill = previous;
            criticalStrike = previousStrike;
            fullHealthHeadshot = previousHeadshot;
        }
    }

    void died(DamageSource source, boolean enclosed) {
        if (deathEffect() != DeathEffect.NONE) return;
        DeathEffect effect;
        if (enclosed) effect = DeathEffect.HIDDEN;
        else if (mob instanceof TerroristEntity npc && npc.role == TerroristEntity.Role.BOMBER)
            effect = DeathEffect.SHATTER;
        else if (criticalStrike == source) effect = DeathEffect.CRITICAL;
        else if (DamageTypeTool.isHeadshotDamage(source)) {
            if (!(mob instanceof TerroristEntity) || fullHealthHeadshot == source) effect = DeathEffect.HEADSHOT;
            else effect = mob.getRandom().nextBoolean() ? DeathEffect.HEADSHOT_POOL : DeathEffect.HEADSHOT_REAR;
        }
        else if (overkill == source) effect = DeathEffect.SHATTER;
        else effect = mob.getRandom().nextInt(4) == 0 ? DeathEffect.SINGLE : DeathEffect.FALL;
        Vec3 origin = source.getSourcePosition();
        Vec3 away = origin == null ? Vec3.ZERO : mob.position().subtract(origin).multiply(1, 0, 1).normalize();
        Vec3 kick = mob.getDeltaMovement().scale(0.5).add(away.scale(0.13));
        if (kick.lengthSqr() > 0.35 * 0.35) kick = kick.normalize().scale(0.35);
        var data = new CompoundTag();
        data.putByte("Kind", (byte) effect.ordinal());
        data.putFloat("X", (float) kick.x);
        data.putFloat("Y", (float) (0.25 + Math.max(-0.12, kick.y)));
        data.putFloat("Z", (float) kick.z);
        mob.getEntityData().set(deathData, data);
        if (mob.level() instanceof ServerLevel serverLevel) {
            // The visual variant must not change advancement credit or bystander reactions.
            boolean witnessed = effect == DeathEffect.HEADSHOT || effect == DeathEffect.SHATTER
                    || effect == DeathEffect.HEADSHOT_POOL || effect == DeathEffect.HEADSHOT_REAR;
            if (witnessed) ShatterAdvancement.trigger(serverLevel, mob.position());
            if (effect == DeathEffect.SINGLE || effect == DeathEffect.CRITICAL || witnessed)
                CivilianReactions.witness(mob);
        }
    }

    void synced() {
        if (!mob.level().isClientSide || deathEffect() == DeathEffect.NONE || deathEffect() == DeathEffect.HIDDEN) return;
        var data = mob.getEntityData().get(deathData);
        Vector3f impulse = new Vector3f(data.getFloat("X"), data.getFloat("Y"), data.getFloat("Z"));
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                com.redabysslucia.dragonrise_reforge.client.particle.TerroristFragments.spawn(mob, deathEffect(), impulse));
    }
}
