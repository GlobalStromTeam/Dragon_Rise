package com.redabysslucia.dragonrise_reforge.entities.utils;

import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsApi;
import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsModel;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineInfo;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.atsuishio.superbwarfare.physics.air.HelicopterEngine;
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
    private EngineType bodyMode;
    private boolean rebuilding;
    private int nextToggle;
    private float transfer;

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
    }

    public final void toggleChangeMode() {
        if (level().isClientSide || getActiveDriver() == null || isWreck() || rebuilding || tickCount < nextToggle) return;
        entityData.set(ENGINE_MODE, (entityData.get(ENGINE_MODE) + 1) % modes.size());
        nextToggle = tickCount + 5;
    }

    public final EngineType getCurrentEngineType() {
        return modes.get(Math.floorMod(entityData.get(ENGINE_MODE), modes.size()));
    }

    @Override
    public VehiclePhysicsModel getPhysicsModelOverride() {
        if (rebuilding) return VehiclePhysicsModel.NONE;
        return bodyMode == EngineType.HELICOPTER
                ? VehiclePhysicsModel.HELICOPTER_MULTIBODY : VehiclePhysicsModel.FIXED_WING_MULTIBODY;
    }

    @Override
    public void baseTick() {
        var selected = getCurrentEngineType();
        if (bodyMode == null) bodyMode = selected;
        if (!rebuilding && selected != bodyMode) {
            if (!level().isClientSide) {
                float scale = bodyMode == EngineType.HELICOPTER ? HelicopterEngine.MAX_POWER : 1f;
                transfer = Mth.clamp(getPower() / scale, 0f, 1f);
                setPower(0f);
            }
            setEngineInfo(null);
            rebuilding = VehiclePhysicsApi.isManaged(this);
            if (!rebuilding) bodyMode = selected;
        }
        // begin() 见 NONE 时按 SBW 生命周期注销旧刚体。不要在物理线程销毁完成前重用该实体。
        if (rebuilding && !VehiclePhysicsApi.isManaged(this)) {
            var closed = VehiclePhysics.INSTANCE.closeFuture(this);
            if (closed == null || (closed.isDone() && !closed.isCompletedExceptionally())) {
                rebuilding = false;
                bodyMode = selected;
            }
        }
        super.baseTick();
        // SBW 在恢复固定翼的第一个 control() 末尾会关闭旋翼，届时 power 被清零。
        if (!level().isClientSide && !rebuilding && bodyMode == EngineType.AIRCRAFT
                && transfer > 0f && VehiclePhysicsApi.hasBody(this)) {
            setPower(consumeTransferredPower());
        }
    }

    /** 只在服务端新引擎首次可用时接回原先的油门。 */
    public final float consumeTransferredPower() {
        float power = transfer;
        transfer = 0f;
        return !isWreck() && getActiveDriver() != null && (!hasEnergyStorage() || getEnergy() > 0) ? power : 0f;
    }

    protected boolean forceGearEnabled() { return false; }
    protected boolean noGravityAndLiftInAircraftMode() { return false; }
    // 0.8.10 的受托管固定翼已移除旧版额外低头配平，保留子类覆盖入口。
    protected boolean cancelFakeNoseDropInAircraftMode() { return false; }

    public final boolean usesThrustOnly() {
        return bodyMode == EngineType.AIRCRAFT && noGravityAndLiftInAircraftMode();
    }

    @Override
    public void travel() {
        // 旋翼由 VehiclePhysics.control 直接调用 HelicopterEngine。固定翼缓存由父类解析。
        if (rebuilding || bodyMode == EngineType.HELICOPTER) return;
        super.travel();
        if (getEngineInfo() instanceof EngineInfo.Aircraft aircraft) {
            if (forceGearEnabled()) aircraft.setHasGear(true);
            if (noGravityAndLiftInAircraftMode()) aircraft.setLiftSpeed(0f);
        }
    }

    @Override
    public float getEngineSoundVolume() {
        return rebuilding || bodyMode == EngineType.HELICOPTER ? 0f : super.getEngineSoundVolume();
    }
}
