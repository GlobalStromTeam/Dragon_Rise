package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.entities.utils.DragonriseVehicleBase;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * BA-10 重型装甲汽车（6×4 轮式底盘 + 37mm 炮塔，单座位：驾驶兼炮手，武器 Cannon + 同轴 DT 机枪）。
 */
@SuppressWarnings("removal")
public class Ba10Entity extends DragonriseVehicleBase {

    public Ba10Entity(EntityType<?> pEntityType, Level pLevel) {
        super(pEntityType, pLevel);
    }

    @Override
    public void vehicleShoot(LivingEntity shooter, UUID target, Vec3 point) {
        if (!ArmoredCarGoal.isDriving(shooter, this)) super.vehicleShoot(shooter, target, point);
    }

    @Override
    public String weaponNameForTurret(String turretId) {
        if ("main".equals(turretId) && getActiveDriver() instanceof TerroristEntity) return getGunName(0);
        return super.weaponNameForTurret(turretId);
    }

    @Override
    public void turretAutoAimFromVector(Vec3 aim, String turretId) {
        super.turretAutoAimFromVector(getActiveDriver() instanceof TerroristEntity ? aim.normalize() : aim, turretId);
    }
}
