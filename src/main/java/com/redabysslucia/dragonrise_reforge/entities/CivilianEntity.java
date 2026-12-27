package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Unarmed civilian. Only the visuals are shared with infantry, never their combat or raid state. */
public final class CivilianEntity extends PathfinderMob {
    private static final EntityDataAccessor<Integer> SKIN =
            SynchedEntityData.defineId(CivilianEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> VOICE =
            SynchedEntityData.defineId(CivilianEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<CompoundTag> DEATH_DATA =
            SynchedEntityData.defineId(CivilianEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final ResourceLocation[] MALE_SKINS = skins("male");
    private static final ResourceLocation[] FEMALE_SKINS = skins("female");

    private static ResourceLocation[] skins(String gender) {
        var variants = new ResourceLocation[4];
        for (int i = 0; i < variants.length; i++) {
            variants[i] = new ResourceLocation(Dragonrise_reforge.MODID,
                    "textures/entity/civilian/" + gender + "_" + (i + 1) + ".png");
        }
        return variants;
    }

    private final boolean female;
    private CivilianEscapeGoal escape;
    CivilianFollowGoal follow;
    final NpcDeathState death = new NpcDeathState(this, DEATH_DATA);
    final CivilianReactions reactions = new CivilianReactions(this);

    public CivilianEntity(EntityType<CivilianEntity> type, Level level, boolean female) {
        super(type, level);
        this.female = female;
        if (!level.isClientSide) {
            entityData.set(VOICE, 1 + random.nextInt(2));
            entityData.set(SKIN, 1 + random.nextInt(MALE_SKINS.length));
        }
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.FOLLOW_RANGE, 24);
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, escape = new CivilianEscapeGoal(this));
        goalSelector.addGoal(2, new OpenDoorGoal(this, true));
        goalSelector.addGoal(3, follow = new CivilianFollowGoal(this));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.75));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 7));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override public boolean canAttack(@NotNull LivingEntity target) { return false; }

    @Override public ItemStack getPickResult() {
        return (female ? ModItems.CIVILIAN_FEMALE_SPAWN_EGG : ModItems.CIVILIAN_MALE_SPAWN_EGG).get().getDefaultInstance();
    }

    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(SKIN, 1);
        entityData.define(VOICE, 1);
        entityData.define(DEATH_DATA, new CompoundTag());
    }

    public boolean female() { return female; }
    public ResourceLocation skin() { return (female ? FEMALE_SKINS : MALE_SKINS)[entityData.get(SKIN) - 1]; }
    int voiceVariant() { return entityData.get(VOICE); }
    long lastVoiceTime() { return reactions.lastVoiceTime(); }
    void alarm(Vec3 danger) { escape.alarm(danger); }
    void askForHelp(Player player) { reactions.help(player); }

    /** Server-side rescue scripts can compare this directly to a player's UUID string. */
    public String getFollowingPlayerId() {
        var player = follow == null ? null : follow.leader();
        return player == null ? "" : player.getStringUUID();
    }

    @Override public void addAdditionalSaveData(@NotNull CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (follow != null) follow.save(tag);
        tag.putInt("SkinVariant", entityData.get(SKIN));
        tag.putInt("VoiceVariant", voiceVariant());
    }

    @Override public void readAdditionalSaveData(@NotNull CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (follow != null) follow.load(tag);
        if (tag.contains("SkinVariant", Tag.TAG_ANY_NUMERIC))
            entityData.set(SKIN, Mth.clamp(tag.getInt("SkinVariant"), 1, MALE_SKINS.length));
        if (tag.contains("VoiceVariant", Tag.TAG_ANY_NUMERIC))
            entityData.set(VOICE, Mth.clamp(tag.getInt("VoiceVariant"), 1, 2));
    }

    @Override public void tick() {
        if (follow != null) follow.validate();
        super.tick();
        if (!level().isClientSide && isAlive()) reactions.tick();
    }

    // Damage and death already have their own positional cues. Avoid the generic sound on top.
    @Override protected @Nullable SoundEvent getHurtSound(@NotNull DamageSource source) { return null; }
    @Override protected @Nullable SoundEvent getDeathSound() { return null; }

    @Override public boolean hurt(@NotNull DamageSource source, float amount) {
        float health = getHealth() + getAbsorptionAmount();
        boolean hit = death.hurt(source, amount, super::hurt);
        if (hit && !level().isClientSide && isAlive() && getHealth() + getAbsorptionAmount() < health) {
            alarm(source.getSourcePosition());
            reactions.hurt();
        }
        return hit;
    }

    public boolean hasDeathEffect() { return death.deathEffect() != TerroristEntity.DeathEffect.NONE; }

    @Override public void die(@NotNull DamageSource source) {
        boolean firstDeath = !level().isClientSide && !dead;
        boolean enclosed = firstDeath && death.hiddenInVehicle();
        super.die(source);
        if (firstDeath && dead) death.died(source, enclosed);
    }

    @Override public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key == DEATH_DATA) death.synced();
    }

    @Override public void handleEntityEvent(byte event) {
        if (event == 60 && hasDeathEffect()) return;
        super.handleEntityEvent(event);
    }

    @Override public @NotNull Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
