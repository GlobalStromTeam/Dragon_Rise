package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.entities.utils.SyncCameraVehicle;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * M4A2 (105mm)。座位 HUD 覆盖贴图已经搬到数据包：
 * {@code data/dragonrise_reforge/sbw/vehicles/m4a2_105.json} 的 {@code Seats[i].OverlayTexture}
 * （1 号位 {@code testcroos2.png}，2 号位 {@code shermancroos.png}）。
 */
@SuppressWarnings("removal")
public class M4A2105Entity extends SyncCameraVehicle {

    public M4A2105Entity(EntityType<?> pEntityType, Level pLevel) {
        super(pEntityType, pLevel);
    }

    @Override
    public int getTrackAnimationLength() {
        return 80;
    }

    @Override
    public float getTurretMaxHealth() {
        return 100;
    }

    @Override
    public float getWheelMaxHealth() {
        return 100;
    }

    @Override
    public float getEngineMaxHealth() {
        return 150;
    }

}
