package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * ZTZ99A。座位 HUD 覆盖贴图（炮镜）已经搬到数据包：
 * {@code data/dragonrise_reforge/sbw/vehicles/ztz99a.json} 的 {@code Seats[i].OverlayTexture}。
 * <p>主炮控制位（{@code TurretControllerIndex}）= {@code testcroos3.png}，
 * 2 号位 = {@code testcroos2.png}；没写字段的座位没有叠层。</p>
 */
@SuppressWarnings("removal")
public class ZTZ99AEntity extends VehicleEntity {

    private final Float[][] PitchAdjustments = {
            {180f, 180f, 180f, 4f, -4f},
            {-180f, -180f, 180f, 4f, -4f},
    };

    public ZTZ99AEntity(EntityType<?> pEntityType, Level pLevel) {
        super(pEntityType, pLevel);
    }
}
