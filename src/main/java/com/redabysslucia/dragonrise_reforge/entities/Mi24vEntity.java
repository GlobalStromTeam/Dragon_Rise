package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public class Mi24vEntity extends VehicleEntity {
    @Override public void tick() {
        super.tick();
        AirRaid.maintain(this);
    }

    public Mi24vEntity(EntityType<Mi24vEntity> type, Level world) {
        super(type, world);
    }

}
