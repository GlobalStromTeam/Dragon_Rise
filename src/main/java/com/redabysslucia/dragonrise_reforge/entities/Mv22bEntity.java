package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.physics.air.HelicopterEngine;
import com.redabysslucia.dragonrise_reforge.entities.utils.VariableEngineVehicle;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

import java.util.List;

/** 机体默认旋翼朝上，起落架由 DragonriseVehicleBase 的 gear_up / gear_down 驱动。 */
public class Mv22bEntity extends VariableEngineVehicle {
    private static final int CONVERSION_TICKS = 60;
    private int previousTilt, tilt;
    private float previousRotor, rotor, rotorSpeed;

    public Mv22bEntity(EntityType<Mv22bEntity> type, Level level) {
        super(type, level);
        setEngineTypeList(List.of(EngineType.HELICOPTER, EngineType.AIRCRAFT));
    }

    @Override
    public void baseTick() {
        super.baseTick();
        if (!level().isClientSide()) return;
        previousTilt = tilt;
        previousRotor = rotor;
        if (isWreck()) return;

        boolean cruise = getCurrentEngineType() == EngineType.AIRCRAFT;
        // 新进入追踪范围时直接显示当前姿态。反向切换从已有进度继续。
        if (tickCount <= 1) previousTilt = tilt = cruise ? CONVERSION_TICKS : 0;
        tilt = Mth.clamp(tilt + (cruise ? 1 : -1), 0, CONVERSION_TICKS);

        float power = Mth.clamp(Math.abs(getPower()) / (cruise ? 1f : HelicopterEngine.MAX_POWER), 0f, 1f);
        float target = power > 0.001f ? 18f + 30f * power : 0f;
        rotorSpeed = Mth.approach(rotorSpeed, target, target > rotorSpeed ? 1.2f : 0.55f);
        rotor = Mth.wrapDegrees(rotor + rotorSpeed);
    }

    public float getConversion(float partialTicks) {
        float t = Mth.lerp(partialTicks, previousTilt, tilt) / CONVERSION_TICKS;
        return t * t * (3f - 2f * t);
    }

    public float getRotorDegrees(float partialTicks) {
        return Mth.rotLerp(partialTicks, previousRotor, rotor);
    }
}
