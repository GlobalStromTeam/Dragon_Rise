package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.entities.utils.DragonriseVehicleBase;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public class ZTZ99BHEntity extends DragonriseVehicleBase {
        public ZTZ99BHEntity(EntityType<?> pEntityType, Level pLevel) {
                super(pEntityType, pLevel);
        }
@Override
        public int getTrackAnimationLength() {
                return 80;
        }
}
