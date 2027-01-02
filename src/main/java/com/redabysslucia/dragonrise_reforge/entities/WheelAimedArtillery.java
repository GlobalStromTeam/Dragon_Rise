package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.init.ModMobEffects;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** SBW 0.8.9.1 uses one pitch interval for the main turret. Keep yaw and the secondary station independent. */
public final class WheelAimedArtillery extends VehicleEntity {
    private static final EntityDataAccessor<Float> ELEVATION =
            SynchedEntityData.defineId(WheelAimedArtillery.class, EntityDataSerializers.FLOAT);

    public WheelAimedArtillery(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ELEVATION, 0f);
    }

    public boolean isGunner(Player player) {
        return player.getVehicle() == this && getSeatIndex(player) == getTurretControllerIndex()
                && !isWreck() && player.isAlive() && !player.isSpectator() && !player.hasEffect(ModMobEffects.SHOCK);
    }

    private float elevation() {
        float value = entityData.get(ELEVATION);
        if (value == 0f) {
            value = getType() == ModEntities.M106.get() ? 70f :
                    getType() == ModEntities.TAMPELLA_120MM.get() ? 60f : 12f;
        }
        return Mth.clamp(value, super.getTurretMinPitch(), super.getTurretMaxPitch());
    }

    public void adjustElevation(Player player, float steps) {
        if (!isGunner(player) || !Float.isFinite(steps)) return;
        float next = elevation() + 0.5f * Mth.clamp(steps, -8f, 8f);
        entityData.set(ELEVATION, Mth.clamp(next, super.getTurretMinPitch(), super.getTurretMaxPitch()));
    }

    @Override
    public void baseTick() {
        super.baseTick();
        // The old turret controller only updates pitch while receiving aim input.
        if (!isWreck() && !getTurretDamaged()) setTurretXRot(-elevation());
    }

    @Override public float getTurretMinPitch() { return elevation(); }
    @Override public float getTurretMaxPitch() { return elevation(); }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("MortarPitch", elevation());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        float value = tag.getFloat("MortarPitch");
        if (Float.isFinite(value)) entityData.set(ELEVATION, value);
    }
}
