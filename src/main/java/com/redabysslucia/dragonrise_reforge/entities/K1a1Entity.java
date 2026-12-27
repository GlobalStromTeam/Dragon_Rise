package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.entities.utils.DragonriseVehicleBase;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * K1A1 主战坦克（韩国），2 号车长席独立控制周视镜，4 号席控制 K6 遥控武器站。
 * 模型骨骼已规范化为 SBW 约定：cannon→barrel；右侧轮 wheelL8/10..16→wheelR0..7；
 * 车长机枪 M2→passengerWeaponStationPitch，并补 passengerWeaponStation / ...Yaw 形成遥控武器站链条。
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
}
