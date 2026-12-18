package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.entities.utils.DragonriseVehicleBase;
import com.redabysslucia.dragonrise_reforge.entities.utils.IVehicleBackground;
import com.redabysslucia.dragonrise_reforge.entities.utils.SyncCameraVehicle;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

@SuppressWarnings("removal")
public class KV1Entity extends SyncCameraVehicle {
    public KV1Entity(EntityType<?> pEntityType, Level pLevel) {
        super(pEntityType, pLevel);
    }


    @Override
    public int getTrackAnimationLength() {
        return 80;
    }

    public float getTurretMaxHealth() {
        return 120;
    }

    public float getWheelMaxHealth() {
        return 100;
    }

    public float getEngineMaxHealth() {
        return 180;
    }
}
