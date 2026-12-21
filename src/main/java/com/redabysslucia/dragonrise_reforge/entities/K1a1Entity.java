package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.entities.utils.DragonriseVehicleBase;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * K1A1 主战坦克（韩国）：120mm 滑膛炮 + 7.62mm 同轴机枪，二席周视镜和四席 K6 独立控制。
 * 模型骨骼已规范化为 SBW 约定：cannon→barrel；右侧轮 wheelL8/10..16→wheelR0..7；
 * K6 支架随底座偏航，枪体和枪口随 passengerWeaponStationPitch 俯仰。
 */
@SuppressWarnings("removal")
public class K1a1Entity extends DragonriseVehicleBase {

    public K1a1Entity(EntityType<?> pEntityType, Level pLevel) {
        super(pEntityType, pLevel);
    }

    @Override
    public int getTrackAnimationLength() {
        return 80;
    }

    public float getTurretMaxHealth() {
        return 150;
    }

    public float getWheelMaxHealth() {
        return 130;
    }

    public float getEngineMaxHealth() {
        return 160;
    }
}
