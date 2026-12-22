package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.GunProp;
import com.atsuishio.superbwarfare.entity.vehicle.turret.VehicleTurretRuntime;
import com.atsuishio.superbwarfare.init.ModMobEffects;
import com.atsuishio.superbwarfare.init.ModSounds;
import com.atsuishio.superbwarfare.tools.SoundTool;
import com.redabysslucia.dragonrise_reforge.entities.utils.SyncCameraVehicle;
import kotlin.Pair;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public final class M106Entity extends SyncCameraVehicle {
    private static final int GUNNER = 1;
    private static final String MORTAR = "Main";
    private static final String PITCH_TAG = "MortarPitch";
    private static final EntityDataAccessor<Float> PITCH =
            SynchedEntityData.defineId(M106Entity.class, EntityDataSerializers.FLOAT);
    private int nextLoadTick;

    public M106Entity(EntityType<M106Entity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        // Zero means the vehicle's configured DefaultBarrelDirection until the first adjustment.
        entityData.define(PITCH, 0f);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat(PITCH_TAG, entityData.get(PITCH));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        float saved = tag.getFloat(PITCH_TAG);
        if (Float.isFinite(saved)) entityData.set(PITCH, saved);
    }

    public boolean isMortarGunner(Player player) {
        return player.getVehicle() == this && getSeatIndex(player) == GUNNER
                && !isWreck() && !player.isSpectator() && player.isAlive();
    }

    @Override
    public boolean showMortarInfoOverlay() {
        return true;
    }

    private float selectedPitch(VehicleTurretRuntime tube, Pair<Float, Float> limits) {
        float pitch = entityData.get(PITCH);
        return Mth.clamp(pitch == 0f ? tube.getInitialPitch() : pitch, limits.getFirst(), limits.getSecond());
    }

    @Override
    public Pair<Float, Float> turretPitchRangeFor(VehicleTurretRuntime turret) {
        var limits = super.turretPitchRangeFor(turret);
        if (!"main".equals(turret.getDef().getId())) return limits;
        // Both SBW's direct aim and third-person view tracking use these limits.
        // Hold the wheel setting on both sides while leaving azimuth and the MG independent.
        float pitch = selectedPitch(turret, limits);
        return new Pair<>(pitch, pitch);
    }

    public void adjustMortar(ServerPlayer player, float scroll) {
        if (!isMortarGunner(player) || player.hasEffect(ModMobEffects.SHOCK.get())
                || !Float.isFinite(scroll) || scroll == 0f) return;
        var tube = turretRuntime("main");
        if (tube == null || tube.getDamaged()) return;
        var limits = super.turretPitchRangeFor(tube);
        float current = selectedPitch(tube, limits);
        float pitch = Mth.clamp(current - 0.5f * Mth.clamp(scroll, -8f, 8f),
                limits.getFirst(), limits.getSecond());
        if (pitch == current) return;
        entityData.set(PITCH, pitch);
        tube.setPitch(pitch);
        tube.setServoTargetPitch(pitch);
        SoundTool.playLocalSound(player, ModSounds.ADJUST_FOV.get(), 1f, 0.7f);
    }

    @Override
    public void vehicleShoot(LivingEntity living, UUID target, Vec3 pos) {
        if (living != null && getSeatIndex(living) == GUNNER) {
            vehicleShoot(living, MORTAR, target, pos);
        } else {
            super.vehicleShoot(living, target, pos);
        }
    }

    @Override
    public void vehicleShoot(LivingEntity living, String weapon, UUID target, Vec3 pos) {
        if (MORTAR.equals(weapon)) {
            if (!(living instanceof Player player) || !isMortarGunner(player)
                    || tickCount < nextLoadTick || !canShoot(player)) return;
            var gun = getGunData(MORTAR);
            if (gun == null || level().isClientSide) return;
            // As in MortarEntity, one round leaves the tube at tick 20 of a 25-tick cycle.
            // Queue by weapon name so changing seats cannot redirect the pending shot to the MG.
            nextLoadTick = tickCount + 25;
            level().playSound(null, getX(), getY(), getZ(), gun.get(GunProp.SOUND_INFO).vehicleReload,
                    SoundSource.PLAYERS, 1f, 1f);
        }
        super.vehicleShoot(living, weapon, target, pos);
    }
}
