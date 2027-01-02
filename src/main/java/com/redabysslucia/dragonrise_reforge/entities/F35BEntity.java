package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.redabysslucia.dragonrise_reforge.entities.utils.VariableEngineVehicle;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/** 飞行模式由 VariableEngineVehicle 同步，收放起落架沿用 DragonriseVehicleBase。 */
public class F35BEntity extends VariableEngineVehicle {
    private static final int TRANSITION_TICKS = 40;
    private static final int DOOR_TICKS = 16;
    private int previousDoorTicks;
    private int doorTicks;

    // 与 SBW 座位数据共享选择状态。首槽为待机，后续槽位均位于内埋舱。
    public boolean isInternalSelected() {
        return isVehicle() && !isWreck() && getWeaponIndex(0) > 0;
    }

    private boolean isBayReady(LivingEntity pilot) {
        return pilot == getFirstPassenger() && isInternalSelected() && doorTicks == DOOR_TICKS;
    }

    @Override
    public boolean canShoot(LivingEntity living) {
        return isBayReady(living) && super.canShoot(living);
    }

    // SBW 的服务端消息直接调用这两个入口，不一定先调用 canShoot。
    @Override
    public void vehicleShoot(LivingEntity living, UUID id, Vec3 pos) {
        if (isBayReady(living)) super.vehicleShoot(living, id, pos);
    }

    @Override
    public void vehicleShoot(LivingEntity living, String name, UUID id, Vec3 pos) {
        if (isBayReady(living) && name.equals(getGunName(0))) super.vehicleShoot(living, name, id, pos);
    }

    public float getBayProgress(float partialTicks) {
        return Mth.lerp(partialTicks, previousDoorTicks, doorTicks) / DOOR_TICKS;
    }

    // 每架飞机独立保存动画进度，反向切换时从当前姿势继续。
    private int previousVtolTicks;
    private int vtolTicks;
    private float previousFanAngle;
    private float fanAngle;
    private float fanSpeed;

    public F35BEntity(EntityType<F35BEntity> type, Level level) {
        super(type, level);
        setEngineTypeList(List.of(EngineType.AIRCRAFT, EngineType.HELICOPTER));
    }

    @Override
    public void baseTick() {
        super.baseTick();
        boolean client = level().isClientSide();
        if (!client && (!isVehicle() || isWreck()) && getWeaponIndex(0) > 0) {
            setWeaponIndex(0, 0);
        }
        previousDoorTicks = doorTicks;
        doorTicks = Mth.clamp(doorTicks + (isInternalSelected() ? 1 : -1), 0, DOOR_TICKS);
        if (!client) return;

        previousVtolTicks = vtolTicks;
        previousFanAngle = fanAngle;
        if (isWreck()) return;

        boolean hovering = getCurrentEngineType() == EngineType.HELICOPTER;
        vtolTicks = Mth.clamp(vtolTicks + (hovering ? 1 : -1), 0, TRANSITION_TICKS);

        // 与 VariableEngineVehicle 切换模式时的动力换算一致。风扇随盖板打开起转，熄火后减速。
        float power = Mth.clamp(Math.abs(getPower()) / (hovering ? 0.12f : 1f), 0f, 1f);
        float targetSpeed = 24f * power * Mth.clamp((vtolTicks - 4) / 16f, 0f, 1f);
        fanSpeed = Mth.approach(fanSpeed, targetSpeed, 1.5f);
        fanAngle = Mth.wrapDegrees(fanAngle + fanSpeed);
    }

    public float getVtolProgress(float partialTicks) {
        return Mth.lerp(partialTicks, previousVtolTicks, vtolTicks) / TRANSITION_TICKS;
    }

    public float getFanAngle(float partialTicks) {
        return Mth.rotLerp(partialTicks, previousFanAngle, fanAngle);
    }
}
