package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public class Mi24pEntity extends VehicleEntity {
    @Override public void tick() {
        super.tick();
        AirRaid.maintain(this);
    }

    public Mi24pEntity(EntityType<Mi24pEntity> type, Level world) {
        super(type, world);
    }

}
