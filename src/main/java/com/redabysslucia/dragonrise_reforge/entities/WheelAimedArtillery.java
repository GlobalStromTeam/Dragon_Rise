package com.redabysslucia.dragonrise_reforge.entities;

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
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** The M106 mortar and emplaced artillery share wheel input, saved elevation and SBW pitch limits. */
public abstract class WheelAimedArtillery extends SyncCameraVehicle {
    private static final String PITCH_TAG = "MortarPitch";
    private static final EntityDataAccessor<Float> PITCH =
            SynchedEntityData.defineId(WheelAimedArtillery.class, EntityDataSerializers.FLOAT);
    private final int gunnerSeat;

    protected WheelAimedArtillery(EntityType<?> type, Level level, int gunnerSeat) {
        super(type, level);
        this.gunnerSeat = gunnerSeat;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        // As on the M106, zero is outside these guns' elevation arcs and selects DefaultBarrelDirection.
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

    public final boolean isMortarGunner(Player player) {
        return player.getVehicle() == this && getSeatIndex(player) == gunnerSeat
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
        // Hold the wheel setting on both sides without changing azimuth or secondary weapons.
        float pitch = selectedPitch(turret, limits);
        return new Pair<>(pitch, pitch);
    }

    public final void adjustMortar(ServerPlayer player, float scroll) {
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
}
