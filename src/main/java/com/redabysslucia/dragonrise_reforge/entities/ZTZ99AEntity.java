package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * ZTZ99A（0.8.10 物理与骨骼驱动迁移模板）。
 * 座位 HUD 炮镜叠层由 {@code data/dragonrise_reforge/sbw/vehicles/ztz99a.json} 的
 * {@code Seats[i].OverlayTexture} 驱动；履带真物理定义位于
 * {@code data/dragonrise_reforge/sbw/tracked/ztz99a.json}。
 */
@SuppressWarnings("removal")
public class ZTZ99AEntity extends VehicleEntity {

    public ZTZ99AEntity(EntityType<?> pEntityType, Level pLevel) {
        super(pEntityType, pLevel);
    }
}
