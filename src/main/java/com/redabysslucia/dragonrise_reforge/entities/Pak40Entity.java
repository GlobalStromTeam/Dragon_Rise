package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.entities.utils.SyncCameraVehicle;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * PaK 40。座位 HUD 覆盖贴图已经搬到数据包：
 * {@code data/dragonrise_reforge/sbw/vehicles/pak40.json} 的 {@code Seats[1].OverlayTexture}
 * （{@code zf3x8.png}）。
 */
@SuppressWarnings("removal")
public class Pak40Entity extends SyncCameraVehicle {

    public Pak40Entity(EntityType<Pak40Entity> type, Level world) {
        super(type, world);
    }
}
