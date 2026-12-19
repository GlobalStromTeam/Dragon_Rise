package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.entities.utils.DragonriseVehicleBase;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * Silverhand Mk IV 重型坦克。
 * <p>
 * 座位1 = 驾驶员兼主炮手，主炮使用 turret/barrel 骨骼；
 * 座位2 = 车体副炮手，车体炮使用独立的 passengerWeaponStationYaw/Pitch 骨骼。
 */
@SuppressWarnings("removal")
public class SilverhandMkIvEntity extends DragonriseVehicleBase {

    public SilverhandMkIvEntity(EntityType<?> pEntityType, Level pLevel) {
        super(pEntityType, pLevel);
    }

    @Override
    public int getTrackAnimationLength() { return 80; }
}
