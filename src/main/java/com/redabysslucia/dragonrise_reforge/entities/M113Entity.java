package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.entities.utils.SyncCameraVehicle;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * M113。座位 HUD 覆盖贴图已经搬到数据包：
 * {@code data/dragonrise_reforge/sbw/vehicles/m113.json} 的 {@code Seats[0].OverlayTexture}
 * （{@code testcroos2.png}）。
 */
@SuppressWarnings("removal")
public class M113Entity extends SyncCameraVehicle {
    private float prevYRot;

    public M113Entity(EntityType<M113Entity> type, Level world) {
        super(type, world);
    }
}
