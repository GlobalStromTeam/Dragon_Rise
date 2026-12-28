package com.redabysslucia.dragonrise_reforge.entities.utils;

import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsApi;
import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsModel;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.physics.SavedFlight;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.atsuishio.superbwarfare.physics.air.AirCraftKind;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

import java.util.List;

/** 两端依据同步的模式索引选择 SBW 的固定翼或旋翼刚体。 */
public abstract class VariableEngineVehicle extends DragonriseVehicleBase {
    private static final EntityDataAccessor<Integer> ENGINE_MODE =
            SynchedEntityData.defineId(VariableEngineVehicle.class, EntityDataSerializers.INT);

    private List<EngineType> modes = List.of(EngineType.AIRCRAFT);
    private EngineType bodyMode = EngineType.AIRCRAFT;
    private int nextToggle;

    public VariableEngineVehicle(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(ENGINE_MODE, 0);
    }

    protected final void setEngineTypeList(List<EngineType> values) {
        if (values.isEmpty() || values.stream().anyMatch(t -> t != EngineType.AIRCRAFT && t != EngineType.HELICOPTER)) {
            throw new IllegalArgumentException("Expected fixed-wing or helicopter modes");
        }
        modes = List.copyOf(values);
        bodyMode = modes.get(0);
    }

    public final void toggleChangeMode() {
        if (level().isClientSide || getActiveDriver() == null || isWreck() || tickCount < nextToggle
                || !VehiclePhysicsApi.hasBody(this)) return;
        entityData.set(ENGINE_MODE, (entityData.get(ENGINE_MODE) + 1) % modes.size());
        nextToggle = tickCount + 5;
    }

    public final EngineType getCurrentEngineType() {
        return modes.get(Math.floorMod(entityData.get(ENGINE_MODE), modes.size()));
    }

    @Override
    public VehiclePhysicsModel getPhysicsModelOverride() {
        return bodyMode == EngineType.HELICOPTER
                ? VehiclePhysicsModel.HELICOPTER_MULTIBODY : VehiclePhysicsModel.FIXED_WING_MULTIBODY;
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // 旧存档只能按 JSON 猜测引擎，不能用它覆盖 MV-22B 的默认垂直起降构型。
        SavedFlight saved = getPendingFlight$superbwarfare();
        if (saved == null || !tag.contains("SBWFlight")) return;
        var type = saved.getKind() == AirCraftKind.HELICOPTER ? EngineType.HELICOPTER : EngineType.AIRCRAFT;
        int index = modes.indexOf(type);
        if (index >= 0) {
            entityData.set(ENGINE_MODE, index);
            bodyMode = type;
        }
    }

    @Override
    public void tick() {
        // SBW 在 tick 入口选择物理模型。先摘除旧会话，下一次 begin 才会按新构型装配。
        var selected = getCurrentEngineType();
        if (selected != bodyMode) {
            if (!level().isClientSide) {
                VehiclePhysics.INSTANCE.releaseEntity(this);
                // releaseEntity 保存了刚体和飞控状态。切换机型后，由上游同时恢复机身和各轮体的速度。
                SavedFlight saved = getPendingFlight$superbwarfare();
                if (saved != null) {
                    boolean helicopter = selected == EngineType.HELICOPTER;
                    boolean piloted = getActiveDriver() != null;
                    double throttle = Mth.clamp(saved.getThrottle(), 0.0, 1.0);
                    setPendingFlight$superbwarfare(new SavedFlight(
                            helicopter ? AirCraftKind.HELICOPTER : AirCraftKind.FIXED_WING,
                            saved.getVelocity(), saved.getAngularVelocity(), saved.getGrounded(), piloted,
                            saved.getRunning() && piloted, throttle, saved.getRpm(), saved.getPhase(),
                            helicopter && !saved.getGrounded(), false, 1f));
                }
                setGearUp(false);
                setSynchedGearRot(0f);
            }
            bodyMode = selected;
        }
        super.tick();
    }

    protected boolean noGravityAndLiftInAircraftMode() { return false; }
    // 0.8.10 的受托管固定翼已移除旧版额外低头配平，保留子类覆盖入口。
    protected boolean cancelFakeNoseDropInAircraftMode() { return false; }

    public final boolean usesThrustOnly() {
        return bodyMode == EngineType.AIRCRAFT && noGravityAndLiftInAircraftMode();
    }

}
