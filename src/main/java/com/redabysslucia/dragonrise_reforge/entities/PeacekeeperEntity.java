package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.NotNull;

/** Friendly infantry. The entity type fixes the uniform across saves and network tracking. */
public final class PeacekeeperEntity extends PathfinderMob implements ArmedNpc {
    public enum Uniform {
        FRANCE("france", true, 0x696548), FRANCE_UNHELMETED("france", false, 0x696548),
        ITALY("italy", true, 0x75734c), ITALY_UNHELMETED("italy", false, 0x75734c),
        CHINA("china", true, 0x858668), CHINA_UNHELMETED("china", false, 0x858668),
        INDONESIA("indonesia", true, 0x40593f), INDONESIA_UNHELMETED("indonesia", false, 0x40593f),
        NEPAL("nepal", true, 0x475346), NEPAL_UNHELMETED("nepal", false, 0x475346),
        GHANA("ghana", true, 0x6b784a), GHANA_UNHELMETED("ghana", false, 0x6b784a);

        public final String id;
        public final boolean helmet;
        public final int color;
        public final ResourceLocation skin;

        Uniform(String country, boolean helmet, int color) {
            this.helmet = helmet;
            this.color = color;
            id = "peacekeeper_" + country + (helmet ? "" : "_unhelmeted");
            skin = new ResourceLocation(Dragonrise_reforge.MODID, "textures/entity/peacekeeper/" + id + ".png");
        }
    }

    private static final EntityDataAccessor<CompoundTag> DEATH_DATA =
            SynchedEntityData.defineId(PeacekeeperEntity.class, EntityDataSerializers.COMPOUND_TAG);
    public final Uniform uniform;
    private final CombatantState combat;

    @Override public ItemStack getPickResult() {
        return ModItems.PEACEKEEPER_SPAWN_EGG.get().getDefaultInstance();
    }

    public PeacekeeperEntity(EntityType<PeacekeeperEntity> type, Level level, Uniform uniform) {
        super(type, level);
        this.uniform = uniform;
        combat = new CombatantState(this, uniform.skin, DEATH_DATA);
        if (!level.isClientSide) {
            targetSelector.addGoal(0, combat.senses);
            goalSelector.addGoal(1, combat.escort);
            goalSelector.addGoal(-1, new BoardPatrolCarGoal(this));
            goalSelector.addGoal(0, new InfantryCombatGoal(this));
        }
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.ARMOR, 12)
                .add(Attributes.FOLLOW_RANGE, CombatSenses.SIGHT).add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.ATTACK_DAMAGE, 6).add(Attributes.KNOCKBACK_RESISTANCE, 0.1);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (AirSupport.orphan(this)) {
            discard();
            return;
        }
        BattleOrders.move(this);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new ArmoredCarGoal(this));
        goalSelector.addGoal(0, new TankGunnerGoal(this));
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.15, false));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    public void removeVehicle() {
        combat.releaseSeat();
        super.removeVehicle();
    }

    @Override
    public boolean canAttack(@NotNull LivingEntity target) {
        return BattleOrders.opponent(this, target, target instanceof TerroristEntity) && super.canAttack(target);
    }

    @Override
    public boolean isAlliedTo(@NotNull Entity other) {
        return BattleOrders.allies(this, other);
    }

    @Override
    public void onAddedToWorld() {
        super.onAddedToWorld();
        combat.equip();
    }

    @Override
    public CombatantState combat() { return combat; }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DEATH_DATA, new CompoundTag());
    }

    @Override
    public boolean hurt(@NotNull DamageSource source, float amount) {
        return combat.hurt(source, amount, super::hurt);
    }

    @Override
    public void die(@NotNull DamageSource source) {
        boolean firstDeath = !level().isClientSide && !dead;
        boolean enclosed = firstDeath && hiddenInVehicle();
        super.die(source);
        if (firstDeath && dead) combat.died(source, enclosed);
    }

    @Override
    public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key == DEATH_DATA) combat.synced();
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == 60 && hasDeathEffect()) return;
        super.handleEntityEvent(event);
    }

    @Override
    protected @NotNull SoundEvent getHurtSound(@NotNull DamageSource source) { return SoundEvents.PLAYER_HURT; }

    @Override
    protected @NotNull SoundEvent getDeathSound() { return SoundEvents.PLAYER_DEATH; }

    @Override
    public @NotNull Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
